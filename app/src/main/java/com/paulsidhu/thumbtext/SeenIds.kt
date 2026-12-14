// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

/**
 * Remembers the last few ntfy message ids so the same message is never texted twice,
 * for example when the connection drops and ntfy replays recent messages.
 */
class SeenIds(
    private val store: KeyValueStore,
    private val capacity: Int = Limits.SEEN_IDS_SIZE,
) {
    private val idPattern = Regex("^[A-Za-z0-9_-]{1,64}$")

    /** Returns true the first time an id is seen, false for repeats and for ids that look wrong. */
    fun markIfNew(id: String): Boolean {
        return synchronized(LOCK) {
            if (!idPattern.matches(id)) return@synchronized false
            val ids = (store.getString(KEY) ?: "").lines().filter { it.isNotEmpty() }.toMutableList()
            if (id in ids) return@synchronized false
            ids.add(id)
            while (ids.size > capacity) ids.removeAt(0)
            store.putString(KEY, ids.joinToString("\n"))
            true
        }
    }

    companion object {
        private const val KEY = "seen_ids"
        private val LOCK = Any()
    }
}
