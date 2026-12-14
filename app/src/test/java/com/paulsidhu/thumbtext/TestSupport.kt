// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

/** In-memory storage so the logic can be tested without Android. */
class MemoryStore : KeyValueStore {
    val values = mutableMapOf<String, String>()

    override fun getString(key: String): String? = values[key]

    override fun putString(key: String, value: String) {
        values[key] = value
    }
}

/** Records what would have been sent, and can be told to fail. */
class FakeSender(var result: SendStart = SendStart.Queued(1)) : SmsSender {
    data class Call(val logId: String, val number: String, val text: String)

    val calls = mutableListOf<Call>()

    override fun send(logId: String, number: String, text: String): SendStart {
        calls.add(Call(logId, number, text))
        return result
    }
}

/** Keeps log entries in a list. */
class FakeLog : SendLog {
    val entries = mutableListOf<LogEntry>()
    val partReports = mutableListOf<Triple<String, Boolean, String?>>()

    override fun append(entry: LogEntry) {
        entries.add(entry)
    }

    override fun markPart(id: String, ok: Boolean, total: Int, detail: String?) {
        partReports.add(Triple(id, ok, detail))
    }
}

/** A valid, different Australian mobile for each [i]. */
fun testNumber(i: Int): String = "+614" + i.toString().padStart(8, '0')
