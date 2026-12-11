package com.qishimeng.game.auth

import android.app.Activity
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.ImageView
import android.view.ViewGroup
import com.google.gson.JsonParser
import com.qishimeng.game.config.GameboxConfig
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class GameboxAuthDialogTest {
    private val config = GameboxConfig("https://example.com/verify", listOf("first"), 40, 75)
    @Test fun showsPhoneParenthesesOnlyForNonBlankOptionalMobile() {
        for ((value, expected) in listOf(
            null to "账号：ceshi0203",
            "null" to "账号：ceshi0203",
            "\"\"" to "账号：ceshi0203",
            "\"   \"" to "账号：ceshi0203",
            "\" 180****2115 \"" to "账号：ceshi0203 (180****2115)"
        )) {
            val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
            val body = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
            if (value == null) body.getAsJsonObject("data").remove("mobile")
            else body.getAsJsonObject("data").add("mobile", JsonParser.parseString(value))
            val authorization = GameboxAuthorization.parse(body)
            assertNotNull("mobile=$value", authorization)
            val dialog = GameboxAuthDialog(activity, config, authorization!!, {}, {})
            try {
                dialog.show()
                assertEquals(expected, dialog.window!!.decorView.findViewWithTag<TextView>("gamebox_account").text.toString())
            } finally { dialog.dismiss(); activity.finish() }
        }
    }

    @Test fun serverTextAndAccountAppearAndOnlyConfirmGrantsConsent() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val auth = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
        var confirms = 0
        var cancels = 0
        val dialog = GameboxAuthDialog(activity, config, auth, { confirms++ }, { cancels++ })
        try {
            dialog.show()
            val decor = dialog.window!!.decorView
            val description = decor.findViewWithTag<TextView>("gamebox_description")
            assertEquals("检测到您已在“${auth.appName}”登录，是否以此账户登录游戏？", description.text.toString())
            assertNull("提示应合并展示，不再保留独立问句控件", decor.findViewWithTag<View>("gamebox_question"))
            assertTrue("合并说明应固定在图标区域之外", description.parent === decor.findViewWithTag<ViewGroup>("gamebox_panel"))
            assertEquals("账号：ceshi0203 (180****2115)", decor.findViewWithTag<TextView>("gamebox_account").text.toString())
            assertEquals("其它方式登录", decor.findViewWithTag<TextView>("gamebox_cancel").text.toString())
            decor.findViewWithTag<View>("gamebox_confirm").performClick()
            decor.findViewWithTag<View>("gamebox_confirm").performClick()
            assertEquals(1, confirms)
            assertEquals(0, cancels)
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun descriptionStartsEightDpBelowHeaderIncludingInnerPadding() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val authorization = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
        val dialog = GameboxAuthDialog(activity, config, authorization, {}, {})
        try {
            dialog.show()
            val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
            layout(panel.parent as View, panel, 1000, 600)
            val header = panel.getChildAt(0)
            val description = panel.findViewWithTag<TextView>("gamebox_description")
            val density = activity.resources.displayMetrics.density
            val dp5 = (5 * density).toInt()
            val dp3 = (3 * density).toInt()
            assertEquals(dp5, description.top - header.bottom)
            assertEquals(dp3, description.paddingTop)
            assertEquals(dp5 + dp3, description.top + description.paddingTop - header.bottom)
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun cancelCloseAndSystemCancellationEachChooseFallbackOnce() {
        for (action in listOf("gamebox_cancel", "gamebox_close", "system")) {
            val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
            val auth = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
            var cancels = 0
            val dialog = GameboxAuthDialog(activity, config, auth, { error("不能同意") }, { cancels++ })
            try {
                dialog.show()
                if (action == "system") dialog.cancel() else dialog.window!!.decorView.findViewWithTag<View>(action).performClick()
                dialog.cancel()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(action, 1, cancels)
            } finally { dialog.dismiss(); activity.finish() }
        }
    }

    @Test fun initializationDimensionsResizePanelRegardlessOfVerificationResponse() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        try {
            for ((heightPercent, expectedHeight) in listOf(80 to 480, 60 to 360)) {
                val json = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
                json.getAsJsonObject("data").addProperty("width", 50)
                json.getAsJsonObject("data").addProperty("height", 50)
                val authorization = GameboxAuthorization.parse(json)!!
                val dialog = GameboxAuthDialog(activity, config.copy(widthPercent = 80, heightPercent = heightPercent), authorization, {}, {})
                try {
                    dialog.show()
                    val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
                    layout(panel.parent as View, panel, 1000, 600)
                    assertTrue("初始化百分比应能正常显示授权弹窗", dialog.isShowing)
                    assertEquals(800, panel.width)
                    assertEquals(expectedHeight, panel.height)
                } finally { dialog.dismiss() }
            }
        } finally { activity.finish() }
    }

    @Suppress("DEPRECATION")
    @Test fun highDensityLandscapeRequiresEnoughHeightForFortyDpButtons() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val metrics = activity.resources.displayMetrics
        val oldDensity = metrics.density
        val oldScaledDensity = metrics.scaledDensity
        val oldDensityDpi = metrics.densityDpi
        metrics.density = 3f
        metrics.scaledDensity = 3f
        metrics.densityDpi = 480
        val authorization = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
        try {
            for (heightPercent in listOf(60, 80)) {
                var fallbacks = 0
                val dialog = GameboxAuthDialog(activity, config.copy(widthPercent = 80, heightPercent = heightPercent),
                    authorization, {}, { fallbacks++ })
                try {
                    dialog.show()
                    val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
                    layout(panel.parent as View, panel, 1280, 720)
                    if (heightPercent == 60) {
                        assertFalse("高密度横屏高度不足以容纳 40dp 按钮时应回退", dialog.isShowing)
                        assertEquals(1, fallbacks)
                    } else {
                        assertTrue("空间足够时应完整显示 40dp 按钮", dialog.isShowing)
                        assertEquals(0, fallbacks)
                        assertEquals(1024, panel.width)
                        assertEquals(576, panel.height)
                        val confirm = panel.findViewWithTag<View>("gamebox_confirm")
                        assertEquals(120, confirm.height)
                        assertTrue(bounds(panel, confirm).bottom <= panel.height)
                    }
                } finally { dialog.dismiss() }
            }
        } finally {
            activity.finish()
            metrics.density = oldDensity
            metrics.scaledDensity = oldScaledDensity
            metrics.densityDpi = oldDensityDpi
        }
    }

    @Test fun remainingHeightCentersAccountAndKeepsButtonsAtBottomAcrossWindowSizes() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val auth = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
        val dialog = GameboxAuthDialog(activity, config, auth, {}, {})
        try {
            dialog.show()
            val decor = dialog.window!!.decorView
            val panel = decor.findViewWithTag<ViewGroup>("gamebox_panel")
            val root = panel.parent as View
            var previousCardHeight = 0
            var fullIconSize = 0
            for ((width, height) in listOf(1000 to 600, 1000 to 1000, 1000 to 400, 600 to 1000, 1000 to 600)) {
                layout(root, panel, width, height)
                val confirm = decor.findViewWithTag<View>("gamebox_confirm")
                val account = decor.findViewWithTag<View>("gamebox_account")
                val card = account.parent as ViewGroup
                val icons = card.getChildAt(0) as ViewGroup
                val box = icons.getChildAt(0) as ImageView
                val game = icons.getChildAt(2) as ImageView
                if (width == 1000 && height == 600) {
                    if (fullIconSize > 0) assertEquals("窗口恢复后图标应恢复正常尺寸", fullIconSize, box.height)
                    previousCardHeight = card.height
                    fullIconSize = box.height
                }
                if (width == 1000 && height == 1000)
                    assertEquals("新增窗口高度应全部分配到中间区域", 300, card.height - previousCardHeight)
                if (height == 400) {
                    assertEquals("图标尺寸保持固定，溢出由中间区域裁切", fullIconSize, box.height)
                    assertTrue(card.clipChildren)
                }
                assertEquals(box.width, box.height)
                assertEquals(box.height, game.height)
                assertEquals(game.width, game.height)
                if (height >= 600) assertTrue("空间充足时图标和账号整体居中", kotlin.math.abs(icons.top + account.bottom - card.height) <= 2)
                assertEquals(width * 40 / 100, panel.width)
                assertEquals(height * 75 / 100, panel.height)
                assertEquals("按钮固定高度不能被文字或窗口尺寸撑高", (40 * activity.resources.displayMetrics.density).toInt(), confirm.height)
                assertEquals(confirm.height, decor.findViewWithTag<View>("gamebox_cancel").height)
                val buttonBounds = bounds(panel, confirm)
                val expectedSpacing = (12 * activity.resources.displayMetrics.density).toInt()
                assertEquals("按钮到底边固定12dp", expectedSpacing, panel.height - buttonBounds.bottom)
                assertEquals("中间区域到按钮固定22dp", (22 * activity.resources.displayMetrics.density).toInt(), buttonBounds.top - bounds(panel, card).bottom)
                val description = decor.findViewWithTag<View>("gamebox_description")
                assertEquals("说明控件到中间区域固定12dp", (12 * activity.resources.displayMetrics.density).toInt(),
                    bounds(panel, card).top - description.bottom)
            }
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun overflowingAccountClipsWhileDescriptionAndButtonsStayFixed() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val json = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
        json.getAsJsonObject("data").addProperty("username", "很长的测试账号".repeat(30))
        val auth = GameboxAuthorization.parse(json)!!
        val dialog = GameboxAuthDialog(activity, config, auth, {}, {})
        try {
            dialog.show()
            val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
            layout(panel.parent as View, panel, 1000, 400)
            val button = panel.findViewWithTag<View>("gamebox_confirm")
            val before = bounds(panel, button)
            val description = panel.findViewWithTag<View>("gamebox_description")
            val card = panel.findViewWithTag<View>("gamebox_account").parent as ViewGroup
            val expectedSpacing = (12 * activity.resources.displayMetrics.density).toInt()
            assertTrue("合并说明应固定在面板中", description.parent === panel)
            assertTrue("图标账号区域应裁切溢出的内容", card.clipChildren)
            assertEquals("中间区域到按钮固定22dp", (22 * activity.resources.displayMetrics.density).toInt(), before.top - bounds(panel, card).bottom)
            assertEquals("长账号不改变按钮底部留白", expectedSpacing, panel.height - before.bottom)
            assertTrue(before.top >= 0 && before.bottom <= panel.height)
            assertEquals((40 * activity.resources.displayMetrics.density).toInt(), button.height)
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun unusableInitializationDimensionsFallbackInsteadOfClippingFixedActions() {
        for ((widthPercent, heightPercent) in listOf(40 to 10, 2 to 75)) {
            val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
            val json = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
            var fallback = 0
            val dialog = GameboxAuthDialog(activity, config.copy(widthPercent = widthPercent, heightPercent = heightPercent), GameboxAuthorization.parse(json)!!, { error("不能自动同意") }, { fallback++ })
            try {
                dialog.show()
                val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
                layout(panel.parent as View, panel, 1000, 600)
                assertEquals("无法容纳按钮时只回退一次", 1, fallback)
                assertFalse("不能显示按钮被裁切的弹窗", dialog.isShowing)
            } finally { dialog.dismiss(); activity.finish() }
        }
    }

    private fun layout(root: View, panel: View, width: Int, height: Int) {
        repeat(3) {
            root.forceLayout(); panel.forceLayout()
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            root.layout(0, 0, width, height)
        }
    }

    private fun bounds(parent: ViewGroup, child: View): Rect = Rect(0, 0, child.width, child.height).also {
        parent.offsetDescendantRectToMyCoords(child, it)
    }

}
