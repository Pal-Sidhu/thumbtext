// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageParserTest {

    private fun ok(body: String): OutgoingSms {
        val result = MessageParser.parse(body)
        assertTrue("expected Ok but got $result", result is ParseResult.Ok)
        return (result as ParseResult.Ok).sms
    }

    private fun reason(body: String): String {
        val result = MessageParser.parse(body)
        assertTrue("expected Rejected but got $result", result is ParseResult.Rejected)
        return (result as ParseResult.Rejected).reason
    }

    @Test
    fun acceptsAValidMessageAndNormalisesTheNumber() {
        val sms = ok("""{"phone":"0412 345 678","text":"Hello there"}""")
        assertEquals("+61412345678", sms.number)
        assertEquals("Hello there", sms.text)
        assertNull(sms.ref)
    }

    @Test
    fun keepsNewLinesInTheText() {
        val sms = ok("""{"phone":"0412345678","text":"Line one\nLine two\r\nLine three"}""")
        assertEquals("Line one\nLine two\nLine three", sms.text)
    }

    @Test
    fun trimsTheText() {
        val sms = ok("""{"phone":"0412345678","text":"  hi  \n"}""")
        assertEquals("hi", sms.text)
    }

    @Test
    fun acceptsAnOptionalRefAndIgnoresUnknownKeys() {
        val sms = ok("""{"phone":"0412345678","text":"hi","ref":"run_8f2k:call-1","extra":123}""")
        assertEquals("run_8f2k:call-1", sms.ref)
    }

    @Test
    fun rejectsBadRefs() {
        assertEquals("ref has bad characters", reason("""{"phone":"0412345678","text":"hi","ref":"has space"}"""))
        assertEquals("ref has bad characters", reason("""{"phone":"0412345678","text":"hi","ref":""}"""))
        assertEquals("ref must be text", reason("""{"phone":"0412345678","text":"hi","ref":42}"""))
        val tooLong = "a".repeat(65)
        assertEquals("ref has bad characters", reason("""{"phone":"0412345678","text":"hi","ref":"$tooLong"}"""))
    }

    @Test
    fun aNullRefIsTreatedAsMissing() {
        assertNull(ok("""{"phone":"0412345678","text":"hi","ref":null}""").ref)
    }

    @Test
    fun rejectsInvalidJson() {
        assertEquals("not valid JSON", reason("hello"))
        assertEquals("not valid JSON", reason(""))
        assertEquals("not valid JSON", reason("[1,2]"))
        assertEquals("not valid JSON", reason("\"just a string\""))
        assertEquals("not valid JSON", reason("""{"phone":"0412345678","text":"hi""""))
    }

    @Test
    fun rejectsMissingOrWrongTypedFields() {
        assertEquals("phone missing", reason("""{"text":"hi"}"""))
        assertEquals("text missing", reason("""{"phone":"0412345678"}"""))
        // A number would lose its leading zero, so the phone must be text.
        assertEquals("phone missing", reason("""{"phone":412345678,"text":"hi"}"""))
        assertEquals("phone missing", reason("""{"phone":null,"text":"hi"}"""))
        assertEquals("text missing", reason("""{"phone":"0412345678","text":["hi"]}"""))
    }

    @Test
    fun rejectsNumbersThatAreNotAustralianMobiles() {
        assertEquals("not an Australian mobile number", reason("""{"phone":"0398765432","text":"hi"}"""))
        assertEquals("not an Australian mobile number", reason("""{"phone":"+14155552671","text":"hi"}"""))
        assertEquals("not an Australian mobile number", reason("""{"phone":"","text":"hi"}"""))
    }

    @Test
    fun rejectsEmptyText() {
        assertEquals("text empty", reason("""{"phone":"0412345678","text":""}"""))
        assertEquals("text empty", reason("""{"phone":"0412345678","text":"   \n  "}"""))
    }

    @Test
    fun enforcesTheTextLengthLimit() {
        val longest = "a".repeat(Limits.MAX_TEXT_CHARS)
        assertEquals(longest, ok("""{"phone":"0412345678","text":"$longest"}""").text)
        val tooLong = "a".repeat(Limits.MAX_TEXT_CHARS + 1)
        assertEquals("text too long", reason("""{"phone":"0412345678","text":"$tooLong"}"""))
    }

    @Test
    fun rejectsControlCharacters() {
        assertEquals("text has control characters", reason("""{"phone":"0412345678","text":"bell\u0007here"}"""))
        assertEquals("text has control characters", reason("""{"phone":"0412345678","text":"nul\u0000here"}"""))
    }

    @Test
    fun rejectsOversizedBodies() {
        val padding = " ".repeat(Limits.MAX_BODY_CHARS)
        assertEquals("message too large", reason(padding + """{"phone":"0412345678","text":"hi"}"""))
    }

    @Test
    fun theRealMessageFitsTheLimits() {
        val text = "Hi Sam, I'm from a pest control company. Thanks for your quote request. " +
            "To give you a fixed price, please reply with:\\n\\n1. Single or double storey?\\n" +
            "2. How many bedrooms?\\n3. Land size, if you know it?\\n4. Indoor, outdoor treatment or both?\\n" +
            "Thanks"
        val sms = ok("""{"phone":"0412345678","text":"$text"}""")
        assertTrue(sms.text.length < Limits.MAX_TEXT_CHARS)
        assertTrue(sms.text.contains("\n1. Single or double storey?"))
    }
}
