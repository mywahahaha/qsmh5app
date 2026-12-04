package com.qishimeng.game.auth

import com.google.gson.JsonParser
import com.qishimeng.game.config.GameboxConfig
import com.qishimeng.game.network.ApiClient
import com.qishimeng.game.network.ApiResponse
import com.qishimeng.game.network.HttpTransport
import org.junit.Assert.*
import org.junit.Test

class GameboxLoginServiceTest {
    private val info = GameInfo("channel", 92, "1.0.1", "old", "android", "device")
    private val config = GameboxConfig("https://example.com/verify", listOf("first", "second"), 80, 60)

    @Test fun postsFileTokenAndKeepsReturnedAuthorizationInMemory() {
        var requests = 0
        val service = GameboxLoginService(ApiClient(HttpTransport { request ->
            requests++
            assertEquals("POST", request.method)
            assertEquals(config.apiUrl, request.url)
            assertEquals("file-token", JsonParser.parseString(request.body).asJsonObject["token"].asString)
            assertEquals("92", request.headers["Gameid"])
            ApiResponse(200, validResponse)
        }), GameboxTokenSource { apps ->
            assertEquals(listOf("first", "second"), apps)
            "file-token"
        })
        val authorization = service.prepare(config, info, true)!!
        assertEquals("business-token", authorization.token)
        assertEquals("骑士盟游戏盒", authorization.appName)
        assertEquals("ceshi0203", authorization.username)
        assertEquals("180****2115", authorization.mobile)
        assertEquals("business-token", authorization.data["token"].asString)
        assertEquals(1, requests)
    }

    @Test fun verificationResponseDoesNotNeedWindowDimensions() {
        val response = JsonParser.parseString(validResponse).asJsonObject
        response.getAsJsonObject("data").remove("width")
        response.getAsJsonObject("data").remove("height")
        val service = GameboxLoginService(
            ApiClient(HttpTransport { ApiResponse(200, response.toString()) }),
            GameboxTokenSource { "file-token" }
        )
        assertNotNull("窗口尺寸来自初始化配置，验证响应不必重复提供", service.prepare(config, info, true))
    }

    @Test fun skipsWithoutPrivacyConfigOrFileContent() {
        val neverRead = GameboxTokenSource { error("不应读取文件") }
        val api = ApiClient(HttpTransport { error("不应请求接口") })
        assertNull(GameboxLoginService(api, neverRead).prepare(config, info, false))
        assertNull(GameboxLoginService(api, neverRead).prepare(null, info, true))
        for (token in listOf(null, "", "  ")) {
            assertNull(GameboxLoginService(api, GameboxTokenSource { token }).prepare(config, info, true))
        }
        assertNull(GameboxLoginService(api, GameboxTokenSource { throw SecurityException() }).prepare(config, info, true))
    }

    @Test fun acceptsProductionAppIconAndEmptyMobileWithoutFallingBack() {
        // 复现真机响应结构；账号 Token 使用测试值，不记录真实凭证。
        val body = validResponse.replace("ceshi0203", "ceshi09022").replace("180****2115", "")
        val service = GameboxLoginService(ApiClient(HttpTransport { ApiResponse(200, body) }), GameboxTokenSource { "file-token" })
        val authorization = service.prepare(config, info, true)
        assertNotNull("code=0 且 app_icon 有效时应进入待授权状态", authorization)
        authorization!!
        assertEquals("https://example.com/box.png", authorization.gameboxIcon)
        assertEquals("", authorization.mobile)
        assertEquals("ceshi09022", authorization.username)
        assertEquals("business-token", authorization.token)
        assertTrue(authorization.data.has("app_icon"))
    }

    @Test fun usesOnlyAppIconAndRejectsMissingOrInvalidAppIcon() {
        val body = JsonParser.parseString(validResponse).asJsonObject
        val data = body.getAsJsonObject("data")
        data.addProperty("gamebox_icon", "https://example.com/legacy-box.png")
        assertEquals("https://example.com/box.png", GameboxAuthorization.parse(body)!!.gameboxIcon)
        data.remove("app_icon")
        assertNull("不再用旧字段补全 app_icon", GameboxAuthorization.parse(body))
        for (invalid in listOf("null", "123", "\"\"", "\"file:///private/icon\"")) {
            data.add("app_icon", JsonParser.parseString(invalid))
            assertNull(GameboxAuthorization.parse(body))
        }
    }

    @Test fun optionalMobileNeverBlocksOtherwiseValidAuthorization() {
        for (value in listOf(null, "null", "\"\"", "\"  \"", "123", "false", "[]", "{}")) {
            val body = JsonParser.parseString(validResponse).asJsonObject
            val data = body.getAsJsonObject("data")
            if (value == null) data.remove("mobile") else data.add("mobile", JsonParser.parseString(value))
            val authorization = GameboxAuthorization.parse(body)
            assertNotNull("可选 mobile=$value 不应阻断授权", authorization)
            assertEquals("", authorization!!.mobile)
        }
    }

    @Test fun rejectsHttpErrorsMissingCodeAndMalformedAuthorization() {
        for (body in listOf(
            validResponse.replace("\"code\":0,", ""),
            validResponse.replace("\"code\":0", "\"code\":1"),
            validResponse.replace("\"code\":0", "\"code\":0.1"),
            validResponse.replace("\"code\":0", "\"code\":\"0\""),
            validResponse.replace("business-token", " "),
            validResponse.replace("\"token\":\"business-token\"", "\"token\":123"),
            validResponse.replace("https://example.com/box.png", "file:///private/icon"),
            "{}", "null", "[]", "{bad", "{\"code\":0,\"data\":null}"
        )) {
            val service = GameboxLoginService(ApiClient(HttpTransport { ApiResponse(200, body) }), GameboxTokenSource { "file" })
            assertNull(body, service.prepare(config, info, true))
        }
        for (status in listOf(301, 401, 500)) {
            val service = GameboxLoginService(ApiClient(HttpTransport { ApiResponse(status, validResponse) }), GameboxTokenSource { "file" })
            assertNull("HTTP $status", service.prepare(config, info, true))
        }
        val offline = GameboxLoginService(ApiClient(HttpTransport { throw java.io.IOException() }), GameboxTokenSource { "file" })
        assertNull(offline.prepare(config, info, true))
    }

    @Test fun diagnosticsDistinguishMissingFileFromRejectedResponseWithoutLoggingTokens() {
        val fileEvents = mutableListOf<String>()
        val missing = GameboxLoginService(ApiClient(HttpTransport { error("无文件时不能请求") }), GameboxTokenSource { null }, fileEvents::add)
        assertNull(missing.prepare(config, info, true))
        assertTrue(fileEvents.contains("token_unavailable"))
        assertFalse(fileEvents.contains("verify_request_started"))

        val responseEvents = mutableListOf<String>()
        val rejected = GameboxLoginService(ApiClient(HttpTransport { ApiResponse(200, """{"code":9,"msg":"file-token"}""") }), GameboxTokenSource { "file-token" }, responseEvents::add)
        assertNull(rejected.prepare(config, info, true))
        assertTrue(responseEvents.contains("verify_request_started"))
        assertTrue(responseEvents.contains("verify_response_invalid"))
        assertTrue(responseEvents.none { it.contains("file-token") || it.contains("business-token") })
    }

    @Test fun diagnosticsIdentifyHttpBusinessAndFieldFailuresWithoutResponseContents() {
        val missingIcon = JsonParser.parseString(validResponse).asJsonObject.apply { getAsJsonObject("data").remove("app_icon") }.toString()
        val badGameIcon = JsonParser.parseString(validResponse).asJsonObject.apply { getAsJsonObject("data").addProperty("game_icon", "private-token") }.toString()
        for ((status, body, expected) in listOf(
            Triple(503, validResponse, "verify_http_failed:503"),
            Triple(200, """{"code":9,"msg":"private-token"}""", "response_business_rejected:9"),
            Triple(200, missingIcon, "response_invalid_field:app_icon"),
            Triple(200, badGameIcon, "response_invalid_field:game_icon")
        )) {
            val stages = mutableListOf<String>()
            val service = GameboxLoginService(ApiClient(HttpTransport { ApiResponse(status, body) }), GameboxTokenSource { "file-token" }, stages::add)
            assertNull(service.prepare(config, info, true))
            assertTrue("应能区分回退原因：$expected，实际：$stages", stages.contains(expected))
            assertTrue(stages.none { it.contains("file-token") || it.contains("business-token") || it.contains("private-token") })
        }
    }

    companion object {
        val validResponse = """{"code":0,"msg":"success","data":{"width":"40%","height":"75%","app_icon":"https://example.com/box.png","game_icon":"https://example.com/game.png","app_name":"骑士盟游戏盒","username":"ceshi0203","mobile":"180****2115","cancelLoginText":"其它方式登录","confirmLoginText":"授权登录","token":"business-token"}}"""
    }
}
