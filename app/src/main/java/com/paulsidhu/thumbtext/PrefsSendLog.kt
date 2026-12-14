// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The send log, kept as a small JSON list in private storage. Newest entry first, 20 at most. */
class PrefsSendLog(context: Context) : SendLog {
    private val prefs = context.applicationContext.getSharedPreferences("send_log", Context.MODE_PRIVATE)

    override fun append(entry: LogEntry) {
        synchronized(LOCK) {
            val list = read()
            list.add(0, entry)
            while (list.size > Limits.LOG_SIZE) list.removeAt(list.size - 1)
            write(list)
        }
    }

    override fun markPart(id: String, ok: Boolean, total: Int, detail: String?) {
        synchronized(LOCK) {
            val list = read()
            val index = list.indexOfFirst { it.id == id }
            if (index < 0) return
            val entry = list[index]

            var status = entry.status
            var partsOk = entry.partsOk
            var text = entry.detail
            if (ok) {
                partsOk++
            } else {
                status = SendStatus.FAILED
                if (text.isEmpty()) text = detail ?: "failed"
            }
            if (status != SendStatus.FAILED && partsOk >= total) status = SendStatus.SENT

            list[index] = entry.copy(status = status, partsOk = partsOk, partsTotal = total, detail = text)
            write(list)
        }
    }

    /** Newest first. */
    fun entries(): List<LogEntry> = synchronized(LOCK) { read() }

    private fun read(): MutableList<LogEntry> {
        val result = mutableListOf<LogEntry>()
        try {
            val array = JSONArray(prefs.getString(KEY, "[]"))
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                result.add(
                    LogEntry(
                        id = o.getString("id"),
                        timeMs = o.getLong("t"),
                        numberEnding = o.getString("n"),
                        status = SendStatus.valueOf(o.getString("s")),
                        detail = o.optString("d", ""),
                        partsTotal = o.optInt("p", 1),
                        partsOk = o.optInt("k", 0),
                    ),
                )
            }
        } catch (e: JSONException) {
            result.clear()
        } catch (e: IllegalArgumentException) {
            result.clear()
        }
        return result
    }

    private fun write(list: List<LogEntry>) {
        val array = JSONArray()
        for (e in list) {
            array.put(
                JSONObject()
                    .put("id", e.id)
                    .put("t", e.timeMs)
                    .put("n", e.numberEnding)
                    .put("s", e.status.name)
                    .put("d", e.detail)
                    .put("p", e.partsTotal)
                    .put("k", e.partsOk),
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    private companion object {
        const val KEY = "entries"
        val LOCK = Any()
    }
}
