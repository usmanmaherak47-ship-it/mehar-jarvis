package com.mehar.jarvis.ai.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiEndpointPolicyTest {

    @Test
    fun emptyCustomEndpointUsesVerifiedOfficialBaseUrl() {
        val result = GeminiEndpointPolicy.resolveBaseUrl("")
        assertTrue(result.isSuccess)
        assertEquals(GeminiApiConfig.BASE_REST_URL, result.getOrThrow())
    }

    @Test
    fun rejectsCleartextAndMalformedEndpoints() {
        assertTrue(GeminiEndpointPolicy.resolveBaseUrl("http://generativelanguage.googleapis.com/v1beta").isFailure)
        assertTrue(GeminiEndpointPolicy.resolveBaseUrl("not a url").isFailure)
        assertTrue(GeminiEndpointPolicy.resolveBaseUrl("ftp://example.com/v1beta").isFailure)
    }

    @Test
    fun rejectsEmbeddedCredentialsAndTrimsTrailingSlash() {
        assertTrue(GeminiEndpointPolicy.resolveBaseUrl("https://user:pass@example.com/v1beta").isFailure)
        val result = GeminiEndpointPolicy.resolveBaseUrl("https://example.com/custom/v1beta/")
        assertTrue(result.isSuccess)
        assertEquals("https://example.com/custom/v1beta", result.getOrThrow())
    }

    @Test
    fun modelMetadataUrlUsesOfficialModelsPath() {
        val result = GeminiEndpointPolicy.modelMetadataUrl("")
        assertTrue(result.isSuccess)
        assertEquals(
            "${GeminiApiConfig.BASE_REST_URL}/models/${GeminiApiConfig.MODEL_TEXT_DEFAULT}",
            result.getOrThrow()
        )
        assertTrue(GeminiEndpointPolicy.modelMetadataUrl("http://example.com/v1beta").isFailure)
    }

    @Test
    fun generateContentUrlUsesVerifiedModelPathAndRejectsBadModels() {
        val url = GeminiEndpointPolicy.generateContentUrl("").getOrThrow()
        assertEquals(
            "${GeminiApiConfig.BASE_REST_URL}/models/${GeminiApiConfig.MODEL_TEXT_DEFAULT}:generateContent",
            url
        )
        assertTrue(GeminiEndpointPolicy.generateContentUrl("", "models/").isFailure)
        assertTrue(GeminiEndpointPolicy.generateContentUrl("", "../evil").isFailure)
        assertTrue(GeminiEndpointPolicy.generateContentUrl("http://example.com/v1beta").isFailure)
        val lite = GeminiEndpointPolicy.generateContentUrl("", GeminiApiConfig.MODEL_TEXT_LITE).getOrThrow()
        assertTrue(lite.endsWith("/models/${GeminiApiConfig.MODEL_TEXT_LITE}:generateContent"))
    }

    @Test
    fun requestPayloadIncludesSystemInstructionAndPrompt() {
        val body = GeminiPayloads.buildGenerateContentBody("Hello", "Be honest")
        val root = com.google.gson.JsonParser.parseString(body).asJsonObject
        val system = root.getAsJsonObject("system_instruction")
            .getAsJsonArray("parts")[0].asJsonObject.get("text").asString
        assertEquals("Be honest", system)
        val content = root.getAsJsonArray("contents")[0].asJsonObject
        assertEquals("user", content.get("role").asString)
        assertEquals("Hello", content.getAsJsonArray("parts")[0].asJsonObject.get("text").asString)
        assertEquals(2048, root.getAsJsonObject("generationConfig").get("maxOutputTokens").asInt)
    }

    @Test
    fun responseParsingSkipsThoughtPartsAndReadsErrors() {
        val body = """
            {"candidates":[{"content":{"parts":[
              {"text":"internal reasoning","thought":true},
              {"text":"Hello "},
              {"text":"Owner"}
            ]},"finishReason":"STOP"}]}
        """.trimIndent()
        assertEquals("Hello Owner", GeminiPayloads.extractReplyText(body))
        assertEquals("STOP", GeminiPayloads.extractFinishReason(body))
        assertEquals(null, GeminiPayloads.extractReplyText("""{"candidates":[]}"""))
        assertEquals(
            "API key not valid",
            GeminiPayloads.extractErrorMessage("""{"error":{"code":400,"message":"API key not valid"}}""")
        )
        assertEquals(
            "Gemini request failed (HTTP 400): API key not valid",
            "Gemini request failed (HTTP 400): " + GeminiPayloads.extractErrorMessage(
                """{"error":{"message":"API key not valid"}}"""
            )
        )
    }

    @Test
    fun errorMessageRedactsSecrets() {
        val fakeKey = "AI" + "zaSyA1234567890abcdefghijklmnopqrstuv"
        val detail = GeminiPayloads.extractErrorMessage(
            """{"error":{"message":"bad key $fakeKey"}}"""
        )
        assertTrue(!detail.contains(fakeKey.take(18)))
        assertTrue(detail.contains("[REDACTED]"))
    }

    @Test
    fun promptBuilderIncludesIdentityOwnerAndMemoryWithinLimit() {
        val prompt = MeharPromptBuilder.build(
            personaInstruction = "Concise and warm",
            ownerName = "Mehar",
            memoryContext = "context"
        )
        assertTrue(prompt.contains("Mehar Jarvis AI"))
        assertTrue(prompt.contains("Mehar"))
        assertTrue(prompt.contains("Concise and warm"))
        assertTrue(prompt.contains("context"))
        assertTrue(prompt.contains("OTPs"))
    }
}
