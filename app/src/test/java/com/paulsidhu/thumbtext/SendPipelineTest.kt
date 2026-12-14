// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SendPipelineTest {
    private val store = MemoryStore()
    private val sender = FakeSender()
    private val log = FakeLog()
    private var now = 1_800_000_000_000L
    private var idCounter = 0

    private val pipeline = SendPipeline(
        limiter = RateLimiter(store, { now }),
        sender = sender,
        log = log,
        clock = { now },
        newId = { "id${++idCounter}" },
    )

    private val validBody = """{"phone":"0412 345 678","text":"Hello"}"""
    private val nowSeconds get() = now / 1000

    @Test
    fun sendsAValidMessageToTheNormalisedNumber() {
        val outcome = pipeline.handleIncoming(validBody, nowSeconds)

        assertEquals(Outcome.Queued(1), outcome)
        assertEquals(1, sender.calls.size)
        assertEquals("+61412345678", sender.calls[0].number)
        assertEquals("Hello", sender.calls[0].text)
        assertEquals(SendStatus.SENDING, log.entries.single().status)
        assertEquals("…678", log.entries.single().numberEnding)
    }

    @Test
    fun theLogNeverHoldsTheMessageTextOrFullNumber() {
        pipeline.handleIncoming("""{"phone":"0412345678","text":"Secret words"}""", nowSeconds)
        val logged = log.entries.toString()
        assertTrue(!logged.contains("Secret"))
        assertTrue(!logged.contains("412345678"))
    }

    @Test
    fun theSameNumberTwiceInARowIsSkipped() {
        pipeline.handleIncoming(validBody, nowSeconds)
        val second = pipeline.handleIncoming(validBody, nowSeconds)

        assertEquals(Outcome.Skipped("same number within 10 minutes"), second)
        assertEquals(1, sender.calls.size)
        assertEquals(SendStatus.SKIPPED, log.entries.last().status)
    }

    @Test
    fun malformedMessagesAreSkippedAndNothingIsSent() {
        val bodies = listOf("garbage", """{"phone":"0412345678"}""", """{"text":"hi"}""", "[]")
        for (body in bodies) {
            val outcome = pipeline.handleIncoming(body, nowSeconds)
            assertTrue("body: $body", outcome is Outcome.Skipped)
        }
        assertEquals(0, sender.calls.size)
        assertEquals(bodies.size, log.entries.size)
        assertTrue(log.entries.all { it.status == SendStatus.SKIPPED && it.numberEnding == SendPipeline.NO_NUMBER })
    }

    @Test
    fun nonAustralianNumbersAreSkipped() {
        val outcome = pipeline.handleIncoming("""{"phone":"+14155552671","text":"hi"}""", nowSeconds)
        assertEquals(Outcome.Skipped("not an Australian mobile number"), outcome)
        assertEquals(0, sender.calls.size)
    }

    @Test
    fun oldMessagesAreSkipped() {
        val threeHoursAgo = nowSeconds - 3 * 60 * 60
        val outcome = pipeline.handleIncoming(validBody, threeHoursAgo)
        assertEquals(Outcome.Skipped("message too old"), outcome)
        assertEquals(0, sender.calls.size)
    }

    @Test
    fun aMessageJustInsideTheAgeLimitIsSent() {
        val justInside = nowSeconds - Limits.MAX_MESSAGE_AGE_SECONDS + 5
        assertEquals(Outcome.Queued(1), pipeline.handleIncoming(validBody, justInside))
    }

    @Test
    fun aMissingTimestampDoesNotBlockSending() {
        assertEquals(Outcome.Queued(1), pipeline.handleIncoming(validBody, null))
    }

    @Test
    fun theHourlyCapStopsALoop() {
        for (i in 1..Limits.MAX_PER_HOUR) {
            val body = """{"phone":"${testNumber(i)}","text":"hi"}"""
            assertEquals(Outcome.Queued(1), pipeline.handleIncoming(body, nowSeconds))
        }
        val extra = """{"phone":"${testNumber(99)}","text":"hi"}"""
        assertEquals(Outcome.Skipped("hourly limit reached"), pipeline.handleIncoming(extra, nowSeconds))
        assertEquals(Limits.MAX_PER_HOUR, sender.calls.size)
    }

    @Test
    fun aSenderFailureIsLoggedAsFailed() {
        sender.result = SendStart.Failed("SMS permission missing")
        val outcome = pipeline.handleIncoming(validBody, nowSeconds)

        assertEquals(Outcome.Failed("SMS permission missing"), outcome)
        val report = log.partReports.single()
        assertEquals(false, report.second)
        assertEquals("SMS permission missing", report.third)
    }

    @Test
    fun aSenderThatThrowsIsLoggedAsFailedAndDoesNotCrash() {
        val throwing = object : SmsSender {
            override fun send(logId: String, number: String, text: String): SendStart =
                throw IllegalStateException("boom")
        }
        val pipeline = SendPipeline(RateLimiter(MemoryStore(), { now }), throwing, log, { now })

        val outcome = pipeline.handleIncoming(validBody, nowSeconds)
        assertEquals(Outcome.Failed("IllegalStateException"), outcome)
    }

    @Test
    fun theTestButtonCanTextTheSameNumberTwice() {
        assertEquals(Outcome.Queued(1), pipeline.sendTest("0412 345 678", "Test"))
        assertEquals(Outcome.Queued(1), pipeline.sendTest("0412 345 678", "Test"))
        assertEquals(2, sender.calls.size)
    }

    @Test
    fun theTestButtonStillRejectsBadNumbers() {
        assertEquals(
            Outcome.Skipped("not an Australian mobile number"),
            pipeline.sendTest("0398765432", "Test"),
        )
        assertEquals(0, sender.calls.size)
    }
}
