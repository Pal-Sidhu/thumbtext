// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import java.util.UUID

/** What the phone's SMS system said when we handed it a text. */
sealed interface SendStart {
    data class Queued(val parts: Int) : SendStart
    data class Failed(val reason: String) : SendStart
}

/** Implemented by the real Android sender, and by a fake in tests. */
interface SmsSender {
    fun send(logId: String, number: String, text: String): SendStart
}

sealed interface Outcome {
    data class Queued(val parts: Int) : Outcome
    data class Skipped(val reason: String) : Outcome
    data class Failed(val reason: String) : Outcome
}

/**
 * The whole decision flow in one place:
 * too old? valid message? Australian mobile? within limits? then send, and log what happened.
 */
class SendPipeline(
    private val limiter: RateLimiter,
    private val sender: SmsSender,
    private val log: SendLog,
    private val clock: () -> Long,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    /** For a message that arrived from ntfy. [eventTimeSeconds] is ntfy's own timestamp, if known. */
    fun handleIncoming(body: String, eventTimeSeconds: Long?): Outcome {
        val nowSeconds = clock() / 1000
        if (eventTimeSeconds != null && nowSeconds - eventTimeSeconds > Limits.MAX_MESSAGE_AGE_SECONDS) {
            return skip(NO_NUMBER, "message too old")
        }
        return when (val parsed = MessageParser.parse(body)) {
            is ParseResult.Rejected -> skip(NO_NUMBER, parsed.reason)
            is ParseResult.Ok -> deliver(parsed.sms, enforcePerNumber = true)
        }
    }

    /** For the in-app test button: same checks, except the 10-minute rule for the same number. */
    fun sendTest(rawNumber: String, text: String): Outcome {
        val number = AuMobileNumber.normalise(rawNumber)
            ?: return skip(NO_NUMBER, "not an Australian mobile number")
        return deliver(OutgoingSms(number, text, null), enforcePerNumber = false)
    }

    private fun deliver(sms: OutgoingSms, enforcePerNumber: Boolean): Outcome {
        val ending = AuMobileNumber.ending(sms.number)

        val decision = limiter.tryAcquire(sms.number, enforcePerNumber)
        if (decision is RateLimiter.Decision.Blocked) return skip(ending, decision.reason)

        val id = newId()
        log.append(LogEntry(id, clock(), ending, SendStatus.SENDING, ""))

        val start = try {
            sender.send(id, sms.number, sms.text)
        } catch (e: Exception) {
            SendStart.Failed(e.javaClass.simpleName)
        }

        return when (start) {
            is SendStart.Queued -> Outcome.Queued(start.parts)
            is SendStart.Failed -> {
                log.markPart(id, ok = false, total = 1, detail = start.reason)
                Outcome.Failed(start.reason)
            }
        }
    }

    private fun skip(ending: String, reason: String): Outcome {
        log.append(LogEntry(newId(), clock(), ending, SendStatus.SKIPPED, reason))
        return Outcome.Skipped(reason)
    }

    companion object {
        /** Shown in the log when there was no usable number (an em dash). */
        const val NO_NUMBER = "—"
    }
}
