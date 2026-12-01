package com.qishimeng.game.auth

import com.google.gson.JsonObject
import com.qishimeng.game.config.GameboxConfig
import com.qishimeng.game.network.ApiClient
import com.qishimeng.game.network.ApiHttpException

class GameboxLoginService(
    private val apiClient: ApiClient,
    private val tokenSource: GameboxTokenSource,
    private val diagnostics: (String) -> Unit = {}
) {
    fun prepare(config: GameboxConfig?, gameInfo: GameInfo, privacyAgreed: Boolean): GameboxAuthorization? {
        if (!privacyAgreed || config == null) {
            diagnostics(if (!privacyAgreed) "privacy_not_agreed" else "config_unavailable")
            return null
        }
        return try {
            val token = tokenSource.readFirst(config.apps)?.takeIf(String::isNotBlank) ?: run {
                diagnostics("token_unavailable")
                return null
            }
            val body = JsonObject().apply { addProperty("token", token) }.toString()
            diagnostics("verify_request_started")
            val response = apiClient.postCheckedObject(config.apiUrl, body, gameInfo, true)
            diagnostics("verify_response_received")
            GameboxAuthorization.parse(response, diagnostics).also {
                diagnostics(if (it == null) "verify_response_invalid" else "authorization_ready")
            }
        } catch (exception: Exception) {
            diagnostics(if (exception is ApiHttpException) "verify_http_failed:${exception.httpStatus}"
                else "verify_failed:${exception.javaClass.simpleName}")
            null
        }
    }
}
