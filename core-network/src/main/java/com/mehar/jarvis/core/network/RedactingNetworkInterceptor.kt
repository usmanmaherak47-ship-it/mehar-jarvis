package com.mehar.jarvis.core.network

import com.mehar.jarvis.core.RedactingLogger
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Logs method, redacted URL, response status and duration only.
 * Never logs request/response bodies, query secret values or credential headers.
 */
class RedactingNetworkInterceptor(
    private val requestMethod: (String) -> Unit = { line ->
        RedactingLogger.i(TAG, line)
    }
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val safeUrl = RedactingLogger.redact(request.url.toString())
        val startedNanos = System.nanoTime()
        return try {
            val response = chain.proceed(request)
            val elapsedMs = (System.nanoTime() - startedNanos) / 1_000_000L
            requestMethod("HTTP ${request.method} $safeUrl -> ${response.code} (${elapsedMs}ms)")
            response
        } catch (io: IOException) {
            val elapsedMs = (System.nanoTime() - startedNanos) / 1_000_000L
            val detail = RedactingLogger.redact(io.javaClass.simpleName + ": " + (io.message ?: "network error"))
            requestMethod("HTTP ${request.method} $safeUrl failed after ${elapsedMs}ms: $detail")
            throw io
        }
    }

    private companion object {
        const val TAG = "CoreNetwork"
    }
}
