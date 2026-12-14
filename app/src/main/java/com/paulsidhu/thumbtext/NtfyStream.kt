// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The server answered, but not with 200 (for example 401 or 403 for a wrong token). */
class HttpStatusException(val code: Int) : IOException("HTTP $code")

/**
 * One connection to a topic's JSON stream (GET <server>/<topic>/json).
 * [listen] blocks and calls [onEvent] for every line until the server closes the connection,
 * an error happens, or [cancel] is called. Reconnecting is the caller's job.
 */
class NtfyStream(
    private val url: String,
    private val token: String?,
) {
    @Volatile
    private var connection: HttpURLConnection? = null

    @Volatile
    private var cancelled = false

    fun listen(onEvent: (NtfyEvent) -> Unit) {
        val conn = URL(url).openConnection() as HttpURLConnection
        connection = conn
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 15_000
            // ntfy sends a keepalive about every 45 seconds, so silence for 2 minutes means a dead link.
            conn.readTimeout = 120_000
            // Compressed streams can hold lines back, so ask for plain text.
            conn.setRequestProperty("Accept-Encoding", "identity")
            conn.setRequestProperty("Accept", "application/x-ndjson")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")

            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw HttpStatusException(code)

            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (!cancelled) {
                    val line = reader.readLine() ?: break
                    if (line.isBlank()) continue
                    val event = NtfyLine.parse(line) ?: continue
                    onEvent(event)
                }
            }
        } finally {
            conn.disconnect()
            connection = null
        }
    }

    /** Safe to call from any thread, including the main thread. */
    fun cancel() {
        cancelled = true
        val conn = connection ?: return
        // Closing a connection on the main thread can be refused, so do it on a helper thread.
        Thread {
            try {
                conn.disconnect()
            } catch (e: Exception) {
                // Already closed, nothing to do.
            }
        }.start()
    }

    companion object {
        /** since = only replay messages from this time on (Unix seconds). Null means live messages only. */
        fun buildUrl(server: String, topic: String, sinceSeconds: Long?): String {
            val base = server.trimEnd('/')
            val since = if (sinceSeconds != null) "?since=$sinceSeconds" else ""
            return "$base/$topic/json$since"
        }
    }
}
