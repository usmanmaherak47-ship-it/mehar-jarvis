package com.mehar.jarvis.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechErrorMessagesTest {

    @Test
    fun permissionAndNoMatchErrorsAreHonest() {
        assertEquals(
            "Microphone permission is required.",
            SpeechErrorMessages.describe(android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        )
        assertEquals(
            "No matching speech was recognized.",
            SpeechErrorMessages.describe(android.speech.SpeechRecognizer.ERROR_NO_MATCH)
        )
        assertTrue(SpeechErrorMessages.describe(-999).contains("-999"))
        assertNotEquals(
            SpeechErrorMessages.describe(android.speech.SpeechRecognizer.ERROR_AUDIO),
            SpeechErrorMessages.describe(android.speech.SpeechRecognizer.ERROR_CLIENT)
        )
    }
}
