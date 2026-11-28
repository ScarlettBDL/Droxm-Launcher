package com.droxm.launcher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.SweepGradient
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Círculos para elegir el color de los iconos. */
object ThemePicker {
    fun create(context: Context, ui: Ui, settings: Settings, onPick: (Int) -> Unit): View {
        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(8), context.dp(10), context.dp(8), context.dp(10))
        }
        var line: LinearLayout? = null
        IconStyle.NAMES.forEachIndexed { index, name ->
            if (index % 4 == 0) {
                line = LinearLayout(context).also { grid.addView(it) }
            }
            val selected = settings.iconTheme == index
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, context.dp(8), 0, context.dp(8))
                contentDescription = if (selected) "$name, elegido" else name
                isClickable = true
                isFocusable = true
                setOnClickListener { onPick(index) }
                addView(
                    Swatch(context, index, settings.iconColor, selected, ui.accent),
                    LinearLayout.LayoutParams(context.dp(52), context.dp(52))
                )
                addView(ui.text(name, 12f, if (selected) Ui.TEXT else Ui.SUBTLE).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, context.dp(6), 0, 0)
                })
            }
            line?.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        // Completa la última fila para que los círculos queden alineados.
        val missing = (4 - IconStyle.NAMES.size % 4) % 4
        repeat(missing) { line?.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f)) }
        return grid
    }

    private class Swatch(
        context: Context,
        private val theme: Int,
        private val color: Int,
        private val chosen: Boolean,
        private val accent: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val center = width / 2f
            val outer = width / 2f
            val radius = outer - context.dp(5)
            val palette = IconStyle.palette(theme, color)

            paint.style = Paint.Style.FILL
            if (palette == null || theme == IconStyle.CUSTOM && !chosen) {
                // Originales y color propio sin elegir: arcoíris.
                val colors = IntArray(7) { Color.HSVToColor(floatArrayOf((it * 60f) % 360f, 0.65f, 1f)) }
                paint.shader = SweepGradient(center, center, colors, null)
                canvas.drawCircle(center, center, radius, paint)
                paint.shader = null
                if (theme == IconStyle.CUSTOM) {
                    paint.color = Ui.CARD
                    canvas.drawCircle(center, center, radius * 0.55f, paint)
                    paint.color = Color.WHITE
                    paint.textSize = radius * 0.9f
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("+", center, center - (paint.ascent() + paint.descent()) / 2f, paint)
                }
            } else {
                paint.color = palette.background
                canvas.drawCircle(center, center, radius, paint)
                paint.color = palette.foreground
                canvas.drawCircle(center, center, radius * 0.42f, paint)
            }

            if (chosen) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = context.dp(2).toFloat()
                paint.color = accent
                canvas.drawCircle(center, center, outer - context.dp(2), paint)
            }
        }
    }
}
