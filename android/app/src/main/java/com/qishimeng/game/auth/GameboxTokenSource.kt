package com.qishimeng.game.auth

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.qishimeng.game.config.isGameboxAppName
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

fun interface GameboxTokenSource {
    fun readFirst(apps: List<String>): String?
}

/** null 表示文件不存在；已命中但无法读取时，openFile 应抛出异常以终止账号遍历。 */
class GameboxTokenReader(
    private val diagnostics: (String) -> Unit = {},
    private val openFile: (directory: String, filename: String) -> InputStream?
) : GameboxTokenSource {
    override fun readFirst(apps: List<String>): String? = try {
        require(apps.all(::isGameboxAppName))
        var token: String? = null
        var matched = false
        search@ for (app in apps) {
            for (directory in listOf("${Environment.DIRECTORY_ALARMS}/qsm/", "Allarms/qsm/")) {
                val stream = openFile(directory, "$app.mp3") ?: continue
                matched = true
                diagnostics("file_found")
                token = stream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(1024)
                    while (output.size() <= MAX_TOKEN_BYTES) {
                        val count = input.read(buffer, 0, minOf(buffer.size, MAX_TOKEN_BYTES + 1 - output.size()))
                        if (count == -1) break
                        if (count == 0) throw IOException("文件读取无进展")
                        output.write(buffer, 0, count)
                    }
                    require(output.size() <= MAX_TOKEN_BYTES)
                    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(output.toByteArray())).toString()
                        .removePrefix("\uFEFF").trim()
                        .takeIf { it.isNotBlank() && it.none(Char::isISOControl) }
                }
                break@search
            }
        }
        diagnostics(if (!matched) "file_not_found" else if (token == null) "file_content_invalid" else "token_read")
        token
    } catch (exception: Exception) {
        // 只记录异常类型，不记录可能含有路径、文件内容或 Token 的异常消息。
        diagnostics("file_read_failed:${exception.javaClass.simpleName}")
        null
    }

    companion object { private const val MAX_TOKEN_BYTES = 16 * 1024 }
}

class AndroidGameboxTokenSource(context: Context, private val diagnostics: (String) -> Unit = {}) : GameboxTokenSource {
    private val resolver = context.applicationContext.contentResolver
    private val reader = GameboxTokenReader(diagnostics, ::openFile)

    override fun readFirst(apps: List<String>): String? = reader.readFirst(apps)

    private fun openFile(directory: String, filename: String): InputStream? {
        if (Build.VERSION.SDK_INT >= 29) {
            // 查询失败时仍尝试平台允许的直接读取；已命中 URI 后读取失败则终止。
            val uri = runCatching {
                resolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Audio.Media._ID),
                    "${MediaStore.Audio.Media.RELATIVE_PATH} = ? AND ${MediaStore.Audio.Media.DISPLAY_NAME} = ? AND ${MediaStore.Audio.Media.IS_PENDING} = 0",
                    arrayOf(directory, filename), null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cursor.getLong(0))
                    else null
                }
            }.onFailure { diagnostics("media_query_failed:${it.javaClass.simpleName}") }.getOrNull()
            if (uri != null) {
                diagnostics("media_file_found")
                return resolver.openInputStream(uri) ?: throw IOException("无法读取授权文件")
            }
            diagnostics("media_file_not_visible")
        }
        @Suppress("DEPRECATION")
        val file = File(Environment.getExternalStorageDirectory(), directory + filename)
        if (!file.isFile) {
            diagnostics("direct_file_not_visible")
            return null
        }
        diagnostics("direct_file_found")
        return file.inputStream()
    }
}
