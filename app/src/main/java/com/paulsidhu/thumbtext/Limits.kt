// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

/** Every safety limit in one place. */
object Limits {
    /** The same number is never texted twice inside this window. */
    const val PER_NUMBER_WINDOW_MS = 10L * 60 * 1000

    /** Window used for the overall cap. */
    const val HOURLY_WINDOW_MS = 60L * 60 * 1000

    /** Most texts the app will send in one hour, to any numbers. */
    const val MAX_PER_HOUR = 30

    /** Messages older than this are ignored, so a lead never gets a text hours late. */
    const val MAX_MESSAGE_AGE_SECONDS = 2L * 60 * 60

    /** ntfy messages are at most 4096 bytes; anything bigger is not ours. */
    const val MAX_BODY_CHARS = 4096

    /** Longest text we accept (about 4 normal text parts). */
    const val MAX_TEXT_CHARS = 612

    /** Refuse anything the phone would split into more parts than this. */
    const val MAX_SMS_PARTS = 5

    /** How many entries the send log keeps. */
    const val LOG_SIZE = 20

    /** How many ntfy message ids are remembered to avoid double sends. */
    const val SEEN_IDS_SIZE = 100
}
