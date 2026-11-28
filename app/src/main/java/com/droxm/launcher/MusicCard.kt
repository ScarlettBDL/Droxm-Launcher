package com.droxm.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Reproductor del inicio: controla la app de música que esté activa. */
class MusicCard(context: Context) : LinearLayout(context) {
    /** Avisa cuando cambia si hay algo para mostrar. */
    var onAvailability: (() -> Unit)? = null
    var hasMusic = false
        private set

    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private var controllers: List<MediaController> = emptyList()
    private var active: MediaController? = null
    private var listening = false

    private val art = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, context.dp(6).toFloat())
            }
        }
    }
    private val song = line(16f, Color.WHITE)
    private val artist = line(14f, 0xCCFFFFFF.toInt())
    private val previous = control(R.drawable.ic_previous, "Anterior") {
        active?.transportControls?.skipToPrevious()
    }
    private val play = control(R.drawable.ic_play, "Reproducir o pausar") {
        val controller = active ?: return@control
        if (isPlaying(controller)) controller.transportControls.pause()
        else controller.transportControls.play()
    }
    private val next = control(R.drawable.ic_next, "Siguiente") {
        active?.transportControls?.skipToNext()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener {
        watch(it ?: emptyList())
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = refresh()
    }

    init {
        orientation = HORIZONTAL
        addView(art, LayoutParams(context.dp(88), context.dp(88)))

        val buttons = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            listOf(previous, play, next).forEach { button ->
                val cell = LinearLayout(context).apply { gravity = Gravity.CENTER }
                val side = context.dp(if (button === play) 42 else 40)
                cell.addView(button, LayoutParams(side, side))
                addView(cell, LayoutParams(0, -2, 1f))
            }
        }
        play.setBackgroundResource(R.drawable.bg_play)

        val info = LinearLayout(context).apply {
            orientation = VERTICAL
            addView(song)
            addView(artist)
            addView(buttons, LayoutParams(-1, 0, 1f))
        }
        addView(info, LayoutParams(0, context.dp(88), 1f).apply { marginStart = context.dp(16) })

        setOnClickListener { openPlayer() }
    }

    fun start() {
        if (listening || !MediaAccess.granted(context)) {
            if (!listening) watch(emptyList())
            return
        }
        try {
            val own = MediaAccess.component(context)
            sessions.addOnActiveSessionsChangedListener(sessionsListener, own, handler)
            listening = true
            watch(sessions.getActiveSessions(own))
        } catch (e: SecurityException) {
            watch(emptyList())
        }
    }

    fun stop() {
        if (listening) sessions.removeOnActiveSessionsChangedListener(sessionsListener)
        listening = false
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = emptyList()
        active = null
    }

    private fun watch(list: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = list
        controllers.forEach { it.registerCallback(callback, handler) }
        refresh()
    }

    private fun isPlaying(controller: MediaController) =
        controller.playbackState?.state == PlaybackState.STATE_PLAYING

    private fun titleOf(metadata: MediaMetadata?): CharSequence? =
        metadata?.getText(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)

    private fun refresh() {
        val usable = controllers.filter {
            val state = it.playbackState?.state
            state != null && state != PlaybackState.STATE_NONE &&
                state != PlaybackState.STATE_STOPPED && !titleOf(it.metadata).isNullOrBlank()
        }
        // Prioriza lo que está sonando; si no, la sesión en pausa más reciente.
        active = usable.firstOrNull { isPlaying(it) } ?: usable.firstOrNull()
        hasMusic = active != null

        active?.let { controller ->
            val metadata = controller.metadata
            song.text = titleOf(metadata)
            artist.text = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
            val cover = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            if (cover != null) {
                art.setImageBitmap(cover)
            } else {
                // Sin carátula disponible: icono de la app que reproduce.
                art.setImageDrawable(
                    runCatching {
                        context.packageManager.getApplicationIcon(controller.packageName)
                    }.getOrNull()
                )
            }
            play.setImageResource(if (isPlaying(controller)) R.drawable.ic_pause else R.drawable.ic_play)
        }
        onAvailability?.invoke()
    }

    private fun openPlayer() {
        val controller = active ?: return
        val intent = context.packageManager.getLaunchIntentForPackage(controller.packageName)
        if (intent != null) context.startActivity(intent)
    }

    private fun line(size: Float, color: Int) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        Fonts.apply(this)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
    }

    private fun control(icon: Int, description: String, onClick: () -> Unit) =
        ImageButton(context).apply {
            setImageResource(icon)
            setBackgroundColor(Color.TRANSPARENT)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            setOnClickListener { onClick() }
        }
}
