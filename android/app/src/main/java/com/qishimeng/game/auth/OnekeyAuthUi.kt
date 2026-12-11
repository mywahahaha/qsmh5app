package com.qishimeng.game.auth

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Gravity
import android.view.TouchDelegate
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.TextView
import com.mobile.auth.gatewayauth.AuthRegisterXmlConfig
import com.mobile.auth.gatewayauth.AuthUIConfig
import com.mobile.auth.gatewayauth.PhoneNumberAuthHelper
import com.mobile.auth.gatewayauth.ResultCode
import com.mobile.auth.gatewayauth.ui.AbstractPnsViewDelegate
import com.qishimeng.game.R
import com.qishimeng.game.web.FullscreenViewport
import java.lang.ref.WeakReference
import kotlin.math.ceil
import kotlin.math.roundToInt

/** 保留 SDK 的认证与协议控件，仅配置位置、样式和品牌头部。所有 SDK 尺寸参数为 dp。 */
object OnekeyAuthUi {
    // 2.14.24 的内容区即使隐藏导航也从顶部 50dp 开始，偏移量相对此内容区。
    private const val SDK_BODY_TOP_DP = 50
    fun build(activity: Activity, config: OnekeyConfig): AuthUIConfig {
        val metrics = activity.resources.displayMetrics
        val viewport = FullscreenViewport.resolve(
            activity.window.decorView.width, activity.window.decorView.height,
            metrics.widthPixels, metrics.heightPixels
        )
        val shortDp = minOf(viewport.widthPx, viewport.heightPx) / metrics.density
        val longDp = maxOf(viewport.widthPx, viewport.heightPx) / metrics.density
        val landscape = config.screenCode == AliyunAuthAdapter.SCREEN_LANDSCAPE
        val width = ((if (landscape) longDp else shortDp) * config.dialogWidthPercent.coerceIn(1, 100) / 100f).toInt().coerceAtLeast(1)
        val height = ((if (landscape) shortDp else longDp) * config.dialogHeightPercent.coerceIn(1, 100) / 100f).toInt().coerceAtLeast(1)
        val contentHeight = (height - 38).coerceAtLeast(1)
        val compact = height < 220
        val scale = ((height - SDK_BODY_TOP_DP) / 130f).coerceIn(0.4f, 1f)
        val numberY = if (compact) SDK_BODY_TOP_DP else 38 + (contentHeight * 0.15f).toInt()
        val numberSize = if (compact) (20 * scale).toInt().coerceAtLeast(10) else (height * 0.10f).toInt().coerceIn(20, 30)
        val sloganSize = 12
        val switchSize = 14
        val privacySize = 11
        // SDK TextView 含系统字体上下留白，基线间距不能只按字号计算。
        val sloganY = numberY + ceil(numberSize * 1.4f).toInt() + if (compact) 0 else 4
        val buttonY = if (compact) sloganY + ceil(sloganSize * 1.5f).toInt() + 3
            else maxOf(sloganY + 20, 38 + (contentHeight * 0.45f).toInt())
        val buttonHeight = if (compact) (26 * scale).toInt().coerceAtLeast(16) else (height * 0.13f).toInt().coerceIn(30, 44)
        // SDK 初始位置；完成布局后在登录按钮与协议区域之间居中。
        val switchY = buttonY + buttonHeight + if (compact) 8 else 17

        val builder = AuthUIConfig.Builder()
            .setDialogWidth(width)
            .setDialogHeight(height)
            .setDialogCenterm(true)
            .setDialogBottom(false)
            .setDialogAlpha(0.45f)
            .setScreenOrientation(if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
            .setStatusBarHidden(true)
            .setNavHidden(true)
            .setNavText("")
            .setLogoHidden(true)
            .setPageBackgroundPath("onekey_dialog_background")
            .setAuthPageActIn("onekey_fade_in", "onekey_fade_out")
            .setAuthPageActOut("onekey_fade_in", "onekey_fade_out")
            .setNumberColor(Color.rgb(85, 85, 85))
            .setNumberSizeDp(numberSize)
            .setNumberLayoutGravity(Gravity.CENTER_HORIZONTAL)
            .setNumFieldOffsetY((numberY - SDK_BODY_TOP_DP).coerceAtLeast(0))
            .setSloganHidden(false)
            .setSloganTextColor(Color.rgb(153, 153, 153))
            .setSloganTextSizeDp(sloganSize)
            .setSloganOffsetY((sloganY - SDK_BODY_TOP_DP).coerceAtLeast(0))
            .setLogBtnText(config.loginText)
            .setLogBtnTextColor(Color.WHITE)
            .setLogBtnTextSizeDp(if (compact) (14 * scale).toInt().coerceAtLeast(9) else 16)
            .setLogBtnBackgroundPath("onekey_login_button")
            .setLogBtnLayoutGravity(Gravity.CENTER_HORIZONTAL)
            .setLogBtnWidth(width * 2 / 3)
            .setLogBtnMarginLeftAndRight(0)
            .setLogBtnHeight(buttonHeight)
            .setLogBtnOffsetY((buttonY - SDK_BODY_TOP_DP).coerceAtLeast(0))
            .setLogBtnToastHidden(true)
            .setSwitchAccHidden(false)
            .setSwitchAccText(config.otherLoginText)
            .setSwitchAccTextColor(Color.rgb(102, 102, 102))
            .setSwitchAccTextSizeDp(switchSize)
            .setSwitchOffsetY((switchY - SDK_BODY_TOP_DP).coerceAtLeast(0))
            .setPrivacyState(false)
            .setCheckboxHidden(false)
            .setCheckedImgPath("onekey_checkbox_checked")
            .setUncheckedImgPath("onekey_checkbox_unchecked")
            .setCheckBoxWidth(20)
            .setCheckBoxHeight(20)
            .setCheckBoxMarginTop(0)
            .setAppPrivacyColor(Color.rgb(102, 102, 102), Color.BLUE)
            .setPrivacyTextSizeDp(privacySize)
            .setPrivacyBefore("我已阅读并同意")
            .setPrivacyEnd("")
            .setVendorPrivacyPrefix("《")
            .setVendorPrivacySuffix("》")
            .setPrivacyMargin(maxOf(16, (width * 0.09f).toInt()))
            .setProtocolGravity(Gravity.LEFT)
            // 从底部定位，让 SDK 按完整协议文本测量高度，避免顶部定位压缩多行文字。
            .setPrivacyOffsetY_B(if (compact) 8 else 16)
            .setWebNavColor(Color.rgb(197, 45, 40))
            .setWebNavTextColor(Color.WHITE)
            .setWebNavReturnImgPath("onekey_back")
            .setWebViewStatusBarColor(Color.rgb(197, 45, 40))
        config.protocols.take(2).forEachIndexed { index, protocol ->
            if (index == 0) builder.setAppPrivacyOne(protocol.first, protocol.second)
            else builder.setAppPrivacyTwo(protocol.first, protocol.second)
        }
        return builder.create()
    }

    fun configureHeader(helper: PhoneNumberAuthHelper, onClose: () -> Unit) {
        var headerView: WeakReference<View>? = null
        var privacyPrompt: OnekeyPrivacyPrompt? = null
        helper.expandAuthPageCheckedScope(true)
        helper.removeAuthRegisterViewConfig()
        helper.removeAuthRegisterXmlConfig()
        // userControlAuthPageCancel 的系统返回事件只发往 UI 监听器。
        helper.setUIClickListener { code, _, data ->
            if (code == ResultCode.CODE_ERROR_USER_LOGIN_BTN && privacyPrompt == null) {
                privacyPrompt = headerView?.get()
                    ?.takeIf { it.isAttachedToWindow }
                    ?.rootView
                    ?.let { it as? FrameLayout }
                    ?.let(::OnekeyPrivacyPrompt)
            }
            privacyPrompt?.onUiClick(code, data)
            if (code == ResultCode.CODE_ERROR_USER_CONTROL_CANCEL_BYKEY ||
                code == ResultCode.CODE_ERROR_USER_CONTROL_CANCEL_BYBTN ||
                code == ResultCode.CODE_ERROR_USER_SWITCH
            ) onClose()
        }
        helper.addAuthRegisterXmlConfig(AuthRegisterXmlConfig.Builder()
            .setLayout(R.layout.onekey_auth_header, object : AbstractPnsViewDelegate() {
                override fun onViewCreated(view: View) {
                    headerView = WeakReference(view)
                    privacyPrompt = null
                    view.findViewById<View>(R.id.onekey_header).outlineProvider = object : ViewOutlineProvider() {
                        override fun getOutline(view: View, outline: Outline) {
                            val radius = 14 * view.resources.displayMetrics.density
                            // 下圆角延伸到图片区域外，兼容旧版 Android 仅支持圆角矩形轮廓裁切。
                            outline.setRoundRect(0, 0, view.width, view.height + ceil(radius).toInt(), radius)
                        }
                    }
                    view.findViewById<View>(R.id.onekey_close).setOnClickListener { onClose() }
                    val observer = view.viewTreeObserver
                    observer.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
                        override fun onGlobalLayout() {
                            if (styleSdkControls(view.rootView)) {
                                view.viewTreeObserver.removeOnGlobalLayoutListener(this)
                            }
                        }
                    })
                }
            }).build())
    }

    private fun styleSdkControls(root: View): Boolean {
        fun sdkId(name: String) = root.resources.getIdentifier(name, "id", root.context.packageName)
        val switchId = sdkId("authsdk_switch_view")
        val checkboxId = sdkId("pns_protocol_checkbox")
        val protocolId = sdkId("pns_protocol_textview")
        val loginId = sdkId("authsdk_login_view")
        val loginView = loginId.takeIf { it != 0 }?.let { root.findViewById<View>(it) }
        // SDK 的登录文字可能位于可点击按钮容器内，以完整按钮作为上边界。
        val loginButton = loginView?.let { view ->
            generateSequence(view) { it.parent as? View }.takeWhile { it !== root }
                .firstOrNull { it.hasOnClickListeners() } ?: view
        }
        fun descendants(view: View): Sequence<View> = sequence {
            yield(view)
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
            }
        }
        val views = descendants(root).toList()
        val switch = switchId.takeIf { it != 0 }?.let { root.findViewById<View>(it) as? TextView }
            ?: views.filterIsInstance<TextView>().firstOrNull { it.text?.toString()?.contains("其他方式登录") == true }
            ?: return false
        val checkbox = checkboxId.takeIf { it != 0 }?.let { root.findViewById<View>(it) as? CheckBox }
            ?: views.filterIsInstance<CheckBox>().singleOrNull()
            ?: return false
        val protocol = protocolId.takeIf { it != 0 }?.let { root.findViewById<View>(it) as? TextView }
            ?: views.filterIsInstance<TextView>().firstOrNull { it.text?.toString()?.contains("我已阅读并同意") == true }
            ?: return false
        val protocolAncestors = generateSequence(protocol.parent as? View) { it.parent as? View }.toSet()
        val row = generateSequence(checkbox.parent as? View) { it.parent as? View }
            .firstOrNull { it in protocolAncestors } as? android.view.ViewGroup ?: return false
        var checkboxBranch: View = checkbox
        while (checkboxBranch.parent !== row) checkboxBranch = checkboxBranch.parent as View
        val density = root.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()

        switch.setTypeface(switch.typeface, Typeface.BOLD)
        switch.setPadding(switch.paddingLeft, dp(5), switch.paddingRight, dp(5))
        row.minimumHeight = dp(28)
        // 单行 11dp 协议可能比图标矮；先为图标留足高度，避免居中时向上移出协议行。
        protocol.minimumHeight = maxOf(protocol.minimumHeight, dp(20))
        protocol.gravity = (protocol.gravity and Gravity.VERTICAL_GRAVITY_MASK.inv()) or Gravity.CENTER_VERTICAL

        fun positionInRow(view: View): Pair<Float, Float> {
            var current = view
            var x = 0f
            var y = 0f
            while (current !== row) {
                x += current.left + current.translationX
                y += current.top + current.translationY
                current = current.parent as View
            }
            return x to y
        }
        fun leftInRoot(view: View): Float {
            var current = view
            var left = 0f
            while (current !== root) {
                left += current.left + current.translationX
                current = current.parent as View
                left -= current.scrollX
            }
            return left
        }
        fun alignProtocol() {
            if (row.width == 0 || protocol.width == 0) return
            val checkboxPosition = positionInRow(checkbox)
            val protocolPosition = positionInRow(protocol)
            val textLeft = protocolPosition.first + protocol.paddingLeft
            val requiredPadding = (checkboxPosition.first + dp(28) - textLeft).roundToInt()
            if (requiredPadding > 0) {
                protocol.setPadding(protocol.paddingLeft + requiredPadding,
                    protocol.paddingTop, protocol.paddingRight, protocol.paddingBottom)
            }
            loginButton?.takeIf { it.width > 0 }?.let { button ->
                // 以完整按钮左缘对齐协议文字起点，复选框随协议行平移；不累计位移。
                val protocolTextLeft = leftInRoot(protocol) + protocol.compoundPaddingLeft
                row.translationX += leftInRoot(button) - protocolTextLeft
            }
            val textCenter = protocolPosition.second + protocol.height / 2f
            val checkboxTop = (textCenter - checkbox.height / 2f)
                .coerceIn(0f, (row.height - checkbox.height).coerceAtLeast(0).toFloat())
            // 移动外层容器，并限制在协议行内；负位移会被父容器默认裁切。
            checkboxBranch.translationY += checkboxTop - checkboxPosition.second
            val updatedPosition = positionInRow(checkbox)
            val bounds = Rect(
                (updatedPosition.first - dp(6)).roundToInt(),
                (updatedPosition.second - dp(6)).roundToInt(),
                (updatedPosition.first + checkbox.width + dp(6)).roundToInt(),
                (updatedPosition.second + checkbox.height + dp(6)).roundToInt()
            )
            bounds.intersect(0, 0, row.width, row.height)
            row.touchDelegate = TouchDelegate(bounds, checkbox)
        }
        fun topInRoot(view: View): Float {
            var current = view
            var top = 0f
            while (current !== root) {
                top += current.top + current.translationY
                current = current.parent as View
                top -= current.scrollY
            }
            return top
        }
        fun centerOtherLogin() {
            val button = loginButton ?: return
            if (button.height == 0 || row.height == 0 || switch.height == 0) return
            val buttonBottom = topInRoot(button) + button.height
            val privacyTop = topInRoot(row)
            if (privacyTop - buttonBottom < switch.height) {
                // 空间不足时保留 SDK 初始位置，不挤动登录按钮或协议。
                switch.translationY = 0f
                return
            }
            val targetTop = (buttonBottom + privacyTop - switch.height) / 2f
            switch.translationY += targetTop - topInRoot(switch)
        }
        val layoutListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            alignProtocol()
            centerOtherLogin()
        }
        row.addOnLayoutChangeListener(layoutListener)
        protocol.addOnLayoutChangeListener(layoutListener)
        switch.addOnLayoutChangeListener(layoutListener)
        loginButton?.addOnLayoutChangeListener(layoutListener)
        root.addOnLayoutChangeListener(layoutListener)
        alignProtocol()
        centerOtherLogin()
        return true
    }
}
