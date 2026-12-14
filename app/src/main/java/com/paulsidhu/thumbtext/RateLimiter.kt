// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import java.security.MessageDigest

/** Tiny storage interface so the logic can be tested without Android. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
}

/**
 * Stops loops and floods:
 *  - the same number is texted at most once per 10 minutes
 *  - at most 30 texts per hour in total
 *
 * Counters are saved, so a reboot or app restart does not reset them. Numbers are not stored,
 * only a short fingerprint (the first 16 hex characters of a SHA-256 hash).
 */
class RateLimiter(
    private val store: KeyValueStore,
    private val clock: () -> Long,
    private val perNumberWindowMs: Long = Limits.PER_NUMBER_WINDOW_MS,
    private val maxPerHour: Int = Limits.MAX_PER_HOUR,
    private val hourWindowMs: Long = Limits.HOURLY_WINDOW_MS,
) {
    sealed interface Decision {
        object Allowed : Decision
        data class Blocked(val reason: String) : Decision
    }

    private class Event(val timeMs: Long, val fingerprint: String)

    /**
     * Checks the limits and, if the text may go out, records it.
     * [enforcePerNumber] is false only for the in-app test button, which still counts toward the hourly cap.
     */
    fun tryAcquire(number: String, enforcePerNumber: Boolean = true): Decision {
        return synchronized(LOCK) {
            val now = clock()
            val fingerprint = fingerprint(number)
            val events = load(now)

            if (enforcePerNumber &&
                events.any { it.fingerprint == fingerprint && now - it.timeMs < perNumberWindowMs }
            ) {
                return@synchronized Decision.Blocked("same number within 10 minutes")
            }
            if (events.size >= maxPerHour) {
                return@synchronized Decision.Blocked("hourly limit reached")
            }

            events.add(Event(now, fingerprint))
            save(events)
            Decision.Allowed
        }
    }

    /** Reads saved events, dropping anything older than an hour or dated in the future. */
    private fun load(now: Long): MutableList<Event> {
        val events = mutableListOf<Event>()
        val saved = store.getString(STORE_KEY) ?: return events
        for (line in saved.lineSequence()) {
            val parts = line.split(':')
            if (parts.size != 2) continue
            val time = parts[0].toLongOrNull() ?: continue
            if (time > now || now - time >= hourWindowMs) continue
            events.add(Event(time, parts[1]))
        }
        return events
    }

    private fun save(events: List<Event>) {
        store.putString(STORE_KEY, events.joinToString("\n") { "${it.timeMs}:${it.fingerprint}" })
    }

    private fun fingerprint(number: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(number.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { "%02x".format(it) }.take(16)
    }

    companion object {
        const val STORE_KEY = "rate_events"
        private val LOCK = Any()
    }
}
