package io.github.cleydyr.auvasa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshPolicyTest {
    private val now = 1_800_000_000L

    private fun fetch(
        lastAttempt: Long? = now - 60,
        failures: Int = 0,
        nextBus: Long? = now + 300,
        screenOn: Boolean = true,
        powerSave: Boolean = false,
    ) = RefreshPolicy.shouldFetch(now, lastAttempt, failures, nextBus, screenOn, powerSave)

    @Test
    fun fetchesOnceAMinute() {
        assertTrue(fetch())
        assertTrue(fetch(lastAttempt = null))
        assertTrue(fetch(lastAttempt = now - 52))
        assertFalse(fetch(lastAttempt = now - 20))
    }

    @Test
    fun staysQuietWhenNobodyBenefits() {
        assertFalse(fetch(screenOn = false))
        assertFalse(fetch(powerSave = true))
        assertFalse(fetch(nextBus = null))
        assertFalse(fetch(nextBus = now + 2 * 3600))
    }

    @Test
    fun backsOffAfterFailures() {
        assertEquals(listOf(60L, 120L, 240L, 480L, 900L, 900L), (0..5).map(RefreshPolicy::intervalSeconds))
        assertEquals(900L, RefreshPolicy.intervalSeconds(1000))
        assertFalse(fetch(failures = 1))
        assertTrue(fetch(failures = 1, lastAttempt = now - 120))
    }

    @Test
    fun clockMovedBackwardsDoesNotBlock() {
        assertTrue(fetch(lastAttempt = now + 3600))
    }
}
