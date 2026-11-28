package com.droxm.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.widget.TextView
import java.io.File

object Images {
    /** Carga una imagen achicada (y derecha en Android 9+) para no gastar memoria de más. */
    fun decode(context: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = maxOf(info.size.width, info.size.height)
                if (side > maxSide) {
                    val scale = maxSide.toFloat() / side
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt().coerceAtLeast(1),
                        (info.size.height * scale).toInt().coerceAtLeast(1)
                    )
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        }
    }.getOrNull()

    /** Copia el archivo elegido a la app, así sigue andando aunque se mueva el original. */
    fun copy(context: Context, uri: Uri, target: File, maxBytes: Long): Boolean {
        val temp = File(target.path + ".tmp")
        val copied = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) return@use false
                        output.write(buffer, 0, read)
                    }
                    total > 0
                }
            } ?: false
        }.getOrDefault(false)
        if (!copied) {
            temp.delete()
            return false
        }
        return temp.renameTo(target)
    }
}

/** Fuente importada por el usuario (.ttf u .otf). */
object Fonts {
    private var cached: Typeface? = null
    private var cachedStamp = -1L

    private fun file(context: Context) = File(context.filesDir, "font")

    fun custom(context: Context): Typeface? {
        val file = file(context)
        if (!file.exists()) return null
        if (file.lastModified() != cachedStamp) {
            cached = load(file)
            cachedStamp = file.lastModified()
        }
        return cached
    }

    fun apply(view: TextView, fallback: Typeface = Typeface.DEFAULT) {
        view.typeface = custom(view.context) ?: fallback
    }

    private fun load(file: File): Typeface? =
        runCatching { Typeface.Builder(file).build() }.getOrNull()

    /** Solo reemplaza la fuente actual si el archivo nuevo es válido. */
    fun import(context: Context, uri: Uri): Boolean {
        val candidate = File(context.filesDir, "font.new")
        if (!Images.copy(context, uri, candidate, 15L * 1024 * 1024)) return false
        val typeface = load(candidate)
        if (typeface == null || typeface == Typeface.DEFAULT || !looksLikeFont(candidate)) {
            candidate.delete()
            return false
        }
        cachedStamp = -1L
        val ok = candidate.renameTo(file(context))
        if (ok) Settings(context).touch()
        return ok
    }

    // Primeros bytes de TrueType, OpenType y colecciones.
    private fun looksLikeFont(file: File): Boolean {
        val head = ByteArray(4)
        file.inputStream().use { if (it.read(head) != 4) return false }
        val text = String(head, Charsets.ISO_8859_1)
        return text == "OTTO" || text == "true" || text == "ttcf" || text == "\u0000\u0001\u0000\u0000"
    }

    fun exists(context: Context) = file(context).exists()

    fun remove(context: Context) {
        file(context).delete()
        cachedStamp = -1L
        Settings(context).touch()
    }
}
