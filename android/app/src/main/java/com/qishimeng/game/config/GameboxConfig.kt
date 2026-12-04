package com.qishimeng.game.config

import com.google.gson.JsonElement
import java.net.URI

data class GameboxConfig(
    val apiUrl: String,
    val apps: List<String>,
    val widthPercent: Int,
    val heightPercent: Int
) {
    companion object {
        // 此配置为可选登录分支，任何格式错误均不能中断初始化。
        fun parse(element: JsonElement?): GameboxConfig? = runCatching {
            val root = element?.asJsonObject ?: return null
            val android = root.getAsJsonObject("android") ?: return null
            val open = android.get("open") ?: return null
            if (!open.isJsonPrimitive || !open.asJsonPrimitive.isNumber || open.asString != "1") return null
            val api = root.get("api")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                ?.asString?.trim()?.takeIf(::isGameboxHttpUrl) ?: return null
            val apps = android.getAsJsonArray("app")?.map { value ->
                require(value.isJsonPrimitive && value.asJsonPrimitive.isString)
                value.asString.also { require(isGameboxAppName(it)) }
            }?.takeIf { it.isNotEmpty() } ?: return null
            fun percentage(name: String): Int {
                val value = root.get(name) ?: error("gamebox.$name 缺失")
                require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber)
                return value.asString.toInt().also { require(it in 1..100) }
            }
            GameboxConfig(api, apps.distinct(), percentage("width"), percentage("height"))
        }.getOrNull()
    }
}

internal fun isGameboxAppName(value: String): Boolean = value.isNotBlank() && value.length <= 255 &&
    value == value.trim() && value !in setOf(".", "..") &&
    value.none { it == '/' || it == '\\' || it == ':' || it.isISOControl() }

internal fun isGameboxHttpUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null
}.getOrDefault(false)
