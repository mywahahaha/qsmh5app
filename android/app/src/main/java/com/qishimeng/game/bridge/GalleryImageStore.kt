package com.qishimeng.game.bridge

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.util.UUID

internal class GalleryImageStore(private val context: Context) {
    @Suppress("DEPRECATION")
    fun save(image: Base64Image) {
        val resolver = context.contentResolver
        val name = "QSM_${UUID.randomUUID()}.${image.extension}"
        var legacyFile: File? = null
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, image.mimeType)
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QSMH5App")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val directory = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "QSMH5App")
                if (!directory.isDirectory && !directory.mkdirs()) throw IOException("无法创建相册目录")
                legacyFile = File(directory, name)
                put(MediaStore.Images.Media.DATA, legacyFile!!.absolutePath)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("无法创建相册图片")
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("无法打开相册图片")
            output.use { it.write(image.bytes) }
            if (Build.VERSION.SDK_INT >= 29) {
                val published = resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
                if (published != 1) throw IOException("无法发布相册图片")
            } else {
                MediaScannerConnection.scanFile(context, arrayOf(legacyFile!!.absolutePath), arrayOf(image.mimeType), null)
            }
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            legacyFile?.delete()
            throw error
        }
    }
}
