// SPDX-License-Identifier: Apache-2.0
package com.paulsidhu.thumbtext

import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NtfyLineTest {
    @Test
    fun readsAnOpenEvent() {
        val event = NtfyLine.parse("""{"id":"abc123","time":1800000000,"event":"open","topic":"t"}""")
        assertNotNull(event)
        assertEquals("open", event!!.type)
        assertEquals(1800000000L, event.timeSeconds)
    }

    @Test
    fun readsAKeepaliveEvent() {
        val event = NtfyLine.parse("""{"id":"k1","time":1800000045,"event":"keepalive","topic":"t"}""")
        assertEquals("keepalive", event!!.type)
    }

    @Test
    fun readsAMessageEvent() {
        val line = """{"id":"m1","time":1800000100,"event":"message","topic":"t","message":"{\"phone\":\"0412345678\",\"text\":\"hi\"}"}"""
        val event = NtfyLine.parse(line)!!
        assertEquals("message", event.type)
        assertEquals("m1", event.id)
        assertEquals(1800000100L, event.timeSeconds)
        assertEquals("""{"phone":"0412345678","text":"hi"}""", event.message)
    }

    @Test
    fun ignoresLinesThatAreNotEvents() {
        assertNull(NtfyLine.parse(""))
        assertNull(NtfyLine.parse("not json"))
        assertNull(NtfyLine.parse("""{"hello":"world"}"""))
    }

    @Test
    fun ignoresMessageEventsWithoutAnIdOrBody() {
        assertNull(NtfyLine.parse("""{"time":1,"event":"message","message":"x"}"""))
        assertNull(NtfyLine.parse("""{"id":"m1","time":1,"event":"message"}"""))
    }
}

class NtfyStreamUrlTest {
    @Test
    fun buildsTheStreamUrl() {
        assertEquals("https://ntfy.sh/mytopic/json", NtfyStream.buildUrl("https://ntfy.sh", "mytopic", null))
    }

    @Test
    fun removesTrailingSlashesAndAddsSince() {
        assertEquals(
            "https://ntfy.example.com/mytopic/json?since=1800000000",
            NtfyStream.buildUrl("https://ntfy.example.com//", "mytopic", 1800000000L),
        )
    }
}

class SeenIdsTest {
    @Test
    fun reportsRepeatsOnce() {
        val seen = SeenIds(MemoryStore())
        assertTrue(seen.markIfNew("abc"))
        assertFalse(seen.markIfNew("abc"))
        assertTrue(seen.markIfNew("def"))
    }

    @Test
    fun rejectsOddLookingIds() {
        val seen = SeenIds(MemoryStore())
        assertFalse(seen.markIfNew(""))
        assertFalse(seen.markIfNew("has space"))
        assertFalse(seen.markIfNew("new\nline"))
    }

    @Test
    fun remembersOnlyTheLatestIds() {
        val seen = SeenIds(MemoryStore(), capacity = 3)
        for (id in listOf("a", "b", "c", "d")) seen.markIfNew(id)
        // "a" fell out of the list, "d" is still remembered.
        assertTrue(seen.markIfNew("a"))
        assertFalse(seen.markIfNew("d"))
    }

    @Test
    fun survivesARestart() {
        val store = MemoryStore()
        assertTrue(SeenIds(store).markIfNew("abc"))
        assertFalse(SeenIds(store).markIfNew("abc"))
    }
}

class SettingsRulesTest {
    @Test
    fun acceptsLongTopicsOnly() {
        assertTrue(SettingsRules.isValidTopic("a".repeat(16)))
        assertTrue(SettingsRules.isValidTopic("Ab3_-".repeat(10)))
        assertFalse(SettingsRules.isValidTopic("short"))
        assertFalse(SettingsRules.isValidTopic("a".repeat(15)))
        assertFalse(SettingsRules.isValidTopic("a".repeat(65)))
        assertFalse(SettingsRules.isValidTopic("has spaces in it but is long enough"))
        assertFalse(SettingsRules.isValidTopic("slash/inside/the/topic/name"))
        assertFalse(SettingsRules.isValidTopic(""))
    }

    @Test
    fun tokensAreOptionalButMustLookRight() {
        assertTrue(SettingsRules.isValidToken(""))
        assertTrue(SettingsRules.isValidToken("tk_AgQdq7mVBoFD37zQVN29RhuMzNIz2"))
        assertFalse(SettingsRules.isValidToken("password123"))
        assertFalse(SettingsRules.isValidToken("tk_"))
        assertFalse(SettingsRules.isValidToken("tk_abc def12345"))
        assertFalse(SettingsRules.isValidToken("tk_abcdefgh\nX-Evil: 1"))
    }

    @Test
    fun serversMustBeHttps() {
        assertEquals("https://ntfy.sh", SettingsRules.normaliseServer("https://ntfy.sh"))
        assertEquals("https://ntfy.sh", SettingsRules.normaliseServer("  https://ntfy.sh/  "))
        assertEquals("https://ntfy.example.com/sub", SettingsRules.normaliseServer("https://ntfy.example.com/sub/"))
        assertEquals("https://ntfy.example.com:8443", SettingsRules.normaliseServer("https://ntfy.example.com:8443"))
        assertNull(SettingsRules.normaliseServer("http://ntfy.sh"))
        assertNull(SettingsRules.normaliseServer("ntfy.sh"))
        assertNull(SettingsRules.normaliseServer(""))
        assertNull(SettingsRules.normaliseServer("https://"))
        assertNull(SettingsRules.normaliseServer("https://ntfy.sh/?x=1"))
        assertNull(SettingsRules.normaliseServer("https://user:pass@ntfy.sh"))
        assertNull(SettingsRules.normaliseServer("https://ntfy .sh"))
        assertNull(SettingsRules.normaliseServer("ftp://ntfy.sh"))
    }

    @Test
    fun generatedTopicsPassTheTopicRule() {
        val topic = TopicGenerator.generate()
        assertEquals(32, topic.length)
        assertTrue(SettingsRules.isValidTopic(topic))
    }

    @Test
    fun generatedTopicsDiffer() {
        assertFalse(TopicGenerator.generate() == TopicGenerator.generate())
    }

    @Test
    fun theGeneratorUsesTheRandomSourceItIsGiven() {
        assertEquals(TopicGenerator.generate(Random(7)), TopicGenerator.generate(Random(7)))
    }
}
