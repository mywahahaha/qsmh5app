package com.qishimeng.game

import android.os.Looper
import android.widget.FrameLayout
import android.widget.ImageView
import com.qishimeng.game.auth.InMemoryAccountTokenStore
import com.qishimeng.game.bridge.BridgeActions
import com.qishimeng.game.bridge.BridgeJavascriptInterface
import com.qishimeng.game.config.InitConfig
import com.qishimeng.game.config.InitConfigParser
import com.qishimeng.game.config.ParseResult
import com.qishimeng.game.network.*
import com.qishimeng.game.privacy.*
import com.qishimeng.game.role.GameRoleStore
import com.qishimeng.game.role.SharedPreferencesRoleStorage
import com.qishimeng.game.splash.StartupSplashView
import com.qishimeng.game.web.WebContainer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MainActivityActivationTest {
    @Test fun explicitConsentReportsOnlyAfterAgreementAndPreparesDeviceHeader() {
        Fixture().use { fixture ->
            fixture.initialize(privacyAuto = true)
            assertTrue(fixture.web.hasWindow("web_agreement"))
            assertTrue(fixture.requests.isEmpty())
            assertNull(fixture.deviceCodes.deviceCode)

            val actions = fixture.agreementActions()
            assertEquals(0, actions.dispatchSync("agreePrivacyPolicy", emptyMap<String, Any>()).code)
            fixture.idle()

            fixture.assertReported()
            val request = fixture.requests.single()
            assertEquals("GET", request.method)
            assertEquals("", request.body)
            assertEquals("https://box.74meng.com/h5_app/activate", request.url)
            assertFalse(request.headers.getValue("Devicecode").isBlank())
            assertEquals(fixture.deviceCodes.deviceCode, request.headers["Devicecode"])
            assertTrue(fixture.web.hasWindow("web_login"))
        }
    }

    @Test fun disabledAgreementAutomaticallyConsentsAndReports() {
        Fixture().use { fixture ->
            fixture.initialize(privacyAuto = false)
            fixture.assertReported()
            assertTrue(fixture.privacy.isAgreed())
            assertFalse(fixture.web.hasWindow("web_agreement"))
            assertTrue(fixture.web.hasWindow("web_login"))
        }
    }

    @Test fun existingConsentReportsOnEveryFreshLaunchIncludingPreviousAutomaticConsent() {
        val preferences = InMemoryPrivacyPreferences()
        repeat(3) { launch ->
            Fixture(preferences).use { fixture ->
                fixture.initialize(privacyAuto = launch != 0)
                fixture.assertReported()
                assertFalse(fixture.web.hasWindow("web_agreement"))
                assertTrue(fixture.web.hasWindow("web_login"))
            }
        }
    }

    @Test fun duplicateConsentCallbacksDoNotReportAgainDuringSameLaunch() {
        Fixture().use { fixture ->
            fixture.initialize(privacyAuto = true)
            val actions = fixture.agreementActions()
            repeat(3) { actions.dispatchSync("agreePrivacyPolicy", emptyMap<String, Any>()) }
            fixture.idle()
            fixture.assertReported()
            fixture.invoke("beginUpdateFlow")
            fixture.idle()
            fixture.drainActivation()
            assertEquals(1, fixture.requests.size)
        }
    }

    @Test fun unacceptedPrivacyCannotStartActivationOrLoginEvenThroughSharedEntry() {
        Fixture().use { fixture ->
            fixture.initialize(privacyAuto = true)
            fixture.invoke("beginUpdateFlow")
            fixture.idle()
            fixture.drainActivation()
            assertTrue(fixture.requests.isEmpty())
            assertNull(fixture.deviceCodes.deviceCode)
            assertFalse(fixture.web.hasWindow("web_login"))
        }
    }

    @Test fun activationFailureDoesNotBlockLoginOrRetryWithinSameLaunch() {
        for (response in listOf<() -> ApiResponse>(
            { throw IOException("fixture network failure") },
            { ApiResponse(503, "unavailable") },
            { ApiResponse(200, "not json") }
        )) {
            Fixture(activationResponse = response).use { fixture ->
                fixture.initialize(privacyAuto = false)
                fixture.assertReported()
                fixture.invoke("beginUpdateFlow")
                fixture.idle()
                fixture.drainActivation()
                assertEquals(1, fixture.requests.size)
                assertTrue(fixture.web.hasWindow("web_login"))
            }
        }
    }

    @Test fun slowActivationDoesNotHoldStartupWorkerOrLogin() {
        val release = CountDownLatch(1)
        val completed = CountDownLatch(1)
        Fixture(activationResponse = {
            try {
                check(release.await(5, TimeUnit.SECONDS))
                ApiResponse(204, "")
            } finally { completed.countDown() }
        }).use { fixture ->
            try {
                fixture.initialize(privacyAuto = false)
                fixture.assertReported()
                assertEquals("登录不能等待激活请求结束", 1L, completed.count)
                assertTrue("上报尚未返回时应继续登录", fixture.web.hasWindow("web_login"))
            } finally { release.countDown() }
        }
    }

    @Test fun privacyRevokedWhilePreparingHeadersPreventsSendingActivation() {
        val preferences = InMemoryPrivacyPreferences()
        Fixture(preferences, onDeviceRead = { preferences.agreed = false }).use { fixture ->
            fixture.initialize(privacyAuto = true)
            fixture.privacy.agree()
            fixture.invoke("reportActivation")
            fixture.drainActivation()
            assertFalse(fixture.privacy.isAgreed())
            assertTrue("请求数据准备期间撤回同意后不得发送", fixture.requests.isEmpty())
        }
    }

    private class Fixture(
        preferences: InMemoryPrivacyPreferences = InMemoryPrivacyPreferences(),
        onDeviceRead: () -> Unit = {},
        activationResponse: () -> ApiResponse = { ApiResponse(204, "") }
    ) : AutoCloseable {
        val activity = Robolectric.buildActivity(MainActivity::class.java).get()
        val privacy = PrivacyConsentStore(preferences)
        val deviceCodes = InMemoryDeviceCodePersistence()
        val requests = CopyOnWriteArrayList<ApiRequest>()
        private val reported = CountDownLatch(1)
        val web: WebContainer get() = field("webContainer") as WebContainer

        init {
            val host = FrameLayout(activity)
            activity.setContentView(host)
            set("host", host)
            set("floatingBallLayer", FrameLayout(activity))
            set("startupBackground", ImageView(activity))
            set("startupSplash", StartupSplashView(activity))
            set("tokenStore", InMemoryAccountTokenStore(null))
            set("roleStore", GameRoleStore(SharedPreferencesRoleStorage(activity)))
            set("privacyStore", privacy)
            set("deviceCodeProvider", DeviceCodeProvider(object : DeviceIdentifiers {
                override fun oaid(): String? = null
                override fun androidId(): String {
                    onDeviceRead()
                    return "activation-fixture"
                }
            }, deviceCodes))
            set("apiClient", ApiClient(HttpTransport { request ->
                requests += request
                reported.countDown()
                activationResponse()
            }))
            (field("background") as ExecutorService).shutdownNow()
            set("background", object : AbstractExecutorService() {
                override fun execute(command: Runnable) = command.run()
                override fun shutdown() = Unit
                override fun shutdownNow(): MutableList<Runnable> = mutableListOf()
                override fun isShutdown() = false
                override fun isTerminated() = false
                override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
            })
        }

        fun initialize(privacyAuto: Boolean) {
            val config = (InitConfigParser.parse("""{"code":0,"data":{
                "privacyAuto":$privacyAuto,
                "h5Pages":{
                    "agreement":{"instance":"web_agreement","url":"https://example.com/agreement","width":"100%","height":"100%","left":0,"top":0},
                    "login":{"instance":"web_login","url":"https://example.com/login","width":"100%","height":"100%","left":0,"top":0}
                }}}""") as ParseResult.Success).value
            MainActivity::class.java.getDeclaredMethod("onInitialized", InitConfig::class.java)
                .apply { isAccessible = true }.invoke(activity, config)
            idle()
        }

        fun agreementActions(): BridgeActions {
            val bridge = shadowOf(web.get("web_agreement")!!.webView)
                .getJavascriptInterface(BridgeJavascriptInterface.INTERFACE_NAME)
            return BridgeJavascriptInterface::class.java.getDeclaredField("actions")
                .apply { isAccessible = true }.get(bridge) as BridgeActions
        }

        fun assertReported() {
            assertTrue("隐私完成后应上报激活", reported.await(2, TimeUnit.SECONDS))
            assertEquals(1, requests.size)
        }

        fun idle() = shadowOf(Looper.getMainLooper()).idle()
        fun drainActivation() = (field("activationExecutor") as ExecutorService)
            .submit {}.get(2, TimeUnit.SECONDS)
        fun invoke(name: String) = MainActivity::class.java.getDeclaredMethod(name)
            .apply { isAccessible = true }.invoke(activity)
        private fun field(name: String): Any? = MainActivity::class.java.getDeclaredField(name)
            .apply { isAccessible = true }.get(activity)
        private fun set(name: String, value: Any) = MainActivity::class.java.getDeclaredField(name)
            .apply { isAccessible = true }.set(activity, value)

        override fun close() {
            // 夹具只创建 Activity 对象、未运行 onCreate，不能调用 FragmentActivity.onDestroy。
            (field("heartbeatSession") as? PopupHeartbeatSession)?.close()
            web.instances().forEach { it.webView.destroy() }
            for (name in listOf("background", "imageLoader", "activationExecutor")) {
                (field(name) as ExecutorService).apply {
                    shutdownNow()
                    awaitTermination(2, TimeUnit.SECONDS)
                }
            }
            activity.finish()
        }
    }
}
