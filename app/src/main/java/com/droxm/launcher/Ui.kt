package com.droxm.launcher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Piezas visuales de la configuración: tarjetas, filas, controles. */
class Ui(private val context: Context) {
    private val settings = Settings(context)

    /** Sigue el tema de iconos; los colores muy oscuros se aclaran para que se vean. */
    val accent: Int = run {
        val base = IconStyle.palette(settings.iconTheme, settings.iconColor)?.background ?: MINT
        if (IconStyle.brightness(base) >= 110) base else blend(base, Color.WHITE, 0.55f)
    }

    fun blend(from: Int, to: Int, amount: Float): Int {
        fun channel(a: Int, b: Int) = (a + (b - a) * amount).toInt()
        return Color.rgb(
            channel(Color.red(from), Color.red(to)),
            channel(Color.green(from), Color.green(to)),
            channel(Color.blue(from), Color.blue(to))
        )
    }

    fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(radius).toFloat()
    }

    private fun ripple(radius: Int, color: Int = Color.TRANSPARENT) = RippleDrawable(
        ColorStateList.valueOf(0x33FFFFFF), shape(color, radius), shape(Color.WHITE, radius)
    )

    fun text(value: CharSequence, size: Float, color: Int = TEXT, bold: Boolean = false) =
        TextView(context).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    fun section(value: String) = text(value, 13f, accent, true).apply {
        setPadding(context.dp(8), context.dp(22), 0, context.dp(8))
    }

    fun note(value: String) = text(value, 13f, SUBTLE).apply {
        setPadding(context.dp(16), context.dp(4), context.dp(16), context.dp(12))
        setLineSpacing(0f, 1.15f)
    }

    /** Agrupa filas en una tarjeta redondeada, separadas por una línea fina. */
    fun card(vararg rows: View?): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(CARD, 22)
        clipToOutline = true
        rows.filterNotNull().forEachIndexed { index, row ->
            if (index > 0) addView(View(context).apply { setBackgroundColor(LINE) },
                LinearLayout.LayoutParams(-1, 1).apply {
                    marginStart = context.dp(16)
                    marginEnd = context.dp(16)
                })
            addView(row, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun labels(title: String, subtitle: String?) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        addView(text(title, 16f, TEXT, true))
        if (subtitle != null) addView(text(subtitle, 13f, SUBTLE).apply {
            setPadding(0, context.dp(2), 0, 0)
        })
    }

    /** Fila que se puede tocar, con icono opcional y flecha. */
    fun row(
        title: String,
        subtitle: String? = null,
        icon: Int = 0,
        arrow: Boolean = true,
        onClick: () -> Unit
    ): View = LinearLayout(context).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(68)
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        background = ripple(0)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
        if (icon != 0) {
            val image = ImageView(context).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(accent)
                scaleType = ImageView.ScaleType.CENTER
                background = shape(blend(CARD, accent, 0.16f), 14)
            }
            addView(image, LinearLayout.LayoutParams(context.dp(42), context.dp(42)).apply {
                marginEnd = context.dp(16)
            })
        }
        addView(labels(title, subtitle), LinearLayout.LayoutParams(0, -2, 1f))
        if (arrow) addView(text("›", 24f, SUBTLE).apply { setPadding(context.dp(12), 0, 0, 0) })
    }

    fun toggle(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val control = Switch(context).apply {
            isChecked = checked
            thumbTintList = ColorStateList(states, intArrayOf(accent, 0xFFB8BEBB.toInt()))
            trackTintList = ColorStateList(states, intArrayOf(blend(CARD, accent, 0.65f), 0xFF565C59.toInt()))
            contentDescription = title
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(68)
            setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
            background = ripple(0)
            setOnClickListener { control.toggle() }
            addView(labels(title, subtitle), LinearLayout.LayoutParams(0, -2, 1f))
            addView(control)
        }
    }

    fun slider(title: String, range: Settings.Range, onDone: () -> Unit = {}): View {
        val value = text("", 14f, accent, true)
        fun show(number: Int) {
            value.text = "$number${range.unit}"
        }
        val seek = SeekBar(context).apply {
            max = range.max - range.min
            progress = settings.get(range) - range.min
            thumbTintList = ColorStateList.valueOf(accent)
            progressTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(0xFF6A716D.toInt())
            contentDescription = title
            setPadding(context.dp(10), context.dp(14), context.dp(10), context.dp(6))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    show(range.min + progress)
                    if (fromUser) settings.set(range, range.min + progress)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) = onDone()
            })
        }
        show(settings.get(range))
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(14), context.dp(16), context.dp(10))
            addView(LinearLayout(context).apply {
                addView(text(title, 16f, TEXT, true), LinearLayout.LayoutParams(0, -2, 1f))
                addView(value)
            })
            addView(seek, LinearLayout.LayoutParams(-1, -2))
        }
    }

    /** Botón grande en forma de píldora. */
    fun pill(label: String, primary: Boolean, onClick: () -> Unit) =
        text(label, 15f, if (!primary) TEXT else if (IconStyle.brightness(accent) > 140) BACKGROUND else Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            minHeight = context.dp(52)
            background = ripple(26, if (primary) accent else CARD)
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    companion object {
        val BACKGROUND = 0xFF0E1110.toInt()
        val CARD = 0xFF1A1F1D.toInt()
        val LINE = 0xFF2A312E.toInt()
        val TEXT = 0xFFF1F4F2.toInt()
        val SUBTLE = 0xFF9BA6A1.toInt()
        private val MINT = 0xFFB9D3C6.toInt()
    }
}
