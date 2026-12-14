// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RateLimiterTest {
    private val store = MemoryStore()
    private var now = 1_800_000_000_000L
    private val minute = 60_000L

    private fun limiter() = RateLimiter(store, { now })

    private val number = "+61412345678"

    private fun RateLimiter.allows(n: String, enforcePerNumber: Boolean = true): Boolean =
        tryAcquire(n, enforcePerNumber) == RateLimiter.Decision.Allowed

    @Test
    fun theFirstTextToANumberIsAllowed() {
        assertEquals(RateLimiter.Decision.Allowed, limiter().tryAcquire(number))
    }

    @Test
    fun theSameNumberIsBlockedForTenMinutes() {
        val limiter = limiter()
        assertTrue(limiter.allows(number))

        now += 9 * minute + 59_000
        val blocked = limiter.tryAcquire(number)
        assertTrue(blocked is RateLimiter.Decision.Blocked)
        assertEquals("same number within 10 minutes", (blocked as RateLimiter.Decision.Blocked).reason)

        now += 2_000 // now 10 minutes and 1 second after the first text
        assertTrue(limiter.allows(number))
    }

    @Test
    fun aBlockedAttemptDoesNotExtendTheWait() {
        val limiter = limiter()
        assertTrue(limiter.allows(number))
        now += 5 * minute
        assertFalse(limiter.allows(number))
        now += 5 * minute + 1_000
        assertTrue(limiter.allows(number))
    }

    @Test
    fun differentNumbersDoNotBlockEachOther() {
        val limiter = limiter()
        assertTrue(limiter.allows(testNumber(1)))
        assertTrue(limiter.allows(testNumber(2)))
    }

    @Test
    fun stopsAtThirtyTextsAnHour() {
        val limiter = limiter()
        for (i in 1..30) {
            assertTrue("text $i should be allowed", limiter.allows(testNumber(i)))
        }
        val blocked = limiter.tryAcquire(testNumber(31))
        assertTrue(blocked is RateLimiter.Decision.Blocked)
        assertEquals("hourly limit reached", (blocked as RateLimiter.Decision.Blocked).reason)
    }

    @Test
    fun theHourlyLimitFreesUpAfterAnHour() {
        val limiter = limiter()
        for (i in 1..30) limiter.allows(testNumber(i))
        assertFalse(limiter.allows(testNumber(31)))

        now += 61 * minute
        assertTrue(limiter.allows(testNumber(31)))
    }

    @Test
    fun theHourlyLimitIsARollingWindow() {
        val limiter = limiter()
        for (i in 1..15) limiter.allows(testNumber(i)) // at minute 0
        now += 30 * minute
        for (i in 16..30) limiter.allows(testNumber(i)) // at minute 30
        assertFalse(limiter.allows(testNumber(31)))

        now += 31 * minute // minute 61: the first 15 have expired, the second 15 have not
        for (i in 31..45) {
            assertTrue("text $i should be allowed", limiter.allows(testNumber(i)))
        }
        assertFalse(limiter.allows(testNumber(46)))
    }

    @Test
    fun limitsSurviveARestart() {
        assertTrue(limiter().allows(number))
        // A brand new limiter sharing the same saved data, like the app after a reboot.
        assertFalse(limiter().allows(number))
    }

    @Test
    fun savedDataHoldsNoPhoneNumbers() {
        limiter().allows(number)
        val saved = store.values.values.joinToString("\n")
        assertFalse(saved.contains("412345678"))
        assertFalse(saved.contains("+61"))
    }

    @Test
    fun theTestButtonSkipsTheTenMinuteRuleButStillCountsTowardTheHourlyLimit() {
        val limiter = limiter()
        assertTrue(limiter.allows(number, enforcePerNumber = false))
        assertTrue(limiter.allows(number, enforcePerNumber = false))
        for (i in 1..28) assertTrue(limiter.allows(number, enforcePerNumber = false))
        // 30 sends so far, so even the test button is now stopped.
        assertFalse(limiter.allows(number, enforcePerNumber = false))
    }

    @Test
    fun savedEntriesDatedInTheFutureAreIgnored() {
        val future = now + 24 * 60 * minute
        store.putString(RateLimiter.STORE_KEY, (1..40).joinToString("\n") { "$future:abcdef$it" })
        assertTrue(limiter().allows(number))
    }

    @Test
    fun garbageInTheSavedDataDoesNotBreakTheLimiter() {
        store.putString(RateLimiter.STORE_KEY, "nonsense\n::\nabc:def\n12:34:56")
        assertTrue(limiter().allows(number))
    }
}
