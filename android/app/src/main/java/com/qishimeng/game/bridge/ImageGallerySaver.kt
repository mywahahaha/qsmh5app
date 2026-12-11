package com.qishimeng.game.bridge

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/** 在主线程接收请求与交付回调，解码及相册写入在独立线程执行。 */
class ImageGallerySaver(private val activity: ComponentActivity) : AutoCloseable {
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "qsm-gallery-save").apply { isDaemon = true }
    }
    private val store by lazy { GalleryImageStore(activity.applicationContext) }
    private val active = mutableSetOf<(BridgeResult) -> Unit>()
    private val waiting = mutableListOf<Pair<Base64Image, (BridgeResult) -> Unit>>()
    @Volatile private var closed = false
    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val pending = waiting.toList()
        waiting.clear()
        pending.forEach { (image, finish) ->
            if (granted && !closed) write(image, finish)
            else finish(BridgeResult(9999, "未获得相册写入权限", 0))
        }
    }

    fun save(argument: Any?, callback: (BridgeResult) -> Unit) {
        if (closed) { callback(BridgeResult(9999, "页面已关闭", 0)); return }
        lateinit var finish: (BridgeResult) -> Unit
        finish = { result -> if (active.remove(finish)) callback(result) }
        active.add(finish)
        worker.execute {
            if (closed) return@execute
            val result = try { Result.success(Base64Image.decode(argument)) }
            catch (error: Exception) { Result.failure(error) }
            catch (_: OutOfMemoryError) { Result.failure(IllegalArgumentException("图片过大，无法处理")) }
            main.post {
                if (!closed) result.fold(
                    onSuccess = { image -> withPermission(image, finish) },
                    onFailure = { finish(BridgeResult(if (it is IllegalArgumentException) 1001 else 9999, it.message ?: "图片处理失败", 0)) }
                )
            }
        }
    }

    private fun withPermission(image: Base64Image, finish: (BridgeResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= 29 || ContextCompat.checkSelfPermission(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            write(image, finish)
        } else {
            waiting.add(image to finish)
            if (waiting.size == 1) {
                try { permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
                catch (_: Exception) {
                    val pending = waiting.toList()
                    waiting.clear()
                    pending.forEach { it.second(BridgeResult(9999, "无法申请相册写入权限", 0)) }
                }
            }
        }
    }

    private fun write(image: Base64Image, finish: (BridgeResult) -> Unit) {
        worker.execute {
            if (closed) return@execute
            val result = try {
                store.save(image)
                BridgeResult(0, "ok", 1)
            } catch (_: Exception) { BridgeResult(9999, "保存图片失败", 0) }
            main.post { finish(result) }
        }
    }

    override fun close() {
        closed = true
        waiting.clear()
        active.toList().forEach { it(BridgeResult(9999, "页面已关闭", 0)) }
        worker.shutdownNow()
    }
}
