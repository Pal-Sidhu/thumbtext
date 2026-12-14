// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

enum class SendStatus {
    /** Handed to the phone's SMS system, waiting for the result. */
    SENDING,

    /** The phone's SMS system reported every part as sent to the network. */
    SENT,

    /** The phone's SMS system reported a problem. */
    FAILED,

    /** We chose not to send (bad message, limit reached, too old). */
    SKIPPED,
}

/**
 * One line in the send log. It deliberately holds no message text, no name and no full number.
 */
data class LogEntry(
    val id: String,
    val timeMs: Long,
    /** For example "...678", or a dash when there was no usable number. */
    val numberEnding: String,
    val status: SendStatus,
    /** Short reason for FAILED or SKIPPED, empty otherwise. */
    val detail: String,
    val partsTotal: Int = 1,
    val partsOk: Int = 0,
)

interface SendLog {
    fun append(entry: LogEntry)

    /** Called once per SMS part when the phone reports the result. */
    fun markPart(id: String, ok: Boolean, total: Int, detail: String?)
}
