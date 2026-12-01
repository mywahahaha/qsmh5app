package com.qishimeng.game.auth

import android.app.Activity
import android.graphics.Rect
import android.os.Looper
import android.view.View
import android.widget.TextView
import android.widget.ScrollView
import android.widget.ImageView
import android.view.ViewGroup
import com.google.gson.JsonParser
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
            val dialog = GameboxAuthDialog(activity, authorization!!, {}, {})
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
        val dialog = GameboxAuthDialog(activity, auth, { confirms++ }, { cancels++ })
        try {
            dialog.show()
            val decor = dialog.window!!.decorView
            assertTrue(decor.findViewWithTag<TextView>("gamebox_description").text.contains("骑士盟游戏盒"))
            val question = decor.findViewWithTag<TextView>("gamebox_question")
            assertNotNull("确认问句应独立展示", question)
            assertEquals("是否以此账户登录游戏？", question.text.toString())
            assertFalse(decor.findViewWithTag<TextView>("gamebox_description").text.contains("是否以此"))
            assertEquals("账号：ceshi0203 (180****2115)", decor.findViewWithTag<TextView>("gamebox_account").text.toString())
            assertEquals("其它方式登录", decor.findViewWithTag<TextView>("gamebox_cancel").text.toString())
            decor.findViewWithTag<View>("gamebox_confirm").performClick()
            decor.findViewWithTag<View>("gamebox_confirm").performClick()
            assertEquals(1, confirms)
            assertEquals(0, cancels)
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun cancelCloseAndSystemCancellationEachChooseFallbackOnce() {
        for (action in listOf("gamebox_cancel", "gamebox_close", "system")) {
            val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
            val auth = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
            var cancels = 0
            val dialog = GameboxAuthDialog(activity, auth, { error("不能同意") }, { cancels++ })
            try {
                dialog.show()
                if (action == "system") dialog.cancel() else dialog.window!!.decorView.findViewWithTag<View>(action).performClick()
                dialog.cancel()
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(action, 1, cancels)
            } finally { dialog.dismiss(); activity.finish() }
        }
    }

    @Test fun dimensionsFollowServerPercentAndRemainInsideWindow() {
        assertEquals(400, GameboxDimension(40f, true).pixels(1000, 2f))
        assertEquals(450, GameboxDimension(75f, true).pixels(600, 2f))
        assertEquals(600, GameboxDimension(1000f, false).pixels(600, 2f))
    }

    @Test fun remainingHeightCentersAccountAndKeepsButtonsAtBottomAcrossWindowSizes() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val auth = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!
        val dialog = GameboxAuthDialog(activity, auth, {}, {})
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
                if (height == 400) assertTrue("高度不足时必须缩小应用图标", box.height in 1 until fullIconSize)
                assertEquals(box.width, box.height)
                assertEquals(box.height, game.height)
                assertEquals(game.width, game.height)
                assertTrue("图标和账号作为整体在剩余区域垂直居中", kotlin.math.abs(icons.top + account.bottom - card.height) <= 2)
                assertTrue("账号不能被中间区域底部裁切", account.bottom <= card.height - card.paddingBottom)
                assertEquals(width * 40 / 100, panel.width)
                assertEquals(height * 75 / 100, panel.height)
                assertEquals("按钮固定高度不能被文字或窗口尺寸撑高", (30 * activity.resources.displayMetrics.density).toInt(), confirm.height)
                assertEquals(confirm.height, decor.findViewWithTag<View>("gamebox_cancel").height)
                val buttonBounds = bounds(panel, confirm)
                val expectedBottomPadding = (minOf(18 * activity.resources.displayMetrics.density, panel.width / 18f) * 0.5f).toInt()
                assertTrue("按钮应贴底并保留原内间距", kotlin.math.abs(panel.height - buttonBounds.bottom - expectedBottomPadding) <= 1)
                assertEquals("中间区域应延伸至按钮上方并保留10dp间距", (10 * activity.resources.displayMetrics.density).toInt(), buttonBounds.top - bounds(panel, card).bottom)
            }
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun overflowingTextScrollsAboveFixedButtonsInsteadOfMovingThemOffscreen() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val json = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
        json.getAsJsonObject("data").addProperty("username", "很长的测试账号".repeat(30))
        val auth = GameboxAuthorization.parse(json)!!
        val dialog = GameboxAuthDialog(activity, auth, {}, {})
        try {
            dialog.show()
            val panel = dialog.window!!.decorView.findViewWithTag<ViewGroup>("gamebox_panel")
            layout(panel.parent as View, panel, 600, 320)
            val button = panel.findViewWithTag<View>("gamebox_confirm")
            val before = bounds(panel, button)
            val scroll = (listOf(panel) + descendants(panel)).filterIsInstance<ScrollView>().first()
            scroll.scrollTo(0, 10000)
            assertTrue("长账号应能在正文区域滚动查看", scroll.scrollY > 0)
            assertEquals("正文滚动不能移动底部按钮", before, bounds(panel, button))
            assertTrue(before.top >= 0 && before.bottom <= panel.height)
            assertEquals((30 * activity.resources.displayMetrics.density).toInt(), button.height)
        } finally { dialog.dismiss(); activity.finish() }
    }

    @Test fun unusableServerDimensionsFallbackInsteadOfClippingFixedActions() {
        for ((width, height) in listOf(400 to 60, 20 to 450)) {
            val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
            val json = JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject
            json.getAsJsonObject("data").addProperty("width", width)
            json.getAsJsonObject("data").addProperty("height", height)
            var fallback = 0
            val dialog = GameboxAuthDialog(activity, GameboxAuthorization.parse(json)!!, { error("不能自动同意") }, { fallback++ })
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

    private fun descendants(group: ViewGroup): List<View> = (0 until group.childCount).flatMap {
        val child = group.getChildAt(it)
        listOf(child) + if (child is ViewGroup) descendants(child) else emptyList()
    }
}
