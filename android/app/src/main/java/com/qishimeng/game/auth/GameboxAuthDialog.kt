package com.qishimeng.game.auth

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.bumptech.glide.Glide
import com.qishimeng.game.R
import kotlin.math.roundToInt

class GameboxAuthDialog(
    private val activity: Activity,
    private val authorization: GameboxAuthorization,
    private val onConfirm: () -> Unit,
    private val onFallback: () -> Unit
) : Dialog(activity) {
    private val root = FrameLayout(activity)
    private val panel = LinearLayout(activity).apply {
        tag = "gamebox_panel"
        orientation = LinearLayout.VERTICAL
        background = rounded(Color.WHITE, 12f)
        clipToOutline = true
    }
    private val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val header = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), 0, 0, 0)
        setBackgroundColor(Color.rgb(246, 246, 246))
    }
    private val body = object : ScrollView(activity) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (View.MeasureSpec.getMode(heightMeasureSpec) != View.MeasureSpec.UNSPECIFIED) {
                fitImagesToHeight(View.MeasureSpec.getSize(widthMeasureSpec), View.MeasureSpec.getSize(heightMeasureSpec))
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }.apply {
        isFillViewport = true
    }
    private val description = text("检测到您已在“${authorization.appName}”登录", 14f, "gamebox_description").apply { includeFontPadding = false }
    private val question = text("是否以此账户登录游戏？", 14f, "gamebox_question").apply { includeFontPadding = false }
    private val accountCard = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = rounded(Color.rgb(248, 248, 248), 8f)
    }
    private val icons = LinearLayout(activity).apply { gravity = Gravity.CENTER }
    private val boxIcon = icon("游戏盒图标")
    private val gameIcon = icon("游戏图标")
    private val arrow = text("⇄", 38f).apply {
        setTextColor(Color.rgb(166, 166, 166))
        includeFontPadding = false
        setPadding(0, 0, 0, 0)
    }
    private val account = text(
        "账号：${authorization.username}" + authorization.mobile.takeIf(String::isNotEmpty)?.let { " ($it)" }.orEmpty(),
        16f, "gamebox_account"
    ).apply {
        setLineSpacing(0f, 0.9f)
        setPadding(dp(4), dp(1), dp(4), dp(1))
    }
    private val buttons = LinearLayout(activity).apply { gravity = Gravity.CENTER }
    private val cancelButton = text(authorization.cancelLoginText, 14f, "gamebox_cancel").apply {
        setTextColor(Color.rgb(130, 130, 130))
        background = rounded(Color.rgb(234, 234, 234), 8f)
        button { finishChoice(false) }
    }
    private val confirmButton = text(authorization.confirmLoginText, 14f, "gamebox_confirm").apply {
        setTextColor(Color.WHITE)
        background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.rgb(221, 0, 0), Color.rgb(255, 41, 45))).apply { cornerRadius = dp(8).toFloat() }
        button { finishChoice(true) }
    }
    private var chosen = false
    private var lastWidth = 0
    private var lastHeight = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)
        setCancelable(true)
        setCanceledOnTouchOutside(false)
        setOnCancelListener { finishChoice(false) }
        root.isClickable = true
        root.addView(panel, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        val headerIconSize = dp(16)
        val title = text("快捷登录", 17f, "gamebox_title").apply {
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.GRAY)
            val avatar = activity.getDrawable(R.drawable.gamebox_login_user)?.apply {
                setBounds(0, 0, headerIconSize, headerIconSize)
            }
            setCompoundDrawables(avatar, null, null, null)
            compoundDrawablePadding = dp(6)
        }
        val close = FrameLayout(activity).apply {
            tag = "gamebox_close"
            contentDescription = "关闭快捷登录"
            isClickable = true
            isFocusable = true
            setOnClickListener { finishChoice(false) }
            addView(ImageView(activity).apply {
                setImageResource(R.drawable.gamebox_login_close)
                scaleType = ImageView.ScaleType.FIT_CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, FrameLayout.LayoutParams(headerIconSize, headerIconSize, Gravity.CENTER))
        }
        header.addView(title, LinearLayout.LayoutParams(0, -1, 1f))
        header.addView(close, LinearLayout.LayoutParams(dp(48), -1))
        panel.addView(header, LinearLayout.LayoutParams(-1, dp(42)))
        panel.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))
        body.addView(content, FrameLayout.LayoutParams(-1, -2))
        content.addView(description, LinearLayout.LayoutParams(-1, -2))
        content.addView(question, LinearLayout.LayoutParams(-1, -2))
        content.addView(accountCard, LinearLayout.LayoutParams(-1, -2, 1f))
        accountCard.addView(icons, LinearLayout.LayoutParams(-1, -2))
        icons.addView(boxIcon); icons.addView(arrow); icons.addView(gameIcon)
        accountCard.addView(account, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        panel.addView(buttons, LinearLayout.LayoutParams(-1, dp(30)))
        buttons.addView(cancelButton, LinearLayout.LayoutParams(0, dp(30), 1f).apply { rightMargin = dp(10) })
        buttons.addView(confirmButton, LinearLayout.LayoutParams(0, dp(30), 1f).apply { leftMargin = dp(10) })
        setContentView(root)
        window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.55f)
            WindowCompat.setDecorFitsSystemWindows(this, false)
            WindowInsetsControllerCompat(this, decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        root.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val width = right - left
            val height = bottom - top
            if (width > 0 && height > 0 && (width != lastWidth || height != lastHeight)) layoutFor(width, height)
        }
    }

    override fun onStart() {
        super.onStart()
        window?.setLayout(-1, -1)
        Glide.with(activity).load(authorization.gameboxIcon).placeholder(android.R.drawable.sym_def_app_icon).error(android.R.drawable.sym_def_app_icon).into(boxIcon)
        Glide.with(activity).load(authorization.gameIcon).placeholder(android.R.drawable.sym_def_app_icon).error(android.R.drawable.sym_def_app_icon).into(gameIcon)
    }

    override fun onStop() {
        // 销毁 Activity 时不触发回退；仅真实用户操作进入终态。
        Glide.with(activity.applicationContext).clear(boxIcon)
        Glide.with(activity.applicationContext).clear(gameIcon)
        super.onStop()
    }

    private fun finishChoice(confirm: Boolean) {
        if (chosen) return
        chosen = true
        dismiss()
        if (confirm) onConfirm() else onFallback()
    }

    private fun layoutFor(width: Int, height: Int) {
        lastWidth = width; lastHeight = height
        val panelWidth = authorization.width.pixels(width, activity.resources.displayMetrics.density)
        val panelHeight = authorization.height.pixels(height, activity.resources.displayMetrics.density)
        val padding = minOf(dp(18), panelWidth / 18)
        val verticalPadding = (padding * 0.5f).roundToInt()
        val minimumTextViewport = maxOf(description.lineHeight + dp(3) * 2, question.lineHeight + dp(3) * 2, account.lineHeight + dp(1) * 2)
        // 保留服务端尺寸；固定栏或基本可操作区域也放不下时继续其他登录方式。
        if (panelHeight < dp(42) + dp(30) + verticalPadding * 2 + minimumTextViewport ||
            panelWidth < padding * 2 + (dp(10) + dp(30)) * 2) {
            finishChoice(false)
            return
        }
        panel.layoutParams = FrameLayout.LayoutParams(panelWidth, panelHeight, Gravity.CENTER)
        body.setPadding(padding, verticalPadding, padding, 0)
        buttons.layoutParams = LinearLayout.LayoutParams(-1, dp(30)).apply {
            leftMargin = padding; rightMargin = padding; bottomMargin = verticalPadding
        }
        accountCard.setPadding(padding, dp(7), padding, dp(7))
        accountCard.layoutParams = LinearLayout.LayoutParams(-1, -2, 1f).apply { topMargin = dp(7); bottomMargin = dp(10) }
        description.setPadding(0, dp(3), 0, dp(3))
        question.setPadding(0, dp(3), 0, dp(3))
    }

    private fun fitImagesToHeight(width: Int, height: Int) {
        val contentWidth = (width - body.paddingLeft - body.paddingRight).coerceAtLeast(0)
        val unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val textWidth = View.MeasureSpec.makeMeasureSpec(contentWidth, View.MeasureSpec.EXACTLY)
        description.measure(textWidth, unspecified)
        question.measure(textWidth, unspecified)
        val accountWidth = (contentWidth - accountCard.paddingLeft - accountCard.paddingRight).coerceAtLeast(0)
        account.measure(View.MeasureSpec.makeMeasureSpec(accountWidth, View.MeasureSpec.EXACTLY), unspecified)
        val cardMargins = accountCard.layoutParams as LinearLayout.LayoutParams
        val accountMargins = account.layoutParams as LinearLayout.LayoutParams
        val available = height - body.paddingTop - body.paddingBottom - description.measuredHeight - question.measuredHeight -
            cardMargins.topMargin - cardMargins.bottomMargin - accountCard.paddingTop - accountCard.paddingBottom -
            account.measuredHeight - accountMargins.topMargin - accountMargins.bottomMargin
        val originalSize = minOf(dp(76), contentWidth / 4).coerceAtLeast(1)
        val rowSize = minOf(originalSize, available.coerceAtLeast(0))
        val imageSize = (rowSize * 0.9f).roundToInt()
        // 先缩图再测量正文；若文字本身仍放不下，只滚动正文，底部按钮保持固定。
        setSize(icons, -1, rowSize)
        setSize(boxIcon, imageSize, imageSize)
        setSize(gameIcon, imageSize, imageSize)
        setSize(arrow, rowSize, rowSize)
        arrow.textSize = 38f * rowSize / originalSize
    }

    private fun setSize(view: View, width: Int, height: Int) {
        val params = view.layoutParams
        if (params == null || params.width != width || params.height != height) {
            view.layoutParams = LinearLayout.LayoutParams(width, height)
        }
    }

    private fun icon(description: String) = ImageView(activity).apply {
        contentDescription = description
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = rounded(Color.WHITE, 10f)
        clipToOutline = true
    }

    private fun text(value: String, size: Float, viewTag: String? = null) = TextView(activity).apply {
        text = value; textSize = size; gravity = Gravity.CENTER; tag = viewTag
        setTextColor(Color.rgb(70, 70, 70))
        setPadding(dp(4), dp(5), dp(4), dp(5))
    }

    private fun TextView.button(action: () -> Unit) {
        setSingleLine(true)
        ellipsize = TextUtils.TruncateAt.END
        isClickable = true; isFocusable = true
        setOnClickListener { action() }
    }

    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color); cornerRadius = radius * activity.resources.displayMetrics.density
    }
    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).roundToInt()
}
