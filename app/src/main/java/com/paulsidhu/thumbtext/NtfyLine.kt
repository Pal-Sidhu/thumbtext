// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.json.JSONException
import org.json.JSONObject

/** One event from the ntfy JSON stream: "open", "keepalive", "message", and so on. */
data class NtfyEvent(
    val type: String,
    val id: String?,
    val timeSeconds: Long?,
    val message: String?,
)

object NtfyLine {
    /** Reads one line of the stream. Returns null for anything that is not a usable event. */
    fun parse(line: String): NtfyEvent? {
        val obj = try {
            JSONObject(line)
        } catch (e: JSONException) {
            return null
        }

        val type = obj.optString("event", "")
        if (type.isEmpty()) return null

        val id = obj.optString("id", "").ifEmpty { null }
        val time = if (obj.has("time") && !obj.isNull("time")) obj.optLong("time") else null
        val message = if (obj.has("message") && !obj.isNull("message")) obj.optString("message") else null

        // A message event without an id or a body is useless to us.
        if (type == "message" && (id == null || message == null)) return null

        return NtfyEvent(type, id, time, message)
    }
}
