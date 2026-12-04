package dev.teleport.app

import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * How Teleport looks, after Kiln's design kit: neutral greys, one accent, cards with a thin line,
 * labelled buttons, drawn icons, light and dark following the system. Every colour, radius and
 * text size on the screen comes from here: don't write one anywhere else.
 */
class Look(private val c: Context) {
    val dark = c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    // Kiln's chrome, by its names.
    val canvas = if (dark) 0xFF141518.toInt() else 0xFFE9E8E5.toInt()   // behind the cards
    val panel = grey(if (dark) 0x20 else 0xFA)                          // cards
    val field = grey(if (dark) 0x17 else 0xFF)                          // text fields
    val button = grey(if (dark) 0x28 else 0xF3)                         // a button at rest
    val hover = grey(if (dark) 0x3A else 0xDE)                          // a pressed widget
    val line = grey(if (dark) 0x30 else 0xE2)                           // borders and dividers
    val track = grey(if (dark) 0x3A else 0xDE)                          // progress tracks
    val weak = grey(if (dark) 0x96 else 0x6E)                           // secondary text
    val ink = grey(if (dark) 0xE4 else 0x25)                            // text, primary buttons

    val accent = 0xFF2F6FED.toInt()     // the one colour: progress, installed, switches on
    val ok = 0xFF16A34A.toInt()
    val warn = 0xFFD97706.toInt()
    val error = 0xFFDC3C3C.toInt()

    private fun grey(l: Int) = (0xFF shl 24) or (l shl 16) or (l shl 8) or l

    fun dp(v: Float): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.resources.displayMetrics).toInt()
    fun dp(v: Int): Int = dp(v.toFloat())

    // Radii, by part.
    val rField = 5
    val rButton = 8
    val rCard = 10

    private fun box(fill: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun pressable(shape: Drawable) = RippleDrawable(ColorStateList.valueOf(hover), shape, shape)

    // --- text

    fun text(s: CharSequence, size: Float = 15f, colour: Int = ink, bold: Boolean = false) = TextView(c).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(colour)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    /** The quiet line under things. */
    fun quiet(s: CharSequence) = text(s, 13f, weak)

    /** The small heading over a card. */
    fun heading(s: String) = text(s, 13f, weak, bold = true).apply { setPadding(dp(4), dp(20), 0, dp(8)) }

    /** A state, as a small rounded label in its colour. */
    fun chip(s: String, colour: Int) = text(s, 12f, colour, bold = true).apply {
        background = box((colour and 0x00FFFFFF) or (if (dark) 0x33000000 else 0x1F000000), rCard)
        setPadding(dp(8), dp(3), dp(8), dp(3))
        maxLines = 1
    }

    // --- pieces

    fun card() = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = box(panel, rCard, line)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) }
    }

    fun row() = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun divider() = View(c).apply {
        setBackgroundColor(line)
        layoutParams = LinearLayout.LayoutParams(MATCH, dp(1)).apply { topMargin = dp(12); bottomMargin = dp(4) }
    }

    /** A labelled button. [primary] is the one thing to do here: ink, like Kiln's primary buttons. */
    fun button(label: String, primary: Boolean = false, small: Boolean = false, tap: () -> Unit) =
        text(label, if (small) 13f else 15f, if (primary) panel else ink, bold = true).apply {
            gravity = Gravity.CENTER
            background = pressable(if (primary) box(ink, rButton) else box(button, rButton, line))
            val h = if (small) dp(7) else dp(11)
            setPadding(dp(if (small) 12 else 16), h, dp(if (small) 12 else 16), h)
            maxLines = 1
            setOnClickListener { tap() }
        }

    fun field(hintText: String) = EditText(c).apply {
        hint = hintText
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(ink)
        setHintTextColor(weak)
        background = box(field, rField, line)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setSingleLine()
        ellipsize = TextUtils.TruncateAt.END
    }

    /** Something a tap opens or does, with the pressed look. */
    fun tappable(v: View, tap: () -> Unit) = v.apply {
        background = pressable(box(panel, rButton))
        setOnClickListener { tap() }
    }

    /** A small filled dot: a setup step done, or not. */
    fun dot(colour: Int) = View(c).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(colour) }
        layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(12) }
    }

    /** The caret beside an app: drawn, not a font symbol. Points right when closed, down when open. */
    fun caret(open: Boolean) = View(c).apply {
        background = Caret(weak, dp(1.5f).toFloat(), open)
        layoutParams = LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginEnd = dp(8) }
    }

    private class Caret(colour: Int, width: Float, val open: Boolean) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colour
            style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val u = b.width() / 16f
            val path = Path()
            if (open) {
                path.moveTo(b.left + 4 * u, b.top + 6 * u)
                path.lineTo(b.left + 8 * u, b.top + 10 * u)
                path.lineTo(b.left + 12 * u, b.top + 6 * u)
            } else {
                path.moveTo(b.left + 6 * u, b.top + 4 * u)
                path.lineTo(b.left + 10 * u, b.top + 8 * u)
                path.lineTo(b.left + 6 * u, b.top + 12 * u)
            }
            canvas.drawPath(path, paint)
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        const val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        const val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

        /** Takes the room left in a row. */
        fun fill() = LinearLayout.LayoutParams(0, WRAP, 1f)
    }
}
