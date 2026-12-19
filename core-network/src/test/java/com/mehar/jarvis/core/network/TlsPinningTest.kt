package com.mehar.jarvis.core.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TlsPinningTest {

    private val validPin = "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="

    @Test
    fun rejectsBlankHostAndPortOrSchemeHost() {
        assertTrue(TlsPinning.build("", listOf(validPin)).isFailure)
        assertTrue(TlsPinning.build("https://example.com", listOf(validPin)).isFailure)
        assertTrue(TlsPinning.build("example.com:443", listOf(validPin)).isFailure)
        assertTrue(TlsPinning.build("example.com/path", listOf(validPin)).isFailure)
    }

    @Test
    fun rejectsEmptyAndMalformedPins() {
        assertTrue(TlsPinning.build("example.com", emptyList()).isFailure)
        assertTrue(TlsPinning.build("example.com", listOf("   ")).isFailure)
        assertTrue(TlsPinning.build("example.com", listOf("sha256/short")).isFailure)
        assertTrue(TlsPinning.build("example.com", listOf("md5/abc")).isFailure)
    }

    @Test
    fun buildsPinnerForValidHostAndPins() {
        val result = TlsPinning.build("  Example.COM ", listOf(validPin, " "))
        assertTrue(result.isSuccess)
        val pinner = result.getOrThrow()
        assertFalse(pinner.toString().isBlank())
    }
}
