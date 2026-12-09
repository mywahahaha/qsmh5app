package com.qishimeng.game.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import org.robolectric.RuntimeEnvironment
import android.content.Context
import java.io.File
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class GalleryImageStoreTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private lateinit var provider: ImageProvider
    @Before fun setup() {
        provider = ImageProvider(File.createTempFile("gallery", ".png", context.cacheDir))
        ShadowContentResolver.registerProviderInternal("media", provider)
        registerStream(context, provider)
    }
    @Test fun publishesOnlyAfterWritingOriginalBytes() {
        val bytes = byteArrayOf(1, 2, 3)
        GalleryImageStore(context).save(Base64Image(bytes, "image/png", "png"))
        assertArrayEquals(bytes, provider.file.readBytes())
        assertEquals(1, provider.inserted!!.getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertEquals("image/png", provider.inserted!!.getAsString(MediaStore.Images.Media.MIME_TYPE))
        assertEquals(0, provider.updated!!.getAsInteger(MediaStore.Images.Media.IS_PENDING))
        assertFalse(provider.deleted)
    }
    @Test fun failedPublicationRemovesPartialGalleryEntry() {
        provider.failUpdate = true
        assertThrows(Exception::class.java) {
            GalleryImageStore(context).save(Base64Image(byteArrayOf(1), "image/png", "png"))
        }
        assertTrue(provider.deleted)
    }
    @Test fun failedWriteRemovesPartialGalleryEntry() {
        provider.failOpen = true
        assertThrows(Exception::class.java) {
            GalleryImageStore(context).save(Base64Image(byteArrayOf(1), "image/png", "png"))
        }
        assertTrue(provider.deleted)
        assertNull(provider.updated)
    }
    companion object {
        fun registerStream(context: Context, provider: ImageProvider) {
            org.robolectric.Shadows.shadowOf(context.contentResolver).registerOutputStreamSupplier(
                Uri.parse("content://media/external/images/media/123")
            ) {
                if (provider.failOpen) throw IllegalStateException("写入失败")
                java.io.FileOutputStream(provider.file)
            }
        }
    }
    class ImageProvider(val file: File) : ContentProvider() {
        var inserted: ContentValues? = null
        var updated: ContentValues? = null
        var deleted = false
        var failUpdate = false
        var failOpen = false
        override fun onCreate() = true
        override fun insert(uri: Uri, values: ContentValues?): Uri {
            inserted = ContentValues(values)
            return Uri.parse("content://media/external/images/media/123")
        }
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
            assertTrue(file.length() > 0)
            updated = ContentValues(values)
            return if (failUpdate) 0 else 1
        }
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int { deleted = true; return 1 }
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            if (failOpen) throw java.io.IOException("写入失败")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
        }
        override fun getType(uri: Uri) = "image/png"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
    }
}
