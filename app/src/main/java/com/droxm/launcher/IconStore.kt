package com.droxm.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Decide qué icono mostrar y lo guarda en memoria.
 * Prioridad: el elegido a mano, después el icon pack y al final el color del tema.
 */
class IconStore(private val context: Context) {
    private val settings = Settings(context)
    private val theme = settings.iconTheme
    private val color = settings.iconColor
    private val size = context.dp(settings.get(Settings.ICON))
    private val rendered = ConcurrentHashMap<String, Drawable>()

    private var pack: IconPack? = null
    private var packLoaded = false

    @Synchronized
    private fun pack(): IconPack? {
        if (!packLoaded) {
            pack = settings.iconPack?.let { IconPack.load(context, it) }
            packLoaded = true
        }
        return pack
    }

    @Synchronized
    fun clear() {
        rendered.clear()
        pack = null
        packLoaded = false
    }

    fun prepare(apps: List<AppEntry>) = apps.forEach { runCatching { get(it) } }

    fun get(app: AppEntry): Drawable = rendered[app.key] ?: create(app).also { rendered[app.key] = it }

    private fun create(app: AppEntry): Drawable {
        custom(app.key)?.let { return it }
        pack()?.iconFor(app.key)?.let { return IconStyle.render(context, it, 0, color, size) }
        return IconStyle.render(context, app.rawIcon(), theme, color, size)
    }

    private fun custom(key: String): Drawable? {
        val file = file(context, key)
        if (!file.exists()) return null
        val bitmap = BitmapFactory.decodeFile(file.path) ?: return null
        return BitmapDrawable(context.resources, Bitmap.createScaledBitmap(bitmap, size, size, true))
    }

    companion object {
        private const val SAVED = 192

        fun file(context: Context, key: String): File {
            val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
                .joinToString("") { "%02x".format(it) }
            return File(File(context.filesDir, "icons").apply { mkdirs() }, "$hash.png")
        }

        /** Imagen propia: recorte cuadrado al centro; si es opaca, esquinas redondeadas. */
        fun saveImage(context: Context, key: String, uri: Uri): Boolean = runCatching {
            val source = Images.decode(context, uri, 512) ?: return false
            val side = minOf(source.width, source.height)
            val square = Bitmap.createBitmap(
                source, (source.width - side) / 2, (source.height - side) / 2, side, side
            )
            val scaled = Bitmap.createScaledBitmap(square, SAVED, SAVED, true)
            val opaque = Color.alpha(scaled.getPixel(1, 1)) == 255
            val result = if (opaque) rounded(scaled) else scaled
            write(context, key, result)
        }.getOrDefault(false)

        fun saveDrawable(context: Context, key: String, drawable: Drawable): Boolean = runCatching {
            val bitmap = Bitmap.createBitmap(SAVED, SAVED, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, SAVED, SAVED)
            drawable.draw(Canvas(bitmap))
            write(context, key, bitmap)
        }.getOrDefault(false)

        private fun write(context: Context, key: String, bitmap: Bitmap): Boolean {
            val saved = file(context, key).outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            if (saved) Settings(context).touch()
            return saved
        }

        fun remove(context: Context, key: String) {
            file(context, key).delete()
            Settings(context).touch()
        }

        private fun rounded(source: Bitmap): Bitmap {
            val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val radius = source.width * 0.26f
            Canvas(result).drawRoundRect(
                RectF(0f, 0f, source.width.toFloat(), source.height.toFloat()), radius, radius, paint
            )
            return result
        }
    }
}
