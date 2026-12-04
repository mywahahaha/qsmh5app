package com.qishimeng.game

import android.Manifest
import android.content.pm.PackageManager
import android.os.Looper
import android.os.Environment
import android.widget.FrameLayout
import com.qishimeng.game.auth.*
import com.qishimeng.game.config.InitConfigParser
import com.qishimeng.game.config.ParseResult
import com.qishimeng.game.network.*
import com.qishimeng.game.privacy.*
import com.qishimeng.game.web.WebContainer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MainActivityGameboxLoginTest {
    @Test fun successfulLocalLoginSkipsGameboxPermissionsAndOnekey() {
        val events = mutableListOf<String>()
        val activity = fixture("saved", """{"code":0,"data":{"token":"refreshed"}}""", events)
        try {
            invoke(activity, "beginLoginFlow")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("local-token"), events)
            assertNull(field(activity, "gameboxSession"))
            assertNull(shadowOf(activity).lastRequestedPermission)
            assertTrue((field(activity, "webContainer") as WebContainer).hasWindow("web_game"))
        } finally { cleanup(activity) }
    }

    @Test fun rejectedLocalTokenTriesGameboxAndFallsBackWithoutRequestingPermission() {
        val events = mutableListOf<String>()
        val activity = fixture("expired", """{"code":9}""", events)
        try {
            invoke(activity, "beginLoginFlow")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("local-token", "onekey"), events)
            assertNull("未授权时也不能弹系统授权框", shadowOf(activity).lastRequestedPermission)
            assertNull(field(activity, "gameboxSession"))
            assertTrue((field(activity, "webContainer") as WebContainer).hasWindow("web_login"))
            assertNull((field(activity, "tokenStore") as AccountTokenStore).token)
        } finally { cleanup(activity) }
    }

    @Test fun missingLocalTokenAndMissingPublicFileContinueToOnekeyThenH5() {
        val events = mutableListOf<String>()
        val activity = fixture(null, "", events)
        try {
            invoke(activity, "beginLoginFlow")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("onekey"), events)
            assertNull(shadowOf(activity).lastRequestedPermission)
            assertTrue((field(activity, "webContainer") as WebContainer).hasWindow("web_login"))
        } finally { cleanup(activity) }
    }

    @Test fun directlyTriesPublicFileAndShowsAuthorizationWithoutRequestingPermission() {
        val events = mutableListOf<String>()
        val productionResponse = GameboxLoginServiceTest.validResponse.replace("180****2115", "")
        val activity = fixture(null, "", events, productionResponse)
        // Robolectric 的公共目录和存储根目录使用不同的独立临时映射。
        val tokenFile = File(Environment.getExternalStorageDirectory(), "${Environment.DIRECTORY_ALARMS}/qsm/nonexistent-gamebox-fixture.mp3")
        check(!tokenFile.exists())
        tokenFile.parentFile!!.mkdirs()
        tokenFile.writeText("\uFEFF file-token\r\n")
        try {
            invoke(activity, "beginLoginFlow")
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("gamebox-post"), events)
            assertEquals(PackageManager.PERMISSION_DENIED, activity.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE))
            assertNull("应直接尝试读取，不能申请系统权限", shadowOf(activity).lastRequestedPermission)
            val dialog = field(activity, "gameboxDialog") as GameboxAuthDialog
            assertTrue(dialog.isShowing)
            assertNull((field(activity, "tokenStore") as AccountTokenStore).token)
            assertFalse((field(activity, "webContainer") as WebContainer).hasWindow("web_game"))
        } finally { tokenFile.delete(); cleanup(activity) }
    }

    @Test fun repeatedLoginEntriesCannotReverifyAndDismissSuccessfulAuthorization() {
        val events = mutableListOf<String>()
        var validations = 0
        val activity = fixture(null, "", events, nextGameboxResponse = {
            if (validations++ == 0) GameboxLoginServiceTest.validResponse else """{"code":9,"msg":"rejected"}"""
        })
        val tokenFile = createPublicTokenFile()
        try {
            invoke(activity, "beginLoginFlow")
            shadowOf(Looper.getMainLooper()).idle()
            repeat(2) {
                invoke(activity, "beginLoginFlow")
                invoke(activity, "beginGameboxOrOnekeyLogin")
            }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("同一会话只能验证一次", listOf("gamebox-post"), events)
            assertNull(shadowOf(activity).lastRequestedPermission)
            assertTrue((field(activity, "gameboxDialog") as GameboxAuthDialog).isShowing)
            assertTrue((field(activity, "gameboxSession") as GameboxLoginSession).isActive)
        } finally { tokenFile.delete(); cleanup(activity) }
    }

    @Test fun freshActivitiesTryReadingWithOrWithoutExistingPermissionAndNeverRequestIt() {
        val tokenFile = createPublicTokenFile()
        try {
            repeat(20) { run ->
                val events = mutableListOf<String>()
                val activity = fixture(null, "", events, GameboxLoginServiceTest.validResponse)
                if (run % 2 == 0) shadowOf(activity.application).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
                try {
                    invoke(activity, "beginLoginFlow")
                    shadowOf(Looper.getMainLooper()).idle()
                    assertEquals("启动轮次 $run", listOf("gamebox-post"), events)
                    assertTrue("启动轮次 $run", (field(activity, "gameboxDialog") as GameboxAuthDialog).isShowing)
                    assertNull(shadowOf(activity).lastRequestedPermission)
                    assertNull((field(activity, "tokenStore") as AccountTokenStore).token)
                } finally { cleanup(activity) }
            }
        } finally { tokenFile.delete() }
    }

    @Test fun cancellingAuthorizationAllowsNextFreshActivityToOfferAgain() {
        val tokenFile = createPublicTokenFile()
        try {
            repeat(2) {
                val events = mutableListOf<String>()
                val activity = fixture(null, "", events, GameboxLoginServiceTest.validResponse)
                try {
                    invoke(activity, "beginLoginFlow")
                    shadowOf(Looper.getMainLooper()).idle()
                    val dialog = field(activity, "gameboxDialog") as GameboxAuthDialog
                    assertTrue(dialog.isShowing)
                    dialog.cancel()
                    shadowOf(Looper.getMainLooper()).idle()
                    assertEquals(listOf("gamebox-post", "onekey"), events)
                    assertNull((field(activity, "tokenStore") as AccountTokenStore).token)
                } finally { cleanup(activity) }
            }
        } finally { tokenFile.delete() }
    }

    private fun createPublicTokenFile(): File = File(
        Environment.getExternalStorageDirectory(), "${Environment.DIRECTORY_ALARMS}/qsm/nonexistent-gamebox-fixture.mp3"
    ).apply { check(!exists()); parentFile!!.mkdirs(); writeText("file-token") }

    private fun fixture(
        token: String?, response: String, events: MutableList<String>, gameboxResponse: String? = null,
        nextGameboxResponse: (() -> String)? = null
    ): MainActivity {
        val activity = Robolectric.buildActivity(MainActivity::class.java).get()
        shadowOf(activity.application).denyPermissions(Manifest.permission.READ_EXTERNAL_STORAGE)
        val config = (InitConfigParser.parse("""{"code":0,"data":{
            "gamebox":{"api":"https://example.com/verify","width":80,"height":60,"android":{"open":1,"app":["nonexistent-gamebox-fixture"]}},
            "aliyunOnekeyConfig":{"open":1,"config":{"scheme_secret":"secret","exchange_url":"https://example.com/onekey"}},
            "h5Pages":{
                "login":{"instance":"web_login","url":"https://example.com/login","width":"100%","height":"100%","left":0,"top":0},
                "game":{"instance":"web_game","url":"https://example.com/game","width":"100%","height":"100%","left":0,"top":0}
            }}}""") as ParseResult.Success).value
        val host = FrameLayout(activity)
        set(activity, "host", host)
        set(activity, "initConfig", config)
        set(activity, "tokenStore", InMemoryAccountTokenStore(token))
        set(activity, "privacyStore", PrivacyConsentStore(InMemoryPrivacyPreferences().apply { agreed = true }))
        set(activity, "deviceCodeProvider", DeviceCodeProvider(object : DeviceIdentifiers {
            override fun oaid(): String? = null
            override fun androidId(): String = "fixture"
        }, InMemoryDeviceCodePersistence()))
        set(activity, "webContainer", WebContainer(activity, host, config.pages, emptySet()))
        set(activity, "apiClient", ApiClient(HttpTransport { request ->
            if (request.url == "https://example.com/verify") {
                assertEquals("POST", request.method)
                assertEquals("file-token", com.google.gson.JsonParser.parseString(request.body).asJsonObject["token"].asString)
                events += "gamebox-post"
                ApiResponse(200, nextGameboxResponse?.invoke() ?: checkNotNull(gameboxResponse))
            } else {
                assertEquals(TokenLoginService.LOGIN_BY_TOKEN_URL, request.url)
                events += "local-token"
                ApiResponse(200, response)
            }
        }))
        set(activity, "onekeyAuthGateway", OnekeyAuthGateway { _, completion ->
            events += "onekey"
            completion(OnekeyAuthResult.Cancelled)
        })
        (field(activity, "background") as java.util.concurrent.ExecutorService).shutdownNow()
        set(activity, "background", object : AbstractExecutorService() {
            override fun execute(command: Runnable) = command.run()
            override fun shutdown() = Unit
            override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
            override fun isShutdown() = false
            override fun isTerminated() = false
            override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
        })
        return activity
    }

    private fun cleanup(activity: MainActivity) {
        invoke(activity, "clearGameboxLogin")
        (field(activity, "webContainer") as WebContainer).instances().forEach { it.webView.destroy() }
        activity.finish()
    }
    private fun field(activity: MainActivity, name: String): Any? = MainActivity::class.java.getDeclaredField(name).apply { isAccessible = true }.get(activity)
    private fun set(activity: MainActivity, name: String, value: Any) = MainActivity::class.java.getDeclaredField(name).apply { isAccessible = true }.set(activity, value)
    private fun invoke(activity: MainActivity, name: String) = MainActivity::class.java.getDeclaredMethod(name).apply { isAccessible = true }.invoke(activity)
}
