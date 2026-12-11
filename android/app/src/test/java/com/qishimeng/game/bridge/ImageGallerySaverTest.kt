package com.qishimeng.game.bridge

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Looper
import android.util.Base64
import androidx.activity.ComponentActivity
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ImageGallerySaverTest {
    private fun png(): String = ByteArrayOutputStream().use { output ->
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        bitmap.recycle()
        Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }
    private fun await(check: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!check() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("异步操作未完成", check())
    }
    @Test fun returnsOneAfterWritingToGalleryWithoutPermissionPromptOnAndroid10() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        val saver = ImageGallerySaver(activity)
        controller.setup()
        val provider = GalleryImageStoreTest.ImageProvider(File.createTempFile("gallery", ".png", activity.cacheDir))
        ShadowContentResolver.registerProviderInternal("media", provider)
        GalleryImageStoreTest.registerStream(activity, provider)
        val replies = mutableListOf<BridgeResult>()
        saver.save(png(), replies::add)
        await { replies.isNotEmpty() }
        assertEquals(BridgeResult(0, "ok", 1), replies.single())
        assertTrue(provider.file.length() > 0)
        assertNull(shadowOf(activity).lastRequestedPermission)
        saver.close()
        assertEquals(1, replies.size)
        controller.pause().stop().destroy()
    }
    @Test fun invalidImageReturnsParameterErrorAndZero() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val saver = ImageGallerySaver(controller.get())
        controller.setup()
        val replies = mutableListOf<BridgeResult>()
        saver.save("YWJj", replies::add)
        await { replies.isNotEmpty() }
        assertEquals(1001, replies.single().code)
        assertEquals(0, replies.single().data)
        saver.close()
        controller.pause().stop().destroy()
    }
    @Test @Config(sdk = [28]) fun permissionDenialCompletesEveryPendingRequestExactlyOnce() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        val saver = ImageGallerySaver(activity)
        controller.setup()
        val replies = mutableListOf<BridgeResult>()
        saver.save(png(), replies::add)
        saver.save(png(), replies::add)
        var decoded = false
        saver.save("invalid") { decoded = true }
        await { decoded && shadowOf(activity).lastRequestedPermission != null }
        val request = shadowOf(activity).lastRequestedPermission
        assertArrayEquals(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), request.requestedPermissions)
        activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(PackageManager.PERMISSION_DENIED))
        await { replies.size == 2 }
        assertTrue(replies.all { it.code == 9999 && it.data == 0 })
        saver.close()
        assertEquals(2, replies.size)
        controller.pause().stop().destroy()
    }
    @Test @Config(sdk = [28]) fun permissionGrantWritesLegacyImageAndReturnsOne() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val activity = controller.get()
        val saver = ImageGallerySaver(activity)
        controller.setup()
        val provider = GalleryImageStoreTest.ImageProvider(File.createTempFile("legacy", ".png", activity.cacheDir))
        ShadowContentResolver.registerProviderInternal("media", provider)
        GalleryImageStoreTest.registerStream(activity, provider)
        val replies = mutableListOf<BridgeResult>()
        saver.save(png(), replies::add)
        await { shadowOf(activity).lastRequestedPermission != null }
        val request = shadowOf(activity).lastRequestedPermission
        activity.onRequestPermissionsResult(request.requestCode, request.requestedPermissions, intArrayOf(PackageManager.PERMISSION_GRANTED))
        await { replies.isNotEmpty() }
        assertEquals(BridgeResult(0, "ok", 1), replies.single())
        assertTrue(provider.file.length() > 0)
        assertNotNull(provider.inserted!!.getAsString(android.provider.MediaStore.Images.Media.DATA))
        assertFalse(provider.inserted!!.containsKey(android.provider.MediaStore.Images.Media.IS_PENDING))
        assertNull(provider.updated)
        saver.close()
        controller.pause().stop().destroy()
    }
    @Test fun closingBeforeBackgroundDecodeCompletesReturnsZeroOnce() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java)
        val saver = ImageGallerySaver(controller.get())
        controller.setup()
        val replies = mutableListOf<BridgeResult>()
        saver.save(png(), replies::add)
        saver.close()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, replies.size)
        assertEquals(0, replies.single().data)
        assertEquals(9999, replies.single().code)
        controller.pause().stop().destroy()
    }
}
