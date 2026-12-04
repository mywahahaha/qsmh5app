package com.qishimeng.game.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.qishimeng.game.auth.GameInfo
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(
    private val transport: HttpTransport = UrlConnectionTransport()
) {
    /** 无请求体的通知接口，不要求响应包含 JSON 业务数据。 */
    fun get(url: String, gameInfo: GameInfo, privacyAgreed: Boolean): ApiResponse {
        val response = transport.execute(ApiRequest(
            method = "GET",
            url = url,
            body = "",
            headers = GameHeaders.toMap(gameInfo, privacyAgreed)
        ))
        if (response.httpStatus !in 200..299) throw ApiHttpException(response.httpStatus)
        return response
    }

    fun post(url: String, body: String, gameInfo: GameInfo, privacyAgreed: Boolean): JsonApiResult {
        val request = ApiRequest(
            method = "POST",
            url = url,
            body = body,
            headers = GameHeaders.toMap(gameInfo, privacyAgreed) + ("Content-Type" to "application/json; charset=utf-8")
        )
        val response = transport.execute(request)
        return Gson().fromJson(response.body, JsonApiResult::class.java)
    }

    fun postHeartbeat(url: String, gameInfo: GameInfo, privacyAgreed: Boolean): HeartbeatResponse {
        val request = ApiRequest(
            method = "POST",
            url = url,
            body = "{}",
            headers = GameHeaders.toMap(gameInfo, privacyAgreed) + ("Content-Type" to "application/json; charset=utf-8")
        )
        val response = transport.execute(request)
        if (response.httpStatus !in 200..299) throw java.io.IOException("心跳请求失败 HTTP ${response.httpStatus}")
        return HeartbeatResponseParser.parse(response.body)
    }

    /** 授权验证保留原始结构，避免反序列化把缺失的 code 默认为 0。 */
    fun postCheckedObject(url: String, body: String, gameInfo: GameInfo, privacyAgreed: Boolean): JsonObject {
        val response = transport.execute(ApiRequest(
            method = "POST", url = url, body = body,
            headers = GameHeaders.toMap(gameInfo, privacyAgreed) + ("Content-Type" to "application/json; charset=utf-8")
        ))
        if (response.httpStatus !in 200..299) throw ApiHttpException(response.httpStatus)
        return JsonParser.parseString(response.body).asJsonObject
    }

    companion object {
        const val INIT_URL = "https://box.74meng.com/h5_app/init"
        const val ACTIVATE_URL = "https://box.74meng.com/h5_app/activate"
    }
}

private class UrlConnectionTransport : HttpTransport {
    override fun execute(request: ApiRequest): ApiResponse {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = request.method
            // GET 通知只发送至指定地址，避免重定向转发身份 Header。
            if (request.method == "GET") connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.doOutput = request.method == "POST"
            for ((name, value) in request.headers) {
                connection.setRequestProperty(name, value)
            }
            if (connection.doOutput) connection.outputStream.use { stream ->
                stream.write(request.body.toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            ApiResponse(status, stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
        } finally {
            connection.disconnect()
        }
    }
}
