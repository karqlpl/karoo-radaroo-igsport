package com.tiagodias.igpsportkaroo

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Space
import android.widget.Switch
import android.widget.TextView

/** The small view helpers the app's pages share, so they keep the same colours, text sizes and spacing. */
internal val GREEN = Color.rgb(0x2E, 0x7D, 0x32)
internal val SURFACE = Color.rgb(0x1B, 0x20, 0x24)
internal val CONTROL = Color.rgb(0x37, 0x47, 0x4F)
internal val TRACK_OFF = Color.rgb(0x5A, 0x64, 0x6A)
internal const val DISABLED_ALPHA = 0.45f

internal fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

internal fun Context.pageText(size: Float, bold: Boolean = false) = TextView(this).apply {
    textSize = size
    setTextColor(Color.WHITE)
    if (bold) setTypeface(typeface, Typeface.BOLD)
    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
}

/** Smaller, dimmer explanatory text. */
internal fun Context.pageNote(text: Int = 0) = pageText(size = 13f).apply {
    if (text != 0) setText(text)
    alpha = 0.7f
}

/** A page's vertical column, with the app page's padding. */
internal fun Context.pageColumn() = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(24))
}

/** A titled, rounded card added to [parent]; its content goes into the returned column. */
internal fun Context.card(parent: LinearLayout, title: Int? = null): LinearLayout = LinearLayout(this).also { card ->
    card.orientation = LinearLayout.VERTICAL
    card.background = rounded(SURFACE, 14)
    card.setPadding(dp(12), dp(12), dp(12), dp(12))
    parent.addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
    if (title != null) card.addView(pageText(size = 18f, bold = true).apply { setText(title); setPadding(0, 0, 0, dp(6)) })
}

internal fun Context.rounded(color: Int, radius: Int) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
}

/** A flat, rounded button; [setActive] turns it green. */
internal fun Context.pageButton(size: Float = 16f) = Button(this).apply {
    textSize = size
    isAllCaps = false
    setTextColor(Color.WHITE)
    stateListAnimator = null
    minHeight = dp(52)
    minimumHeight = dp(52)
    minWidth = 0
    minimumWidth = 0
    setPadding(dp(4), dp(6), dp(4), dp(6))
    setActive(false)
}

internal fun Button.setActive(active: Boolean) {
    if (background != null && tag == active) return
    tag = active
    isSelected = active
    background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), context.rounded(if (active) GREEN else CONTROL, 10), null)
}

internal fun View.setUsable(usable: Boolean) {
    isEnabled = usable
    alpha = if (usable) 1f else DISABLED_ALPHA
}

/** Adds [views] to [parent] in equal columns; a short last row keeps the column width. */
internal fun Context.addGrid(parent: LinearLayout, views: List<View>, columns: Int) {
    views.chunked(columns).forEach { rowViews ->
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        repeat(columns) { i ->
            // The filler must be MATCH_PARENT too: one child of a fixed height (0) would set the whole row's height.
            row.addView(
                rowViews.getOrNull(i) ?: Space(this),
                LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) },
            )
        }
        parent.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}

/** A switch with a green track while on and a grey one while off. */
internal fun Context.pageSwitch(label: Int) = Switch(this).apply {
    setText(label)
    textSize = 16f
    setTextColor(Color.WHITE)
    showText = false
    setPadding(0, dp(10), 0, dp(4))
    switchPadding = dp(12)
    trackTintList = null
    thumbTintList = null
    trackDrawable = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_checked), pill(GREEN))
        addState(intArrayOf(), pill(TRACK_OFF))
    }
    // Not an InsetDrawable: Switch would shrink the track by its insets.
    thumbDrawable = LayerDrawable(
        arrayOf(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setSize(dp(22), dp(22))
            },
        ),
    ).apply { setLayerInset(0, dp(3), dp(3), dp(3), dp(3)) }
    switchMinWidth = dp(52)
}

private fun Context.pill(color: Int): Drawable = rounded(color, 14).apply { setSize(dp(52), dp(28)) }
