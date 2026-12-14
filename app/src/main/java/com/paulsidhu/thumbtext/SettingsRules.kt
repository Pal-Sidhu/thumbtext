// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import java.net.URI
import java.net.URISyntaxException
import java.security.SecureRandom
import java.util.Random

/** Rules for what the settings screen accepts. Pure code, so it is unit tested. */
object SettingsRules {
    const val DEFAULT_SERVER = "https://ntfy.sh"

    // A topic is a password, so insist on a long one. ntfy allows letters, digits, _ and -.
    private val TOPIC = Regex("^[A-Za-z0-9_-]{16,64}$")
    private val TOKEN = Regex("^tk_[A-Za-z0-9]{8,64}$")

    fun isValidTopic(topic: String): Boolean = TOPIC.matches(topic)

    /** An empty token is fine (no login). Otherwise it must look like an ntfy access token. */
    fun isValidToken(token: String): Boolean = token.isEmpty() || TOKEN.matches(token)

    /**
     * Returns a clean server address, or null if it is not acceptable.
     * Only https is allowed, so the topic and token are never sent in plain text.
     */
    fun normaliseServer(raw: String): String? {
        val text = raw.trim().trimEnd('/')
        if (text.isEmpty() || text.any { it.isWhitespace() }) return null
        val uri = try {
            URI(text)
        } catch (e: URISyntaxException) {
            return null
        }
        if (uri.scheme?.lowercase() != "https") return null
        if (uri.host.isNullOrEmpty()) return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.rawUserInfo != null) return null
        return text
    }
}

/** Makes a long random topic name, which works like a password. */
object TopicGenerator {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"

    fun generate(random: Random = SecureRandom(), length: Int = 32): String =
        buildString {
            repeat(length) { append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        }
}
