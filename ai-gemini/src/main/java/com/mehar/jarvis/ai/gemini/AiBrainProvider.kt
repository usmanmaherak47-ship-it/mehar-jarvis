package com.mehar.jarvis.ai.gemini

/**
 * Gemini REST/Live endpoint constants and model identifiers.
 *
 * Model identifiers were checked against the official Gemini API models documentation
 * (https://ai.google.dev/gemini-api/docs/models) fetched on 2026-12-19:
 *  - `gemini-3.8-flash` (Stable previous-generation Flash; app default for REST text)
 *  - `gemini-3.5-flash-lite` (Stable fast/lightweight)
 *  - `gemini-3.8-live`, `gemini-live-1`, `gemini-4-live` (Live API / BidiGenerateContent)
 *
 * No API keys are hardcoded in source. Live audio streaming is not yet wired in the app,
 * and model selection is not yet exposed in the UI.
 */
object GeminiApiConfig {
    const val BASE_REST_URL = "https://generativelanguage.googleapis.com/v1beta"
    const val WS_LIVE_URL = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

    const val MODEL_LIVE_DEFAULT = "gemini-3.8-live"
    const val MODEL_TEXT_DEFAULT = "gemini-3.8-flash"
    const val MODEL_TEXT_LITE = "gemini-3.5-flash-lite"

    val SUPPORTED_TEXT_MODELS: List<String> = listOf(MODEL_TEXT_DEFAULT, MODEL_TEXT_LITE)
    val SUPPORTED_LIVE_MODELS: List<String> = listOf(
        MODEL_LIVE_DEFAULT,
        "gemini-live-1",
        "gemini-live-duplex-1",
        "gemini-4-live"
    )
}

interface AiBrainProvider {
    suspend fun testConnection(apiKey: String, customEndpoint: String = ""): Result<Long>

    suspend fun generateTextReply(
        apiKey: String,
        prompt: String,
        systemInstruction: String = "",
        customEndpoint: String = ""
    ): Result<String>
}

/** Builds the Mehar Jarvis AI system instruction without leaking secrets. */
object MeharPromptBuilder {
    const val MAX_INSTRUCTION_CHARS = 12_000

    fun build(
        personaInstruction: String = "",
        ownerName: String = "",
        memoryContext: String = ""
    ): String {
        val builder = StringBuilder()
        builder.append(
            "You are Mehar Jarvis AI, a helpful, honest personal AI assistant running locally " +
                "on the Owner's Android phone. Never claim an action succeeded unless it was " +
                "actually executed and verified. Never ask for or store OTPs, passwords, PINs " +
                "or financial credentials."
        )
        val cleanOwner = ownerName.trim().take(80)
        if (cleanOwner.isNotEmpty()) {
            builder.append("\nAddress the Owner as ").append(cleanOwner).append('.')
        }
        val persona = personaInstruction.trim().take(2_000)
        if (persona.isNotEmpty()) {
            builder.append("\nOwner persona preference: ").append(persona)
        }
        val memory = memoryContext.trim()
        if (memory.isNotEmpty()) {
            builder.append("\nUse this verified local Owner Memory context when relevant:\n")
            builder.append(memory)
        }
        return builder.toString().take(MAX_INSTRUCTION_CHARS)
    }
}
