package dev.yashgarg.qbit.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushEventTest {
    @Test
    fun vapidRequiresUncompressedBase64UrlPublicKey() {
        val key =
            java.util.Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(ByteArray(65).apply { this[0] = 4 })
        assertEquals(true, validVapidKey(key))
        assertEquals(false, validVapidKey(key.drop(1)))
        assertEquals(false, validVapidKey("-".repeat(87)))
        assertEquals(false, validVapidKey("!".repeat(87)))
    }

    @Test
    fun acceptsEncryptedEventsWithOptionalNames() {
        for (type in listOf("completed", "added", "checked", "test")) {
            val json = """{"type":"$type","name":"字幕"}"""
            assertEquals(PushEvent(type, "字幕"), PushEvent.parse(json.encodeToByteArray(), true))
        }
        assertEquals(
            PushEvent("completed"),
            PushEvent.parse("""{"type":"completed"}""".encodeToByteArray(), true),
        )
    }

    @Test
    fun rejectsPlaintextInvalidAndUnsupportedMessages() {
        assertNull(PushEvent.parse("""{"type":"completed"}""".encodeToByteArray(), false))
        for (invalid in
            listOf(
                "",
                "{}",
                "null",
                "bad",
                """{"type":"unknown"}""",
                """{"type":"added","name":"${"a".repeat(513)}"}""",
            )) {
            assertNull(PushEvent.parse(invalid.encodeToByteArray(), true))
        }
        assertNull(PushEvent.parse(byteArrayOf(-1), true))
        assertNull(PushEvent.parse(ByteArray(3994), true))
    }
}
