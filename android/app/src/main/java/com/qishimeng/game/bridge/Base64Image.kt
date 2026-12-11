package com.qishimeng.game.bridge

import android.graphics.BitmapFactory
import android.util.Base64

internal data class Base64Image(val bytes: ByteArray, val mimeType: String, val extension: String) {
    companion object {
        private const val MAX_INPUT_LENGTH = 24 * 1024 * 1024
        private const val MAX_PIXELS = 16_000_000L
        fun decode(argument: Any?): Base64Image {
            require(argument is String && argument.isNotBlank()) { "base64 必须为非空字符串" }
            require(argument.length <= MAX_INPUT_LENGTH) { "图片 Base64 超过 24 MiB 限制" }
            val input = argument.trim()
            val payload = if (input.startsWith("data:", ignoreCase = true)) {
                val comma = input.indexOf(',')
                require(comma > 0 && input.substring(0, comma).matches(Regex("data:image/[a-zA-Z0-9.+-]+;base64", RegexOption.IGNORE_CASE))) {
                    "图片 Data URL 格式无效"
                }
                input.substring(comma + 1)
            } else input
            val encoded = payload.filterNot { it.isWhitespace() }
            require(encoded.isNotEmpty() && encoded.matches(Regex("[A-Za-z0-9+/]+={0,2}"))) { "Base64 格式无效" }
            val bytes = try { Base64.decode(encoded, Base64.DEFAULT) }
            catch (_: IllegalArgumentException) { throw IllegalArgumentException("Base64 格式无效") }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            require(options.outWidth > 0 && options.outHeight > 0) { "无法识别图片" }
            require(options.outWidth.toLong() * options.outHeight <= MAX_PIXELS) { "图片不能超过 1600 万像素" }
            val extension = when (options.outMimeType) {
                "image/png" -> "png"
                "image/jpeg" -> "jpg"
                "image/webp" -> "webp"
                "image/gif" -> "gif"
                "image/bmp", "image/x-ms-bmp" -> "bmp"
                else -> throw IllegalArgumentException("不支持的图片格式")
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IllegalArgumentException("图片数据损坏")
            bitmap.recycle()
            return Base64Image(bytes, options.outMimeType, extension)
        }
    }
}
