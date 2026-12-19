package com.mehar.jarvis.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenVisionPolicyTest {

    @Test
    fun defaultConfigIsValidAndBoundsAreEnforced() {
        val config = ScreenCaptureConfig()
        assertTrue(config.validate().isSuccess)
        assertTrue(ScreenCaptureConfig(maxWidth = 100).validate().isFailure)
        assertTrue(ScreenCaptureConfig(frameIntervalMillis = 100L).validate().isFailure)
        assertTrue(ScreenCaptureConfig(maxSessionMinutes = 0).validate().isFailure)
        assertTrue(ScreenCaptureConfig(maxSessionMinutes = 31).validate().isFailure)
    }

    @Test
    fun scalingKeepsAspectRatioAndNeverUpscales() {
        val config = ScreenCaptureConfig(maxWidth = 768, maxHeight = 768)
        assertEquals(432 to 768, config.scaledSize(1080, 1920).getOrThrow())
        assertEquals(400 to 300, config.scaledSize(400, 300).getOrThrow())
        assertTrue(config.scaledSize(0, 100).isFailure)
    }

    @Test
    fun freshConsentIsRequiredAndSessionsAutoStop() {
        assertTrue(ScreenCapturePolicy.canStartNewSession(ScreenCaptureState.IDLE, hasFreshConsent = true))
        assertFalse(ScreenCapturePolicy.canStartNewSession(ScreenCaptureState.IDLE, hasFreshConsent = false))
        assertFalse(ScreenCapturePolicy.canStartNewSession(ScreenCaptureState.ACTIVE, hasFreshConsent = true))
        val config = ScreenCaptureConfig(maxSessionMinutes = 10)
        assertFalse(ScreenCapturePolicy.shouldAutoStop(599_999L, config))
        assertTrue(ScreenCapturePolicy.shouldAutoStop(600_000L, config))
    }

    private fun node(
        text: String = "",
        desc: String = "",
        pkg: String = "com.whatsapp",
        password: Boolean = false,
        children: List<UiNodeSnapshot> = emptyList()
    ) = UiNodeSnapshot(
        text = text,
        contentDescription = desc,
        packageName = pkg,
        isPassword = password,
        children = children
    )

    @Test
    fun groundingSkipsPasswordFieldsAndTheirSubtrees() {
        val tree = node(
            children = listOf(
                node(text = "Chats", pkg = "com.whatsapp"),
                node(
                    pkg = "com.whatsapp",
                    password = true,
                    children = listOf(node(text = "secret", pkg = "com.whatsapp"))
                )
            )
        )
        val nodes = UiGroundingEngine.collectNodes(tree)
        assertEquals(listOf("Chats"), nodes.map { it.label })
    }

    @Test
    fun groundingRefusesSensitivePackages() {
        val tree = node(text = "Balance", pkg = "com.bank.app")
        assertTrue(UiGroundingEngine.collectNodes(tree).isEmpty())
        val unknown = node(text = "Balance", pkg = "")
        assertTrue(UiGroundingEngine.collectNodes(unknown).isEmpty())
    }

    @Test
    fun groundingRedactsOtpLikeLabelsAndCapsNodes() {
        val tree = node(
            pkg = "com.whatsapp",
            children = listOf(
                node(text = "Your OTP is 123456", pkg = "com.whatsapp"),
                node(desc = "Search", pkg = "com.whatsapp")
            )
        )
        val nodes = UiGroundingEngine.collectNodes(tree)
        assertEquals(listOf("[REDACTED]", "Search"), nodes.map { it.label })
        assertEquals(listOf("Search"), UiGroundingEngine.findMatches(nodes, "sea").map { it.label })

        val huge = node(
            pkg = "com.whatsapp",
            children = (1..(UiGroundingEngine.MAX_NODES + 50)).map {
                node(text = "Item $it", pkg = "com.whatsapp")
            }
        )
        assertEquals(UiGroundingEngine.MAX_NODES, UiGroundingEngine.collectNodes(huge).size)
    }

    @Test
    fun sanitizerCollapsesWhitespaceAndCapsLength() {
        assertEquals("Hello world", UiGroundingEngine.sanitizeLabel("  Hello \n\t world  "))
        assertEquals("", UiGroundingEngine.sanitizeLabel("   "))
        val long = "a".repeat(UiGroundingEngine.MAX_LABEL_CHARS + 20)
        assertEquals(UiGroundingEngine.MAX_LABEL_CHARS, UiGroundingEngine.sanitizeLabel(long).length)
    }
}
