package com.mehar.jarvis.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceTextNormalizerTest {

    @Test
    fun collapsesWhitespaceAndTrims() {
        assertEquals("Hello Mehar", VoiceTextNormalizer.forSpeech("  Hello \n\t Mehar  "))
    }

    @Test
    fun capsLength() {
        val long = "a".repeat(VoiceTextNormalizer.MAX_SPEAK_CHARS + 500)
        assertEquals(VoiceTextNormalizer.MAX_SPEAK_CHARS, VoiceTextNormalizer.forSpeech(long).length)
    }

    @Test
    fun blankStaysBlank() {
        assertTrue(VoiceTextNormalizer.forSpeech(" \n ").isEmpty())
    }
}
