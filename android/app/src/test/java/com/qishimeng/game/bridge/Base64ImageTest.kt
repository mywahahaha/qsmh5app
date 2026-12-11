package com.qishimeng.game.bridge

import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class Base64ImageTest {
    private fun png(): ByteArray = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        output.toByteArray()
    }
    @Test fun acceptsRawAndDataUrlAndPreservesImageBytes() {
        val bytes = png()
        val raw = Base64.encodeToString(bytes, Base64.NO_WRAP)
        listOf(raw, "data:image/png;base64,$raw", "  $raw\n").forEach {
            val image = Base64Image.decode(it)
            assertArrayEquals(bytes, image.bytes)
            assertEquals("image/png", image.mimeType)
            assertEquals("png", image.extension)
        }
    }
    @Test fun rejectsMissingMalformedAndNonImageInput() {
        listOf<Any?>(null, 123, emptyMap<String, String>(), "", " ", "%%%", "YWJj", "data:text/plain;base64,YWJj", "data:image/png,YWJj").forEach {
            assertThrows("输入：$it", IllegalArgumentException::class.java) { Base64Image.decode(it) }
        }
    }
}
