package com.mehar.jarvis.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerMemoryBackupCodecTest {

    private fun sampleItems(): List<OwnerMemoryItem> = listOf(
        OwnerMemoryItem(
            id = 1L,
            category = OwnerMemoryCategory.OWNER_PROFILE,
            title = "Owner",
            content = "Name: Mehar",
            updatedAtMillis = 1_700_000_000_000L
        ),
        OwnerMemoryItem(
            id = 2L,
            category = OwnerMemoryCategory.IMPORTANT_INSTRUCTIONS,
            title = "Rules",
            content = "Never store OTPs or passwords.",
            updatedAtMillis = 1_700_000_100_000L
        )
    )

    @Test
    fun roundTripsAllCategoriesWithFreshIds() {
        val items = OwnerMemoryCategory.entries.mapIndexed { index, category ->
            OwnerMemoryItem(
                id = index + 10L,
                category = category,
                title = "Title $index",
                content = "Content $index",
                updatedAtMillis = 1_700_000_000_000L + index
            )
        }
        val backup = OwnerMemoryBackupCodec.encrypt(
            items = items,
            passphrase = "correct horse".toCharArray(),
            exportedAtMillis = 1_700_000_999_000L
        ).getOrThrow()

        assertTrue(backup.size > 40)
        assertEquals("MJBK1", String(backup, 0, 5, Charsets.US_ASCII))
        assertTrue(!String(backup, Charsets.ISO_8859_1).contains("Never"))
        assertTrue(!String(backup, Charsets.ISO_8859_1).contains("Owner"))

        val restored = OwnerMemoryBackupCodec.decrypt(
            backup,
            "correct horse".toCharArray()
        ).getOrThrow()

        assertEquals(items.size, restored.size)
        items.zip(restored).forEach { (original, copy) ->
            assertEquals(0L, copy.id)
            assertEquals(original.category, copy.category)
            assertEquals(original.title, copy.title)
            assertEquals(original.content, copy.content)
            assertEquals(original.updatedAtMillis, copy.updatedAtMillis)
        }
    }

    @Test
    fun encryptingSamePayloadTwiceUsesFreshSaltAndIv() {
        val items = sampleItems()
        val a = OwnerMemoryBackupCodec.encrypt(items, "pass1234".toCharArray(), 10L).getOrThrow()
        val b = OwnerMemoryBackupCodec.encrypt(items, "pass1234".toCharArray(), 10L).getOrThrow()
        assertNotEquals(a.toList(), b.toList())
    }

    @Test
    fun wrongPassphraseFails() {
        val backup = OwnerMemoryBackupCodec.encrypt(sampleItems(), "rightpass".toCharArray(), 10L)
            .getOrThrow()
        assertTrue(OwnerMemoryBackupCodec.decrypt(backup, "wrongpass".toCharArray()).isFailure)
    }

    @Test
    fun tamperedCiphertextFailsAuthentication() {
        val backup = OwnerMemoryBackupCodec.encrypt(sampleItems(), "rightpass".toCharArray(), 10L)
            .getOrThrow()
        val tampered = backup.copyOf()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0x01).toByte()
        assertTrue(OwnerMemoryBackupCodec.decrypt(tampered, "rightpass".toCharArray()).isFailure)
    }

    @Test
    fun malformedAndTruncatedBackupsFail() {
        assertTrue(OwnerMemoryBackupCodec.decrypt(ByteArray(0), "rightpass".toCharArray()).isFailure)
        assertTrue(OwnerMemoryBackupCodec.decrypt(ByteArray(80), "rightpass".toCharArray()).isFailure)
        val wrongMagic = ByteArray(80) { 1 }
        assertTrue(OwnerMemoryBackupCodec.decrypt(wrongMagic, "rightpass".toCharArray()).isFailure)
    }

    @Test
    fun shortPassphraseIsRejected() {
        assertTrue(OwnerMemoryBackupCodec.encrypt(sampleItems(), "abc".toCharArray(), 10L).isFailure)
        val valid = OwnerMemoryBackupCodec.encrypt(sampleItems(), "abcd".toCharArray(), 10L)
        assertTrue(valid.isSuccess)
    }
}
