// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.json.JSONException
import org.json.JSONObject

/** A text that passed every check and is ready to send. */
data class OutgoingSms(
    /** Normalised, e.g. +61412345678. */
    val number: String,
    val text: String,
    /** Optional caller reference, handy for tracing. Never sent to the customer. */
    val ref: String?,
)

sealed interface ParseResult {
    data class Ok(val sms: OutgoingSms) : ParseResult
    data class Rejected(val reason: String) : ParseResult
}

/**
 * The message format, kept deliberately small:
 *
 *     {"phone": "0412 345 678", "text": "Hello", "ref": "optional-id"}
 *
 * "phone" and "text" are required strings. "ref" is optional. Extra keys are ignored.
 * Anything that does not fit is rejected, and nothing is sent.
 */
object MessageParser {
    private val REF = Regex("^[A-Za-z0-9_.:-]{1,64}$")

    fun parse(body: String): ParseResult {
        if (body.length > Limits.MAX_BODY_CHARS) return ParseResult.Rejected("message too large")

        val obj = try {
            JSONObject(body)
        } catch (e: JSONException) {
            return ParseResult.Rejected("not valid JSON")
        }

        val phoneRaw = obj.opt("phone") as? String
            ?: return ParseResult.Rejected("phone missing")
        val textRaw = obj.opt("text") as? String
            ?: return ParseResult.Rejected("text missing")

        val number = AuMobileNumber.normalise(phoneRaw)
            ?: return ParseResult.Rejected("not an Australian mobile number")

        val text = textRaw.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (text.isEmpty()) return ParseResult.Rejected("text empty")
        if (text.length > Limits.MAX_TEXT_CHARS) return ParseResult.Rejected("text too long")
        if (text.any { isBadControlChar(it) }) return ParseResult.Rejected("text has control characters")

        var ref: String? = null
        if (obj.has("ref") && !obj.isNull("ref")) {
            val refRaw = obj.opt("ref") as? String
                ?: return ParseResult.Rejected("ref must be text")
            if (!REF.matches(refRaw)) return ParseResult.Rejected("ref has bad characters")
            ref = refRaw
        }

        return ParseResult.Ok(OutgoingSms(number, text, ref))
    }

    /** New lines and tabs are fine; other control characters are not. */
    private fun isBadControlChar(c: Char): Boolean =
        (c < ' ' && c != '\n' && c != '\t') || c == '\u007f'
}
