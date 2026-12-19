package com.mehar.jarvis.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun onlyIdempotentMethodsAreRetryable() {
        assertTrue(RetryPolicy.isRetryableMethod("GET"))
        assertTrue(RetryPolicy.isRetryableMethod("head"))
        assertTrue(RetryPolicy.isRetryableMethod("OPTIONS"))
        assertFalse(RetryPolicy.isRetryableMethod("POST"))
        assertFalse(RetryPolicy.isRetryableMethod("PUT"))
        assertFalse(RetryPolicy.isRetryableMethod("DELETE"))
        assertFalse(RetryPolicy.isRetryableMethod("PATCH"))
    }

    @Test
    fun retryableStatusCodesAreBoundedToTransientFailures() {
        assertTrue(RetryPolicy.isRetryableStatus(408))
        assertTrue(RetryPolicy.isRetryableStatus(429))
        assertTrue(RetryPolicy.isRetryableStatus(500))
        assertTrue(RetryPolicy.isRetryableStatus(503))
        assertFalse(RetryPolicy.isRetryableStatus(400))
        assertFalse(RetryPolicy.isRetryableStatus(401))
        assertFalse(RetryPolicy.isRetryableStatus(403))
        assertFalse(RetryPolicy.isRetryableStatus(404))
        assertFalse(RetryPolicy.isRetryableStatus(200))
    }

    @Test
    fun shouldRetryRespectsMethodRetryBudgetAndFailureKind() {
        assertTrue(RetryPolicy.shouldRetry("GET", 0, 1, statusCode = 503))
        assertFalse(RetryPolicy.shouldRetry("GET", 1, 1, statusCode = 503))
        assertFalse(RetryPolicy.shouldRetry("POST", 0, 3, statusCode = 503))
        assertTrue(RetryPolicy.shouldRetry("GET", 0, 2, ioFailure = true))
        assertFalse(RetryPolicy.shouldRetry("GET", 0, 2, statusCode = 401))
        assertFalse(RetryPolicy.shouldRetry("GET", 0, 2))
        assertFalse(RetryPolicy.shouldRetry("GET", 0, 0, statusCode = 503))
    }

    @Test
    fun backoffIsExponentialAndCapped() {
        assertEquals(0L, RetryPolicy.backoffDelayMillis(0, baseDelayMillis = 100L))
        assertEquals(100L, RetryPolicy.backoffDelayMillis(1, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
        assertEquals(200L, RetryPolicy.backoffDelayMillis(2, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
        assertEquals(400L, RetryPolicy.backoffDelayMillis(3, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
        assertEquals(800L, RetryPolicy.backoffDelayMillis(4, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
        assertEquals(1_000L, RetryPolicy.backoffDelayMillis(5, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
        assertEquals(1_000L, RetryPolicy.backoffDelayMillis(50, baseDelayMillis = 100L, maxDelayMillis = 1_000L))
    }
}
