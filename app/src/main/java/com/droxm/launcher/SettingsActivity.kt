package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private lateinit var settings: Settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(16), dp(24), dp(32))
        }
        content.addView(title("Configuración de Droxm", 24f))

        content.addView(title("Apps", 18f))
        content.addView(slider(Settings.ICON))
        content.addView(slider(Settings.TEXT))

        content.addView(title("Color de iconos", 18f))
        content.addView(button("Estilo: ${IconStyle.NAMES.getOrElse(settings.iconTheme) { IconStyle.NAMES[0] }}") {
            AlertDialog.Builder(this)
                .setTitle("Color de iconos")
                .setSingleChoiceItems(IconStyle.NAMES, settings.iconTheme) { dialog, which ->
                    settings.iconTheme = which
                    dialog.dismiss()
                    setContentView(buildUi())
                    if (which == IconStyle.CUSTOM) pickColor()
                }
                .show()
        })
        if (settings.iconTheme == IconStyle.CUSTOM) {
            content.addView(button("Elegir color") { pickColor() })
        }

        content.addView(title("Música", 18f))
        content.addView(toggle("Mostrar reproductor", settings.showMusic) { settings.showMusic = it })
        if (MediaAccess.granted(this)) {
            content.addView(note("Acceso concedido. El reproductor aparece cuando hay música activa."))
        } else {
            content.addView(note(
                "Para ver qué suena, Android pide acceso a notificaciones. " +
                    "Droxm no lee ni guarda tus notificaciones.\n" +
                    "Si el interruptor aparece bloqueado: Info de la app > ⋮ > " +
                    "Permitir ajustes restringidos."
            ))
            content.addView(button("Dar acceso") {
                startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            })
            content.addView(button("Info de la app") {
                startActivity(Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                ))
            })
        }

        content.addView(title("Reloj", 18f))
        content.addView(slider(Settings.CLOCK))
        content.addView(toggle("Mostrar fecha", settings.showDate) { settings.showDate = it })

        content.addView(title("Barra A-Z", 18f))
        content.addView(slider(Settings.BAR))
        content.addView(toggle("Letras en negrita", settings.boldBar) { settings.boldBar = it })

        content.addView(title("Fondo", 18f))
        content.addView(slider(Settings.DIM))
        content.addView(button("Cambiar fondo de pantalla") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Elegir fondo"))
        })

        content.addView(button("Restablecer apariencia") {
            settings.reset()
            recreate()
        })

        return ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        }
    }

    private fun pickColor() {
        ColorPicker.show(this, settings.iconColor) { color ->
            settings.iconColor = color
            setContentView(buildUi())
        }
    }

    private var started = false

    // Al volver de los ajustes del sistema, actualiza el estado del permiso.
    override fun onResume() {
        super.onResume()
        if (started) setContentView(buildUi())
        started = true
    }

    private fun note(value: String) = TextView(this).apply {
        text = value
        textSize = 13f
        alpha = 0.75f
        setPadding(0, dp(4), 0, dp(8))
    }

    private fun title(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        typeface = Typeface.DEFAULT_BOLD
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun slider(range: Settings.Range): View {
        val label = TextView(this).apply { textSize = 15f }
        fun update(value: Int) {
            label.text = "${range.label}: $value${range.unit}"
        }
        val seek = SeekBar(this).apply {
            max = range.max - range.min
            progress = settings.get(range) - range.min
            setPadding(dp(16), dp(10), dp(16), dp(14))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                    val value = range.min + progress
                    update(value)
                    if (fromUser) settings.set(range, value)
                }
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onStopTrackingTouch(bar: SeekBar) {}
            })
        }
        update(settings.get(range))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label)
            addView(seek)
        }
    }

    private fun toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) =
        Switch(this).apply {
            text = label
            textSize = 15f
            isChecked = checked
            setPadding(0, dp(10), 0, dp(10))
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }
}
