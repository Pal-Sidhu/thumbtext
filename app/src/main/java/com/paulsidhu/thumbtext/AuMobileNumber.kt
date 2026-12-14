// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

/**
 * Accepts Australian mobile numbers only and turns them into one standard form (+614XXXXXXXX).
 *
 * Accepted: 0412 345 678, 0412345678, +61 412 345 678, 61412345678,
 * and the common typos +61 0412 345 678 and +61 (0)412 345 678.
 * Everything else (landlines, 13/1300/1800 numbers, overseas numbers, junk) returns null.
 */
object AuMobileNumber {
    private val NATIONAL_MOBILE = Regex("^4[0-9]{8}$")

    fun normalise(raw: String?): String? {
        if (raw == null) return null
        val text = raw.replace("(0)", "").trim()
        if (text.isEmpty() || text.length > 30) return null

        var hasPlus = false
        val digits = StringBuilder()
        for ((index, c) in text.withIndex()) {
            when {
                c in '0'..'9' -> digits.append(c)
                c == '+' && index == 0 -> hasPlus = true
                c == ' ' || c == '-' || c == '.' || c == '(' || c == ')' -> Unit
                else -> return null
            }
        }

        val d = digits.toString()
        val national = when {
            // 61412345678
            d.startsWith("61") && d.length == 11 -> d.substring(2)
            // 610412345678 (someone typed +61 and also kept the leading 0)
            d.startsWith("610") && d.length == 12 -> d.substring(3)
            // 0412345678 (only without a plus sign)
            !hasPlus && d.startsWith("0") && d.length == 10 -> d.substring(1)
            else -> return null
        }
        if (!NATIONAL_MOBILE.matches(national)) return null
        return "+61$national"
    }

    /** What the log shows instead of the full number: an ellipsis and the last 3 digits. */
    fun ending(normalised: String): String = "…" + normalised.takeLast(3)
}
