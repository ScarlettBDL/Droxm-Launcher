package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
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
import android.widget.Toast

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

        content.addView(button("Icon pack: ${packName()}") { choosePack() })

        content.addView(title("Fuente", 18f))
        content.addView(note(if (Fonts.exists(this)) "Usando tu fuente importada." else "Usando la fuente del celu."))
        content.addView(button("Importar fuente (.ttf u .otf)") { pickFile(PICK_FONT, "*/*") })
        if (Fonts.exists(this)) content.addView(button("Quitar fuente importada") {
            Fonts.remove(this)
            setContentView(buildUi())
        })

        content.addView(title("Apps", 18f))
        content.addView(button("Organizar favoritos") {
            startActivity(Intent(this, FavoritesActivity::class.java))
        })
        content.addView(button("Apps ocultas (${AppPrefs(this).hidden().size})") { showHidden() })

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
        content.addView(note("El fondo de Droxm se ve solo en el launcher y no cambia el del celu."))
        content.addView(button("Fondo de Droxm: imagen, GIF o video") {
            pickFile(PICK_WALLPAPER, "*/*", arrayOf("image/*", "video/*"))
        })
        if (settings.wallpaperType != WallpaperLayer.NONE) {
            content.addView(button("Quitar fondo de Droxm") {
                WallpaperLayer.remove(this)
                setContentView(buildUi())
            })
        }
        content.addView(button("Cambiar fondo del celu") {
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

    private fun pickFile(request: Int, type: String, mimeTypes: Array<String>? = null) {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(type)
        if (mimeTypes != null) pick.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
        startActivityForResult(pick, request)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        toast("Importando…")
        // Copiar un video puede tardar: se hace fuera de la pantalla.
        val app = applicationContext
        Thread {
            val ok = when (requestCode) {
                PICK_FONT -> Fonts.import(app, uri)
                PICK_WALLPAPER -> WallpaperLayer.import(app, uri)
                else -> false
            }
            runOnUiThread {
                if (!isDestroyed) {
                    setContentView(buildUi())
                    toast(
                        if (ok) "Listo"
                        else if (requestCode == PICK_FONT) "Ese archivo no es una fuente válida"
                        else "No se pudo usar el archivo (máximo 80 MB)"
                    )
                }
            }
        }.start()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun packName(): String {
        val chosen = settings.iconPack ?: return "ninguno"
        return IconPack.installed(this).firstOrNull { it.first == chosen }?.second ?: "no disponible"
    }

    private fun choosePack() {
        val packs = IconPack.installed(this)
        val names = (listOf("Ninguno") + packs.map { it.second }).toTypedArray()
        val selected = packs.indexOfFirst { it.first == settings.iconPack } + 1
        AlertDialog.Builder(this)
            .setTitle(if (packs.isEmpty()) "No encontré icon packs instalados" else "Icon pack")
            .setSingleChoiceItems(names, selected) { dialog, which ->
                settings.iconPack = if (which == 0) null else packs[which - 1].first
                dialog.dismiss()
                setContentView(buildUi())
            }
            .show()
    }

    private fun showHidden() {
        val prefs = AppPrefs(this)
        val keys = prefs.hidden().toList()
        if (keys.isEmpty()) return toast("No hay apps ocultas")
        val manager = packageManager
        val names = keys.map { key ->
            prefs.customName(key) ?: runCatching {
                manager.getActivityInfo(ComponentName.unflattenFromString(key)!!, 0)
                    .loadLabel(manager).toString()
            }.getOrDefault(key.substringBefore('/'))
        }
        val show = BooleanArray(keys.size)
        AlertDialog.Builder(this)
            .setTitle("Marcá las que querés mostrar")
            .setMultiChoiceItems(names.toTypedArray(), show) { _, which, checked -> show[which] = checked }
            .setPositiveButton("Mostrar") { _, _ ->
                keys.forEachIndexed { index, key -> if (show[index]) prefs.setHidden(key, false) }
                setContentView(buildUi())
            }
            .setNegativeButton("Cancelar", null)
            .show()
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

    private companion object {
        const val PICK_FONT = 1
        const val PICK_WALLPAPER = 2
    }
}
