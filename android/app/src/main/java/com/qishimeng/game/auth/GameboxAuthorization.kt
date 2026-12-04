package com.qishimeng.game.auth

import com.google.gson.JsonObject
import com.qishimeng.game.config.isGameboxHttpUrl

data class GameboxAuthorization(
    val gameboxIcon: String,
    val gameIcon: String,
    val appName: String,
    val username: String,
    val mobile: String,
    val cancelLoginText: String,
    val confirmLoginText: String,
    val token: String,
    val data: JsonObject
) {
    companion object {
        fun parse(response: JsonObject, diagnostics: (String) -> Unit = {}): GameboxAuthorization? = runCatching {
            val code = response.get("code")
            if (code == null || !code.isJsonPrimitive || !code.asJsonPrimitive.isNumber) {
                diagnostics("response_invalid_field:code")
                return null
            }
            if (code.asString != "0") {
                diagnostics("response_business_rejected:${code.asString.toIntOrNull() ?: "invalid"}")
                return null
            }
            val data = response.get("data")?.takeIf { it.isJsonObject }?.asJsonObject ?: run {
                diagnostics("response_invalid_field:data")
                return null
            }
            GameboxAuthorization(
                gameboxIcon = data.httpUrl("app_icon"),
                gameIcon = data.httpUrl("game_icon"),
                appName = data.string("app_name"),
                username = data.string("username"),
                mobile = data.get("mobile")
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                    ?.asString?.trim().orEmpty(),
                cancelLoginText = data.string("cancelLoginText"),
                confirmLoginText = data.string("confirmLoginText"),
                token = data.string("token"),
                data = data.deepCopy()
            )
        }.onFailure { exception ->
            diagnostics(if (exception is InvalidField) "response_invalid_field:${exception.field}"
                else "response_parse_failed:${exception.javaClass.simpleName}")
        }.getOrNull()

        private fun JsonObject.string(name: String): String {
            val element = get(name)
            if (element == null || !element.isJsonPrimitive || !element.asJsonPrimitive.isString) throw InvalidField(name)
            return element.asString.trim().takeIf(String::isNotBlank) ?: throw InvalidField(name)
        }

        private fun JsonObject.httpUrl(name: String): String = string(name)
            .takeIf(::isGameboxHttpUrl) ?: throw InvalidField(name)

        private class InvalidField(val field: String) : IllegalArgumentException()
    }
}
