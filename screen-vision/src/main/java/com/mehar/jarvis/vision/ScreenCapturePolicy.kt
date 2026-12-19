package com.mehar.jarvis.vision

/**
 * Safety limits for optional screen sharing. Every session must be started from a fresh
 * Android MediaProjection consent dialog and stops automatically when the limit is reached.
 */
data class ScreenCaptureConfig(
    val maxWidth: Int = 768,
    val maxHeight: Int = 768,
    val frameIntervalMillis: Long = 1_000L,
    val maxSessionMinutes: Int = 10
) {
    fun validate(): Result<Unit> = runCatching {
        require(maxWidth in MIN_DIMENSION..MAX_DIMENSION) {
            "maxWidth must be between $MIN_DIMENSION and $MAX_DIMENSION."
        }
        require(maxHeight in MIN_DIMENSION..MAX_DIMENSION) {
            "maxHeight must be between $MIN_DIMENSION and $MAX_DIMENSION."
        }
        require(frameIntervalMillis in MIN_FRAME_INTERVAL_MS..MAX_FRAME_INTERVAL_MS) {
            "frameIntervalMillis must be between $MIN_FRAME_INTERVAL_MS and $MAX_FRAME_INTERVAL_MS."
        }
        require(maxSessionMinutes in 1..MAX_SESSION_MINUTES) {
            "maxSessionMinutes must be between 1 and $MAX_SESSION_MINUTES."
        }
    }

    /** Returns downscaled capture dimensions preserving aspect ratio. */
    fun scaledSize(sourceWidth: Int, sourceHeight: Int): Result<Pair<Int, Int>> = runCatching {
        require(sourceWidth > 0 && sourceHeight > 0) { "Source dimensions must be positive." }
        val scale = minOf(
            maxWidth.toDouble() / sourceWidth.toDouble(),
            maxHeight.toDouble() / sourceHeight.toDouble(),
            1.0
        )
        val width = (sourceWidth * scale).toInt().coerceAtLeast(1).coerceAtMost(maxWidth)
        val height = (sourceHeight * scale).toInt().coerceAtLeast(1).coerceAtMost(maxHeight)
        width to height
    }

    companion object {
        const val MIN_DIMENSION = 240
        const val MAX_DIMENSION = 1024
        const val MIN_FRAME_INTERVAL_MS = 500L
        const val MAX_FRAME_INTERVAL_MS = 5_000L
        const val MAX_SESSION_MINUTES = 30
    }
}

enum class ScreenCaptureState {
    IDLE,
    AWAITING_CONSENT,
    ACTIVE,
    STOPPED,
    ERROR
}

object ScreenCapturePolicy {
    /** A new OS consent result is required for each session; consent tokens are never reused. */
    fun canStartNewSession(state: ScreenCaptureState, hasFreshConsent: Boolean): Boolean =
        state != ScreenCaptureState.ACTIVE && hasFreshConsent

    fun shouldAutoStop(elapsedMillis: Long, config: ScreenCaptureConfig): Boolean =
        elapsedMillis >= config.maxSessionMinutes * 60_000L
}
