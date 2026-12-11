package com.qishimeng.game.auth

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.RelativeLayout
import android.widget.TextView
import com.qishimeng.game.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class OnekeyAuthLayoutTest {
    private val activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }
    private val density get() = activity.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density + 0.5f).toInt()
    private fun sdkId(name: String) = activity.resources.getIdentifier(name, "id", activity.packageName)

    @Test fun brandImageFillsHeaderAtItsOriginalAspectRatio() {
        val resource = activity.resources.getIdentifier("onekey_brand_header", "drawable", activity.packageName)
        assertNotEquals("品牌图片必须作为本地资源打包", 0, resource)
        val bitmap = BitmapFactory.decodeResource(activity.resources, resource)
        assertEquals(650, bitmap.width)
        assertEquals(95, bitmap.height)
        bitmap.recycle()

        val root = LayoutInflater.from(activity).inflate(R.layout.onekey_auth_header, null) as FrameLayout
        val header = root.findViewById<ViewGroup>(R.id.onekey_header)
        val image = (0 until header.childCount).map(header::getChildAt)
            .filterIsInstance<ImageView>().single { it !is ImageButton }
        for (widthDp in listOf(320, 400)) {
            val width = dp(widthDp)
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dp(500), View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, width, dp(500))
            assertEquals(0, image.left)
            assertEquals(width, image.width)
            assertEquals(0, image.top)
            assertTrue(kotlin.math.abs((width * 95f / 650f + 0.5f).toInt() - image.height) <= 1)
            assertEquals(image.height, header.height)
        }
        assertEquals(Color.rgb(197, 45, 40), (header.background as GradientDrawable).color!!.defaultColor)
        val radius = 14 * density
        assertArrayEquals("头部背景仅保留两个上圆角，两个下角应为直角",
            floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f),
            (header.background as GradientDrawable).cornerRadii, 0.01f)
        assertTrue("头部图片应启用轮廓裁切以保留上圆角", header.clipToOutline)
    }

    @Test fun closeButtonHitAreaContainsOnlyIconAndItsPadding() {
        val root = LayoutInflater.from(activity).inflate(R.layout.onekey_auth_header, null)
        val close = root.findViewById<ImageButton>(R.id.onekey_close)
        assertEquals(dp(36), close.layoutParams.width)
        assertEquals(dp(36), close.layoutParams.height)
        assertEquals(dp(10), close.paddingLeft)
        assertEquals(dp(10), close.paddingTop)
        assertEquals(dp(10), close.paddingRight)
        assertEquals(dp(10), close.paddingBottom)
        assertEquals(dp(16), close.drawable.intrinsicWidth)
        assertEquals(dp(16), close.drawable.intrinsicHeight)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(dp(320), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(dp(500), View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, dp(320), dp(500))
        val header = root.findViewById<ViewGroup>(R.id.onekey_header)
        assertEquals(dp(2), header.right - close.right)
        assertEquals(dp(2), close.top - header.top)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun checkedAndUncheckedCheckboxesAreTwentyDpCircles() {
        for (resource in listOf(R.drawable.onekey_checkbox_checked, R.drawable.onekey_checkbox_unchecked)) {
            val drawable = activity.getDrawable(resource)!!
            assertEquals(dp(20), drawable.intrinsicWidth)
            assertEquals(dp(20), drawable.intrinsicHeight)
            val bitmap = Bitmap.createBitmap(dp(20), dp(20), Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, bitmap.width, bitmap.height)
            drawable.draw(Canvas(bitmap))
            assertEquals("圆形四角必须透明", 0, Color.alpha(bitmap.getPixel(0, 0)))
            assertTrue("圆形中心必须可见", Color.alpha(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)) > 0)
            bitmap.recycle()
        }
    }

    @Test fun protocolCheckboxCentersBesideTwoLinesAndTextStartsTwentyEightDpFromCheckbox() {
        val root = FrameLayout(activity)
        val switch = TextView(activity).apply { id = sdkId("authsdk_switch_view"); text = "使用其他方式登录" }
        root.addView(switch)
        val row = RelativeLayout(activity)
        root.addView(row)
        val checkbox = CheckBox(activity).apply { id = sdkId("pns_protocol_checkbox") }
        row.addView(checkbox, RelativeLayout.LayoutParams(dp(20), dp(20)))
        val protocol = TextView(activity).apply {
            id = sdkId("pns_protocol_textview")
            text = "我已阅读并同意用户注册协议与隐私政策"
        }
        row.addView(protocol, RelativeLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            addRule(RelativeLayout.RIGHT_OF, sdkId("pns_protocol_checkbox"))
            addRule(RelativeLayout.CENTER_VERTICAL)
        })

        OnekeyAuthUi::class.java.getDeclaredMethod("styleSdkControls", View::class.java)
            .apply { isAccessible = true }.invoke(OnekeyAuthUi, root)
        row.measure(
            View.MeasureSpec.makeMeasureSpec(dp(200), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        row.layout(0, 0, dp(200), row.measuredHeight)

        assertEquals(dp(5), switch.paddingTop)
        assertEquals(dp(5), switch.paddingBottom)
        assertEquals(dp(28), protocol.left + protocol.paddingLeft - checkbox.left)
        assertTrue(kotlin.math.abs((protocol.top + protocol.height / 2f) -
            (checkbox.top + checkbox.translationY + checkbox.height / 2f)) <= 1)
        assertTrue("两行协议需要比复选框更高的文字区", protocol.height > checkbox.height)
        assertTrue("复选框周围应有额外点击范围", row.touchDelegate != null)
    }

    @Test fun protocolAlignsWithButtonLeftAndOtherLoginCentersAcrossRelayouts() {
        val root = FrameLayout(activity)
        val button = FrameLayout(activity).apply { setOnClickListener {} }
        val buttonLabel = TextView(activity).apply { id = sdkId("authsdk_login_view"); text = "本机号码一键登录" }
        button.addView(buttonLabel, FrameLayout.LayoutParams(dp(160), dp(16)).apply { leftMargin = dp(12) })
        root.addView(button, FrameLayout.LayoutParams(dp(200), dp(40), Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(60) })
        val switchParent = FrameLayout(activity)
        root.addView(switchParent, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(20) })
        val switch = TextView(activity).apply { id = sdkId("authsdk_switch_view"); text = "使用其他方式登录" }
        switchParent.addView(switch, FrameLayout.LayoutParams(dp(180), dp(32)).apply { topMargin = dp(90) })
        val row = RelativeLayout(activity)
        root.addView(row, FrameLayout.LayoutParams(dp(220), -2, Gravity.BOTTOM).apply {
            leftMargin = dp(24)
            bottomMargin = dp(16)
        })
        val checkbox = CheckBox(activity).apply { id = sdkId("pns_protocol_checkbox") }
        row.addView(checkbox, RelativeLayout.LayoutParams(dp(20), dp(20)))
        val protocol = TextView(activity).apply { id = sdkId("pns_protocol_textview") }
        row.addView(protocol, RelativeLayout.LayoutParams(dp(180), -2).apply {
            addRule(RelativeLayout.RIGHT_OF, checkbox.id)
        })
        OnekeyAuthUi::class.java.getDeclaredMethod("styleSdkControls", View::class.java)
            .apply { isAccessible = true }.invoke(OnekeyAuthUi, root)

        fun layout(height: Int, width: Int = 320) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(dp(width), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dp(height), View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, dp(width), dp(height))
        }
        for (height in listOf(500, 210)) {
            for (text in listOf("我已阅读并同意", "我已阅读并同意用户注册协议、隐私政策和运营商认证服务协议")) {
                protocol.text = text
                repeat(2) {
                    layout(height, if (it == 0) 320 else 400)
                    val protocolTextLeft = row.left + row.translationX + protocol.left + protocol.compoundPaddingLeft
                    assertEquals("协议文字应对齐完整按钮左缘，尺寸改变及重复布局不累计位移",
                        button.left.toFloat(), protocolTextLeft, 1f)
                    val switchTop = switchParent.top + switch.top + switch.translationY
                    assertEquals("文字上下留白应相等，重复布局不得累计位移",
                        switchTop - button.bottom, row.top - switchTop - switch.height, 1f)
                    assertTrue(switchTop >= button.bottom)
                    assertEquals(dp(60), button.top)
                    assertEquals(dp(40), button.height)
                    assertEquals(dp(height - 16), row.bottom)
                    assertEquals(dp(5), switch.paddingBottom)
                }
            }
        }
        // 空间不足时回退，不移动其他控件；恢复尺寸后重新居中。
        layout(120)
        assertEquals(0f, switch.translationY, 0f)
        layout(500)
        val switchTop = switchParent.top + switch.top + switch.translationY
        assertEquals(switchTop - button.bottom, row.top - switchTop - switch.height, 1f)
    }

    @Test fun checkboxRemainsFullyVisibleBesideShortAndWrappedProtocolText() {
        for (wrapped in listOf(false, true)) {
            val root = FrameLayout(activity)
            root.addView(TextView(activity).apply {
                id = sdkId("authsdk_switch_view")
                text = "使用其他方式登录"
            })
            val row = RelativeLayout(activity)
            root.addView(row, FrameLayout.LayoutParams(dp(240), ViewGroup.LayoutParams.WRAP_CONTENT))
            val checkbox = CheckBox(activity).apply { id = sdkId("pns_protocol_checkbox") }
            val branch = if (wrapped) FrameLayout(activity).apply {
                id = View.generateViewId()
                addView(checkbox, FrameLayout.LayoutParams(dp(20), dp(20)))
            } else checkbox
            row.addView(branch, RelativeLayout.LayoutParams(dp(20), dp(20)))
            val protocol = TextView(activity).apply {
                id = sdkId("pns_protocol_textview")
                textSize = 11f
                includeFontPadding = false
            }
            row.addView(protocol, RelativeLayout.LayoutParams(dp(180), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                addRule(RelativeLayout.RIGHT_OF, branch.id)
            })
            OnekeyAuthUi::class.java.getDeclaredMethod("styleSdkControls", View::class.java)
                .apply { isAccessible = true }.invoke(OnekeyAuthUi, root)
            for (text in listOf("我已阅读并同意", "我已阅读并同意用户注册协议、隐私政策和运营商认证服务协议", "我已阅读并同意")) {
                protocol.text = text
                repeat(2) {
                    root.measure(
                        View.MeasureSpec.makeMeasureSpec(dp(320), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(dp(500), View.MeasureSpec.EXACTLY)
                    )
                    root.layout(0, 0, dp(320), dp(500))
                    val visible = Rect()
                    assertTrue(checkbox.getGlobalVisibleRect(visible))
                    assertEquals("单行、多行及重复布局时图标上下均不能被父容器裁切", checkbox.height, visible.height())
                    val checkboxTop = branch.top + branch.translationY + if (wrapped) checkbox.top else 0
                    assertTrue("图标顶部不能移出协议行", checkboxTop >= 0f)
                    assertTrue("图标底部不能移出协议行", checkboxTop + checkbox.height <= row.height)
                    assertEquals(protocol.top + protocol.height / 2f, checkboxTop + checkbox.height / 2f, 1f)
                }
            }
        }
    }

    @Test fun wrappedCheckboxMovesWithItsContainerSoTheIconIsNotClipped() {
        val root = FrameLayout(activity)
        root.addView(TextView(activity).apply {
            id = sdkId("authsdk_switch_view")
            text = "使用其他方式登录"
        })
        val row = RelativeLayout(activity)
        root.addView(row)
        val holder = FrameLayout(activity).apply { id = View.generateViewId() }
        row.addView(holder, RelativeLayout.LayoutParams(dp(20), dp(20)))
        val checkbox = CheckBox(activity).apply { id = sdkId("pns_protocol_checkbox") }
        holder.addView(checkbox, FrameLayout.LayoutParams(dp(20), dp(20)))
        val protocol = TextView(activity).apply {
            id = sdkId("pns_protocol_textview")
            text = "我已阅读并同意用户注册协议与隐私政策"
        }
        row.addView(protocol, RelativeLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            addRule(RelativeLayout.RIGHT_OF, holder.id)
        })

        OnekeyAuthUi::class.java.getDeclaredMethod("styleSdkControls", View::class.java)
            .apply { isAccessible = true }.invoke(OnekeyAuthUi, root)
        row.measure(
            View.MeasureSpec.makeMeasureSpec(dp(200), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        row.layout(0, 0, dp(200), row.measuredHeight)

        assertEquals("复选框应留在容器内部，避免被裁切", 0f, checkbox.translationY)
        assertTrue(kotlin.math.abs(protocol.top + protocol.height / 2f -
            (holder.top + holder.translationY + checkbox.top + checkbox.height / 2f)) <= 1)
    }
}
