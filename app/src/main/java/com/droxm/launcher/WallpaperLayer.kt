package com.droxm.launcher

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.Animatable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.Surface
import android.view.TextureView
import android.widget.FrameLayout
import android.widget.ImageView
import java.io.File

/** Fondo que se ve solo dentro de Droxm; no toca el fondo del celu. */
class WallpaperLayer(context: Context) : FrameLayout(context) {
    private var animated: Animatable? = null
    private var player: MediaPlayer? = null
    private var prepared = false
    private var visible = false

    init {
        val file = file(context)
        when (if (file.exists()) Settings(context).wallpaperType else NONE) {
            IMAGE -> showImage(file)
            VIDEO -> showVideo(file)
        }
    }

    private fun showImage(file: File) {
        val view = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        val screen = resources.displayMetrics
        val maxSide = maxOf(screen.widthPixels, screen.heightPixels)
        // En Android 9+ los GIF quedan animados.
        val drawable = if (Build.VERSION.SDK_INT >= 28) {
            runCatching {
                ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val side = maxOf(info.size.width, info.size.height)
                    if (side > maxSide) {
                        val scale = maxSide.toFloat() / side
                        decoder.setTargetSize(
                            (info.size.width * scale).toInt().coerceAtLeast(1),
                            (info.size.height * scale).toInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
        } else null

        if (drawable != null) {
            view.setImageDrawable(drawable)
            animated = drawable as? Animatable
        } else {
            view.setImageBitmap(Images.decode(context, Uri.fromFile(file), maxSide))
        }
        addView(view, LayoutParams(-1, -1))
    }

    private fun showVideo(file: File) {
        val texture = TextureView(context)
        texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                release()
                runCatching {
                    player = MediaPlayer().apply {
                        setDataSource(file.path)
                        setSurface(Surface(surface))
                        isLooping = true
                        setVolume(0f, 0f)
                        setOnVideoSizeChangedListener { _, w, h -> crop(texture, w, h) }
                        setOnPreparedListener {
                            prepared = true
                            crop(texture, it.videoWidth, it.videoHeight)
                            it.start()
                            // Si no está visible, queda pausado en el primer cuadro.
                            if (!visible) it.pause()
                        }
                        setOnErrorListener { _, _, _ -> true }
                        prepareAsync()
                    }
                }
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                player?.let { if (prepared) crop(texture, it.videoWidth, it.videoHeight) }
            }

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                release()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) {}
        }
        addView(texture, LayoutParams(-1, -1))
    }

    // Llena la pantalla recortando los bordes, sin deformar el video.
    private fun crop(view: TextureView, videoWidth: Int, videoHeight: Int) {
        if (videoWidth <= 0 || videoHeight <= 0 || view.width == 0 || view.height == 0) return
        val scaleX = view.width.toFloat() / videoWidth
        val scaleY = view.height.toFloat() / videoHeight
        val scale = maxOf(scaleX, scaleY)
        view.setTransform(Matrix().apply {
            setScale(scale / scaleX, scale / scaleY, view.width / 2f, view.height / 2f)
        })
    }

    /** La animación solo corre mientras el launcher se ve, para cuidar la batería. */
    fun setPlaying(playing: Boolean) {
        visible = playing
        if (playing) animated?.start() else animated?.stop()
        val current = player ?: return
        if (prepared) {
            if (playing) current.start() else current.pause()
        }
    }

    fun release() {
        prepared = false
        player?.release()
        player = null
    }

    companion object {
        const val NONE = 0
        const val IMAGE = 1
        const val VIDEO = 2

        fun file(context: Context) = File(context.filesDir, "wallpaper")

        fun import(context: Context, uri: Uri): Boolean {
            val mime = context.contentResolver.getType(uri) ?: ""
            val type = if (mime.startsWith("video/")) VIDEO else IMAGE
            val candidate = File(context.filesDir, "wallpaper.new")
            if (!Images.copy(context, uri, candidate, 80L * 1024 * 1024)) return false
            if (type == IMAGE && Images.decode(context, Uri.fromFile(candidate), 64) == null) {
                candidate.delete()
                return false
            }
            if (!candidate.renameTo(file(context))) return false
            Settings(context).wallpaperType = type
            Settings(context).touch()
            return true
        }

        fun remove(context: Context) {
            file(context).delete()
            Settings(context).wallpaperType = NONE
            Settings(context).touch()
        }
    }
}
