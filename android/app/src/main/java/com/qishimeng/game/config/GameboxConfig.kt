package com.qishimeng.game.config

import com.google.gson.JsonElement
import java.net.URI

data class GameboxConfig(val apiUrl: String, val apps: List<String>) {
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
            GameboxConfig(api, apps.distinct())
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
