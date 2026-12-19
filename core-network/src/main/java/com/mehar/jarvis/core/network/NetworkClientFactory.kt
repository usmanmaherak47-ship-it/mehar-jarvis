package com.mehar.jarvis.core.network

import com.mehar.jarvis.core.RedactingLogger
import okhttp3.CertificatePinner
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

data class HttpClientConfig(
    val connectTimeoutMillis: Long = 10_000L,
    val readTimeoutMillis: Long = 20_000L,
    val writeTimeoutMillis: Long = 20_000L,
    val callTimeoutMillis: Long = 45_000L,
    val maxRetries: Int = 1,
    val baseRetryDelayMillis: Long = 300L,
    val maxRetryDelayMillis: Long = 4_000L
)

/**
 * Single shared HTTP client factory. All app modules should build their OkHttp client here
 * instead of creating ad-hoc networking layers.
 */
object NetworkClientFactory {

    fun defaultConfig(): HttpClientConfig = HttpClientConfig()

    fun build(
        config: HttpClientConfig = defaultConfig(),
        certificatePinner: CertificatePinner? = null,
        logger: (String) -> Unit = { line -> RedactingLogger.i(TAG, line) }
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(config.connectTimeoutMillis.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            .readTimeout(config.readTimeoutMillis.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            .writeTimeout(config.writeTimeoutMillis.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            .callTimeout(config.callTimeoutMillis.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            // Retries are controlled explicitly by RetryInterceptor (idempotent methods only).
            .retryOnConnectionFailure(false)
            .addInterceptor(
                RetryInterceptor(
                    maxRetries = config.maxRetries,
                    baseDelayMillis = config.baseRetryDelayMillis,
                    maxDelayMillis = config.maxRetryDelayMillis
                )
            )
            .addInterceptor(RedactingNetworkInterceptor(logger))

        if (certificatePinner != null) {
            builder.certificatePinner(certificatePinner)
        }
        return builder.build()
    }

    /**
     * Build a client with optional extra application interceptors (for example auth headers
     * supplied from memory at request time — never persisted in source).
     */
    fun buildWithInterceptors(
        config: HttpClientConfig = defaultConfig(),
        certificatePinner: CertificatePinner? = null,
        extraInterceptors: List<Interceptor> = emptyList(),
        logger: (String) -> Unit = { line -> RedactingLogger.i(TAG, line) }
    ): OkHttpClient {
        val client = build(config, certificatePinner, logger)
        if (extraInterceptors.isEmpty()) return client
        val builder = client.newBuilder()
        extraInterceptors.forEach { builder.addInterceptor(it) }
        return builder.build()
    }

    private const val TAG = "CoreNetwork"
}

/**
 * Optional HTTPS certificate pinning helper. Pins must be explicit Owner/build-supplied
 * SHA-256 values; empty or malformed input fails closed instead of silently disabling pinning.
 */
object TlsPinning {
    private val PIN_REGEX = Regex("^sha256/[A-Za-z0-9+/]{43}=$")

    fun build(host: String, pins: List<String>): Result<CertificatePinner> {
        val cleanHost = host.trim().lowercase()
        if (cleanHost.isEmpty() || cleanHost.contains('/') || cleanHost.contains(':') || cleanHost.contains(' ')) {
            return Result.failure(
                IllegalArgumentException("A bare hostname (no scheme, path or port) is required for certificate pinning.")
            )
        }
        val validPins = pins.map { it.trim() }.filter { it.isNotEmpty() }
        if (validPins.isEmpty()) {
            return Result.failure(IllegalArgumentException("At least one SHA-256 certificate pin is required."))
        }
        val invalid = validPins.firstOrNull { !PIN_REGEX.matches(it) }
        if (invalid != null) {
            return Result.failure(
                IllegalArgumentException("Certificate pins must use the format sha256/<base64-sha256>.")
            )
        }
        return runCatching {
            val builder = CertificatePinner.Builder()
            validPins.forEach { pin -> builder.add(cleanHost, pin) }
            builder.build()
        }
    }
}
