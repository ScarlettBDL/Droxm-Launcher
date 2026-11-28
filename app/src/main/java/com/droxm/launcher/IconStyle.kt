package com.droxm.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build

/** Recolorea los iconos. light y dark son los extremos de la paleta elegida. */
object IconStyle {
    val NAMES = arrayOf(
        "Originales", "Blanco y negro", "Rosa", "Menta", "Celeste", "Violeta", "Color propio"
    )
    private const val ORIGINAL = 0
    const val CUSTOM = 6

    /** background: fondo del icono. foreground: el dibujo. */
    class Palette(val background: Int, val foreground: Int)

    fun brightness(color: Int): Int =
        (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000

    private fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(a: Int, b: Int) = (a + (b - a) * amount).toInt()
        return Color.rgb(
            channel(Color.red(from), Color.red(to)),
            channel(Color.green(from), Color.green(to)),
            channel(Color.blue(from), Color.blue(to))
        )
    }

    // El color elegido queda de fondo; el dibujo va claro u oscuro para que contraste.
    private fun custom(color: Int) = Palette(
        color,
        if (brightness(color) > 140) mix(color, Color.BLACK, 0.75f)
        else mix(color, Color.WHITE, 0.85f)
    )

    fun palette(theme: Int, color: Int): Palette? = when (theme) {
        ORIGINAL -> null
        1 -> Palette(0xFFF2F2F2.toInt(), 0xFF111111.toInt())
        2 -> Palette(0xFFFFD6E7.toInt(), 0xFF8A1C52.toInt())
        3 -> Palette(0xFFCFE6DA.toInt(), 0xFF16241D.toInt())
        4 -> Palette(0xFFD3ECFF.toInt(), 0xFF0E4A73.toInt())
        5 -> Palette(0xFFE8DCFF.toInt(), 0xFF42227A.toInt())
        CUSTOM -> custom(color)
        else -> null
    }

    /** Devuelve el icono ya dibujado al tamaño final, para que mostrarlo sea barato. */
    fun render(context: Context, source: Drawable, theme: Int, color: Int, size: Int): Drawable {
        val colors = palette(theme, color)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (colors == null) {
            source.setBounds(0, 0, size, size)
            source.draw(canvas)
            return BitmapDrawable(context.resources, bitmap)
        }

        // 1) Con capa monocromática (Android 13+): fondo de un color y dibujo del otro.
        val mono = if (Build.VERSION.SDK_INT >= 33) {
            (source as? AdaptiveIconDrawable)?.monochrome
        } else null

        if (mono != null) {
            val mask = (source as AdaptiveIconDrawable)
            mask.setBounds(0, 0, size, size)
            canvas.clipPath(mask.iconMask)
            canvas.drawColor(colors.background)
            // Las capas adaptativas miden 108 y se ven 72: sobresalen 25% por lado.
            val extra = size / 4
            val layer = mono.mutate()
            layer.setBounds(-extra, -extra, size + extra, size + extra)
            layer.setColorFilter(colors.foreground, PorterDuff.Mode.SRC_IN)
            layer.draw(canvas)
        } else {
            // 2) Sin esa capa: duotono según el brillo, para no perder el dibujo.
            val plain = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val old = source.copyBounds()
            source.setBounds(0, 0, size, size)
            source.draw(Canvas(plain))
            source.bounds = old
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(duotone(colors))
            }
            canvas.drawBitmap(plain, 0f, 0f, paint)
            plain.recycle()
        }
        return BitmapDrawable(context.resources, bitmap)
    }

    // salida = oscuro + brillo * (claro - oscuro), canal por canal.
    private fun duotone(p: Palette): ColorMatrix {
        val inverted = brightness(p.foreground) > brightness(p.background)
        val light = if (inverted) p.foreground else p.background
        val dark = if (inverted) p.background else p.foreground
        fun row(dark: Int, light: Int): FloatArray {
            val k = (light - dark) / 255f
            return floatArrayOf(0.299f * k, 0.587f * k, 0.114f * k, 0f, dark.toFloat())
        }
        return ColorMatrix(
            row(Color.red(dark), Color.red(light)) +
                row(Color.green(dark), Color.green(light)) +
                row(Color.blue(dark), Color.blue(light)) +
                floatArrayOf(0f, 0f, 0f, 1f, 0f)
        )
    }
}
