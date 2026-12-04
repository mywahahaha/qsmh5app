package com.qishimeng.game.auth

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GameboxTokenSourceTest {
    @Test fun searchesInAppOrderAndStopsAtFirstMatchingFile() {
        val paths = mutableListOf<String>()
        val reader = GameboxTokenReader { directory, name ->
            val path = directory + name
            paths += path
            when (path) {
                "Allarms/qsm/second.mp3" -> ByteArrayInputStream("\uFEFF  file-token\r\n".toByteArray())
                "Alarms/qsm/third.mp3" -> error("命中后不能继续查找")
                else -> null
            }
        }
        assertEquals("file-token", reader.readFirst(listOf("first", "second", "third")))
        assertEquals(listOf("Alarms/qsm/first.mp3", "Allarms/qsm/first.mp3", "Alarms/qsm/second.mp3", "Allarms/qsm/second.mp3"), paths)
    }

    @Test fun doesNotTryAnotherAccountAfterEmptyUnreadableOrOversizedMatch() {
        for (bytes in listOf("  ".toByteArray(), ByteArray(16 * 1024 + 1) { 65 }, byteArrayOf(0xC3.toByte(), 0x28))) {
            var calls = 0
            val reader = GameboxTokenReader { _, _ -> calls++; ByteArrayInputStream(bytes) }
            assertNull(reader.readFirst(listOf("first", "second")))
            assertEquals(1, calls)
        }
        var calls = 0
        val unreadable = GameboxTokenReader { _, _ -> calls++; throw IOException("denied") }
        assertNull(unreadable.readFirst(listOf("first", "second")))
        assertEquals(1, calls)
    }

    @Test fun rejectsUnsafeNamesWithoutOpeningAnyFile() {
        for (name in listOf("../secret", "a/b", "a\\b", ".", "..", "", "  ", "bad\u0000name")) {
            val reader = GameboxTokenReader { _, _ -> error("不能读取目录外文件") }
            assertNull(name, reader.readFirst(listOf(name)))
        }
    }

    @Test fun diagnosticsSeparateMissingFilesFromInvalidContentAndPermissionFailure() {
        val missingEvents = mutableListOf<String>()
        assertNull(GameboxTokenReader(missingEvents::add) { _, _ -> null }.readFirst(listOf("first")))
        assertTrue(missingEvents.contains("file_not_found"))

        val emptyEvents = mutableListOf<String>()
        assertNull(GameboxTokenReader(emptyEvents::add) { _, _ -> ByteArrayInputStream("  ".toByteArray()) }.readFirst(listOf("first")))
        assertTrue(emptyEvents.contains("file_content_invalid"))

        val deniedEvents = mutableListOf<String>()
        assertNull(GameboxTokenReader(deniedEvents::add) { _, _ -> throw SecurityException("private-token") }.readFirst(listOf("first")))
        assertTrue(deniedEvents.contains("file_read_failed:SecurityException"))
        assertTrue(deniedEvents.none { it.contains("private-token") })
    }
}
