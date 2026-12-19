package com.mehar.jarvis.core.network

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Pure retry policy shared by the OkHttp retry interceptor and JVM unit tests.
 * Only idempotent HTTP methods are retried; non-idempotent requests such as POST are never replayed.
 */
object RetryPolicy {
    private val IDEMPOTENT_METHODS = setOf("GET", "HEAD", "OPTIONS")

    fun isRetryableMethod(method: String): Boolean = method.uppercase() in IDEMPOTENT_METHODS

    fun isRetryableStatus(code: Int): Boolean = code == 408 || code == 429 || code in 500..599

    fun shouldRetry(
        method: String,
        retriesAlreadyMade: Int,
        maxRetries: Int,
        statusCode: Int? = null,
        ioFailure: Boolean = false
    ): Boolean {
        if (retriesAlreadyMade >= maxRetries.coerceAtLeast(0)) return false
        if (!isRetryableMethod(method)) return false
        return when {
            statusCode != null -> isRetryableStatus(statusCode)
            ioFailure -> true
            else -> false
        }
    }

    fun backoffDelayMillis(
        retryNumber: Int,
        baseDelayMillis: Long = 300L,
        maxDelayMillis: Long = 4_000L
    ): Long {
        if (retryNumber <= 0) return 0L
        val base = baseDelayMillis.coerceAtLeast(0L)
        val cap = maxDelayMillis.coerceAtLeast(base)
        var delay = base
        repeat((retryNumber - 1).coerceAtMost(10)) {
            delay = if (delay > cap / 2) cap else delay * 2
        }
        return delay.coerceAtMost(cap)
    }
}

/**
 * Bounded retry interceptor. Retries only idempotent requests and only on I/O failure or
 * retryable HTTP status codes (408, 429, 5xx). Closes the discarded response body.
 */
class RetryInterceptor(
    private val maxRetries: Int = 1,
    private val baseDelayMillis: Long = 300L,
    private val maxDelayMillis: Long = 4_000L
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        var attempt = 0
        while (true) {
            val response: Response? = try {
                chain.proceed(request)
            } catch (io: IOException) {
                if (!RetryPolicy.shouldRetry(
                        method = request.method,
                        retriesAlreadyMade = attempt,
                        maxRetries = maxRetries,
                        ioFailure = true
                    )
                ) {
                    throw io
                }
                null
            }

            if (response != null) {
                if (!RetryPolicy.shouldRetry(
                        method = request.method,
                        retriesAlreadyMade = attempt,
                        maxRetries = maxRetries,
                        statusCode = response.code
                    )
                ) {
                    return response
                }
                response.close()
            }

            attempt++
            val delayMillis = RetryPolicy.backoffDelayMillis(
                retryNumber = attempt,
                baseDelayMillis = baseDelayMillis,
                maxDelayMillis = maxDelayMillis
            )
            if (delayMillis > 0L) {
                runCatching { Thread.sleep(delayMillis) }
            }
        }
    }
}
