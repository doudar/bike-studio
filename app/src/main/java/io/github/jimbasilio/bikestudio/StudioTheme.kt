package io.github.jimbasilio.bikestudio

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

// Some bike firmware lacks symbol and emoji fonts. Keep icons separate from the spoken label.
internal fun TextView.setLabelIcon(icon: Int?, atEnd: Boolean = false) {
    val drawable = icon?.let { context.getDrawable(it)?.mutate() }?.apply {
        val size = textSize.roundToInt()
        setBounds(0, 0, size, size)
        setTint(currentTextColor)
    }
    compoundDrawablePadding = if (drawable == null) 0 else StudioTheme.dp(context, 6)
    if (atEnd) setCompoundDrawablesRelative(null, null, drawable, null)
    else setCompoundDrawablesRelative(drawable, null, null, null)
}

object StudioTheme {
    // Signature Bike Studio dark plum / purple / lavender / gold palette
    const val BG_TOP = 0xff0f0b14.toInt()
    const val BG_MID = 0xff1d1527.toInt()
    const val BG_BOT = 0xff100c15.toInt()

    const val HERO_TOP = 0xff38235a.toInt()
    const val HERO_BOT = 0xff1b1229.toInt()

    const val CARD_TOP = 0xff272033.toInt()
    const val CARD_BOT = 0xff19131f.toInt()
    const val CARD_STROKE = 0xff3d3150.toInt()
    const val CARD_STROKE_SOFT = 0xff312742.toInt()

    const val TOOL_TOP = 0xff221b2c.toInt()
    const val TOOL_BOT = 0xff1a141f.toInt()
    const val TOOL_STROKE = 0xff3a2f4a.toInt()

    const val MODAL_BG = 0xff171120.toInt()
    const val MODAL_STROKE = 0xff4c3a66.toInt()

    const val PURPLE = 0xff664199.toInt()
    const val LAVENDER = 0xffc9b6ea.toInt()
    const val YELLOW = 0xfff5c144.toInt()
    const val GREEN = 0xff77af42.toInt()
    const val ORANGE = 0xffe97724.toInt()
    const val PINK = 0xffff66c4.toInt()
    const val RED = 0xffff5a52.toInt()
    const val CYAN = 0xff45d1f5.toInt()

    const val INK = 0xff1a1224.toInt()
    const val WHITE = 0xfff7f4fa.toInt()
    const val SUBTITLE = 0xffd6cbe6.toInt()
    const val MUTED = 0xffb4a9c4.toInt()
    const val VERSION_LABEL = 0xb8c9b6ea.toInt() // LAVENDER at 72% opacity

    // Translucent glass palette used over scenic wallpapers and Classic glass mode
    const val GLASS_FALLBACK_TOP = 0xdf49385a.toInt()
    const val GLASS_FALLBACK_BOT = 0xe51d1826.toInt()
    const val GLASS_FALLBACK_STROKE = 0x92ffffff.toInt()
    const val GLASS_TOOL_TOP = 0x93312b35.toInt()
    const val GLASS_TOOL_BOT = 0xab110e18.toInt()
    const val GLASS_TOOL_STROKE = 0x65ffffff
    const val GLASS_TILE_TOP = 0x22ffffff
    const val GLASS_TILE_BOT = 0x66100c15
    const val GLASS_TILE_STROKE = 0x70ffffff
    const val GLASS_ICON_TOP = 0x42ffffff
    const val GLASS_ICON_BOT = 0x12ffffff
    const val GLASS_ICON_STROKE = 0x70ffffff

    // Keeps Home controls clear of a docked bottom Grupetto HUD even when expanded.
    const val BOTTOM_HUD_CLEARANCE_DP = 152

    fun dp(ctx: Context, value: Int): Int =
        Math.round(value * ctx.resources.displayMetrics.density)

    fun glassTool(ctx: Context, radiusDp: Int, stroke: Int = GLASS_TOOL_STROKE) =
        surface(ctx, GLASS_TOOL_TOP, GLASS_TOOL_BOT, stroke, radiusDp)

    fun frameIcon(icon: ImageView) {
        icon.background = surface(icon.context, GLASS_ICON_TOP, GLASS_ICON_BOT, GLASS_ICON_STROKE, 13)
        val pad = dp(icon.context, 5)
        icon.setPadding(pad, pad, pad, pad)
    }

    fun surface(
        ctx: Context,
        top: Int,
        bottom: Int,
        stroke: Int,
        radiusDp: Int,
        strokeDp: Int = 1,
    ): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setStroke(dp(ctx, strokeDp), stroke)
        }

    fun dashedSurface(
        ctx: Context,
        top: Int,
        bottom: Int,
        stroke: Int,
        radiusDp: Int,
        strokeDp: Int = 2,
    ): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(ctx, radiusDp).toFloat()
            setStroke(
                dp(ctx, strokeDp),
                stroke,
                dp(ctx, 10).toFloat(),
                dp(ctx, 7).toFloat(),
            )
        }

    fun label(
        ctx: Context,
        text: String,
        sp: Float,
        color: Int,
        bold: Boolean = false,
        singleLine: Boolean = false,
    ): TextView =
        TextView(ctx).apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
            if (singleLine) {
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
        }

    fun icon(ctx: Context, icon: Int, color: Int): ImageView =
        ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color)
        }

    fun column(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    fun row(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

    fun bindTouch(ctx: Context, view: View, radiusDp: Int = 18, onClick: () -> Unit) {
        view.foreground = RippleDrawable(
            ColorStateList.valueOf(0x40ffffff),
            null,
            surface(ctx, WHITE, WHITE, WHITE, radiusDp),
        )
        view.isFocusable = true
        view.isClickable = true
        view.setOnClickListener { onClick() }
    }

    fun bindLongPress(
        view: View,
        a11yLabel: String = "Show options",
        onLongClick: () -> Unit,
    ) {
        view.isLongClickable = true
        view.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(
                host: View,
                info: AccessibilityNodeInfo,
            ) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.addAction(
                    AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_LONG_CLICK,
                        a11yLabel,
                    ),
                )
            }
        }
        view.setOnLongClickListener {
            it.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            onLongClick()
            true
        }
    }
}
