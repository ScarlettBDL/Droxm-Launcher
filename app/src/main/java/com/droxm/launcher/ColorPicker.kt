package com.droxm.launcher

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Diálogo con rueda de color (tono y saturación) y control de brillo. */
object ColorPicker {
    fun show(context: Context, initial: Int, onPick: (Int) -> Unit) {
        val hsv = FloatArray(3)
        Color.colorToHSV(initial, hsv)

        // Muestra cómo queda el fondo con el dibujo encima.
        val shape = GradientDrawable().apply { cornerRadius = context.dp(14).toFloat() }
        val preview = TextView(context).apply {
            text = "Aa"
            textSize = 22f
            gravity = Gravity.CENTER
            background = shape
        }
        fun update() {
            val color = Color.HSVToColor(hsv)
            val palette = IconStyle.palette(IconStyle.CUSTOM, color) ?: return
            shape.setColor(palette.background)
            preview.setTextColor(palette.foreground)
        }

        val wheel = Wheel(context, hsv) { update() }
        val brightness = SeekBar(context).apply {
            max = 100
            progress = (hsv[2] * 100).toInt()
            contentDescription = "Brillo"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    hsv[2] = value / 100f
                    wheel.invalidate()
                    update()
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        update()

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(context.dp(20), context.dp(12), context.dp(20), 0)
            addView(wheel, LinearLayout.LayoutParams(context.dp(240), context.dp(240)))
            addView(TextView(context).apply { text = "Brillo" },
                LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(12) })
            addView(brightness, LinearLayout.LayoutParams(-1, -2))
            addView(preview, LinearLayout.LayoutParams(context.dp(56), context.dp(56)).apply {
                topMargin = context.dp(12)
            })
        }

        AlertDialog.Builder(context)
            .setTitle("Color de iconos")
            .setView(ScrollView(context).apply { addView(content) })
            .setPositiveButton("Aplicar") { _, _ -> onPick(Color.HSVToColor(hsv)) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private class Wheel(
        context: Context,
        private val hsv: FloatArray,
        private val onChange: () -> Unit
    ) : View(context) {
        private val density = resources.displayMetrics.density
        private val hues = Paint(Paint.ANTI_ALIAS_FLAG)
        private val whites = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        private fun radius() = min(width, height) / 2f - 12f * density

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            val cx = w / 2f
            val cy = h / 2f
            val colors = IntArray(7) { Color.HSVToColor(floatArrayOf((it * 60f) % 360f, 1f, 1f)) }
            hues.shader = SweepGradient(cx, cy, colors, null)
            whites.shader = RadialGradient(
                cx, cy, radius().coerceAtLeast(1f),
                Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP
            )
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = radius()
            canvas.drawCircle(cx, cy, r, hues)
            canvas.drawCircle(cx, cy, r, whites)
            shade.color = Color.argb(((1f - hsv[2]) * 255).toInt(), 0, 0, 0)
            canvas.drawCircle(cx, cy, r, shade)

            val angle = Math.toRadians(hsv[0].toDouble())
            val x = cx + (cos(angle) * hsv[1] * r).toFloat()
            val y = cy + (sin(angle) * hsv[1] * r).toFloat()
            ring.color = Color.BLACK
            ring.strokeWidth = 5f * density
            canvas.drawCircle(x, y, 9f * density, ring)
            ring.color = Color.WHITE
            ring.strokeWidth = 2.5f * density
            canvas.drawCircle(x, y, 9f * density, ring)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                parent.requestDisallowInterceptTouchEvent(true)
            }
            if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                event.actionMasked == MotionEvent.ACTION_MOVE
            ) {
                val dx = event.x - width / 2f
                val dy = event.y - height / 2f
                val degrees = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                hsv[0] = (degrees + 360f) % 360f
                hsv[1] = (hypot(dx, dy) / radius()).coerceIn(0f, 1f)
                // Con brillo muy bajo la rueda se ve negra: lo sube al tocarla.
                if (hsv[2] < 0.05f) hsv[2] = 1f
                invalidate()
                onChange()
            }
            return true
        }
    }
}
