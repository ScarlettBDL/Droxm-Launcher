package com.droxm.launcher

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.exp
import kotlin.math.min

class AlphabetBar(context: Context) : View(context) {
    var letters: List<Char> = listOf(FAVORITES, ALL)
        set(value) {
            field = value
            selected = -1
            invalidate()
        }
    var onLetter: ((Char) -> Unit)? = null
    /** Se llama al seguir arrastrando por debajo del último símbolo. */
    var onPullPastEnd: (() -> Unit)? = null
    private var pulled = false
    /** Se llama al levantar el dedo. */
    var onRelease: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val settings = Settings(context)
    private val letterSize = settings.get(Settings.BAR) * density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = letterSize
        val base = Fonts.custom(context) ?: Typeface.DEFAULT
        typeface = if (settings.boldBar) Typeface.create(base, Typeface.BOLD) else base
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
    }
    // La burbuja usa los colores del tema de iconos; con los originales queda menta.
    private val theme = IconStyle.palette(settings.iconTheme, settings.iconColor)
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme?.background ?: 0xFFB9D3C6.toInt()
    }
    private val bubbleText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme?.foreground ?: 0xFF16241D.toInt()
        textAlign = Paint.Align.CENTER
        textSize = 22f * density
        typeface = Fonts.custom(context) ?: Typeface.DEFAULT
    }

    private var touchY = 0f
    private var strength = 0f   // 0 = recta, 1 = curva completa
    private var selected = -1
    private var dragging = false
    private var animator: ValueAnimator? = null

    private fun step() = min(19f * density, height.toFloat() / letters.size.coerceAtLeast(1))
    private fun top() = (height - step() * letters.size) / 2f

    override fun onDraw(canvas: Canvas) {
        val step = step()
        val top = top()
        val baseX = width - 29f * density
        val sigma = 55f * density
        textPaint.textSize = min(letterSize, step * 0.9f)

        letters.forEachIndexed { i, letter ->
            val y = top + step * i + step / 2f
            val d = y - touchY
            val push = 90f * density * strength * exp(-(d * d) / (2f * sigma * sigma))
            val baseline = y - (textPaint.ascent() + textPaint.descent()) / 2f
            canvas.drawText(letter.toString(), baseX - push, baseline, textPaint)
        }

        if (dragging && selected in letters.indices) {
            val x = baseX - 145f * density
            val radius = 24f * density
            val y = touchY.coerceIn(radius, maxOf(radius, height - radius))
            canvas.drawCircle(x, y, radius, bubblePaint)
            val baseline = y - (bubbleText.ascent() + bubbleText.descent()) / 2f
            canvas.drawText(letters[selected].toString(), x, baseline, bubbleText)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Solo el borde derecho inicia el gesto; el resto pasa a la lista.
                if (event.x < width - 52f * density) return false
                parent.requestDisallowInterceptTouchEvent(true)
                dragging = true
                selected = -1
                pulled = false
                move(event.y)
                animateStrength(1f)
            }
            MotionEvent.ACTION_MOVE -> move(event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                animateStrength(0f)
                onRelease?.invoke()
            }
        }
        return true
    }

    private fun move(y: Float) {
        touchY = y
        val index = ((y - top()) / step()).toInt().coerceIn(0, letters.lastIndex)
        if (index != selected) {
            selected = index
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onLetter?.invoke(letters[index])
        }
        val end = top() + step() * letters.size
        if (!pulled && index == letters.lastIndex && y > end + 24f * density) {
            pulled = true
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onPullPastEnd?.invoke()
        } else if (pulled && y < end) {
            // Al volver a subir sobre el °, la lista vuelve al principio.
            pulled = false
            onLetter?.invoke(letters[index])
        }
        invalidate()
    }

    private fun animateStrength(target: Float) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(strength, target).apply {
            duration = 160
            addUpdateListener {
                strength = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    companion object {
        const val FAVORITES = '☆'
        const val ALL = '°'
    }
}
