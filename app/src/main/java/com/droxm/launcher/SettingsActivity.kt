package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/** Configuración: un inicio con categorías y una pantalla para cada una. */
class SettingsActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var ui: Ui
    private var page = HOME
    private var scroll: ScrollView? = null
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        page = savedInstanceState?.getInt(STATE_PAGE) ?: HOME
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_PAGE, page)
    }

    // Al volver de otra pantalla se actualiza lo que haya cambiado.
    override fun onResume() {
        super.onResume()
        if (started) render()
        started = true
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page != HOME) go(HOME) else finish()
    }

    private fun go(target: Int) {
        page = target
        scroll = null
        render()
    }

    /** Vuelve a dibujar la pantalla actual sin perder la posición. */
    private fun render() {
        val position = scroll?.scrollY ?: 0
        ui = Ui(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(32))
        }
        content.addView(header())
        when (page) {
            ICONS -> iconsPage(content)
            HOME_SCREEN -> homeScreenPage(content)
            BAR -> barPage(content)
            WALLPAPER -> wallpaperPage(content)
            FONT -> fontPage(content)
            MUSIC -> musicPage(content)
            else -> mainPage(content)
        }
        val view = ScrollView(this).apply {
            fitsSystemWindows = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(Ui.BACKGROUND)
            addView(content)
        }
        scroll = view
        setContentView(view)
        view.post { view.scrollTo(0, position) }
    }

    private fun header(): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(14))
        addView(ui.text("‹", 30f).apply {
            gravity = Gravity.CENTER
            contentDescription = "Volver"
            background = ui.shape(Ui.CARD, 22)
            setOnClickListener { onBackPressed() }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val title = when (page) {
            ICONS -> "Apps e iconos"
            HOME_SCREEN -> "Pantalla de inicio"
            BAR -> "Barra A-Z"
            WALLPAPER -> "Fondo"
            FONT -> "Fuente"
            MUSIC -> "Música"
            else -> "Droxm"
        }
        addView(ui.text(title, if (page == HOME) 28f else 22f, Ui.TEXT, true).apply {
            setPadding(dp(16), 0, 0, 0)
        })
    }

    private fun mainPage(content: LinearLayout) {
        content.addView(ui.section("Apariencia"))
        content.addView(ui.card(
            ui.row("Apps e iconos", "Color, tamaño e icon packs", R.drawable.ic_set_apps) { go(ICONS) },
            ui.row("Pantalla de inicio", "Reloj y fecha", R.drawable.ic_set_home) { go(HOME_SCREEN) },
            ui.row("Barra A-Z", "Tamaño y estilo de las letras", R.drawable.ic_set_letters) { go(BAR) },
            ui.row("Fondo", "Imagen, GIF o video", R.drawable.ic_set_wallpaper) { go(WALLPAPER) },
            ui.row("Fuente", if (Fonts.exists(this)) "Fuente importada" else "La del celu", R.drawable.ic_set_font) { go(FONT) }
        ))

        content.addView(ui.section("Tus apps"))
        val hidden = AppPrefs(this).hidden().size
        content.addView(ui.card(
            ui.row("Organizar favoritos", "Cambiar el orden del inicio", R.drawable.ic_set_star) {
                startActivity(Intent(this, FavoritesActivity::class.java))
            },
            ui.row(
                "Apps ocultas",
                if (hidden == 0) "Ninguna" else "$hidden ${if (hidden == 1) "oculta" else "ocultas"}",
                R.drawable.ic_set_hidden
            ) { showHidden() }
        ))

        content.addView(ui.section("Extras"))
        content.addView(ui.card(
            ui.row("Música", "Reproductor en el inicio", R.drawable.ic_set_music) { go(MUSIC) }
        ))

        content.addView(ui.pill("Restablecer apariencia", false) { confirmReset() },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
    }

    private fun iconsPage(content: LinearLayout) {
        content.addView(preview())

        content.addView(ui.section("Color de iconos"))
        content.addView(ui.card(ThemePicker.create(this, ui, settings) { index ->
            if (index == IconStyle.CUSTOM) {
                pickColor()
            } else {
                settings.iconTheme = index
                render()
            }
        }))

        content.addView(ui.section("Icon pack"))
        content.addView(ui.card(ui.row("Icon pack", packName()) { choosePack() }))
        content.addView(ui.note("El icono que elijas a mano para una app tiene prioridad sobre el pack y el color."))

        content.addView(ui.section("Tamaño"))
        content.addView(ui.card(
            ui.slider("Iconos", Settings.ICON) { render() },
            ui.slider("Nombres", Settings.TEXT) { render() }
        ))
    }

    /** Muestra cómo se ven las apps con los ajustes actuales. */
    private fun preview(): View {
        val service = getSystemService(LauncherApps::class.java)
        val prefs = AppPrefs(this)
        var apps = Apps.find(service, prefs, prefs.favorites().take(3))
        if (apps.isEmpty()) {
            apps = service.getActivityList(null, Process.myUserHandle())
                .filter { it.componentName.packageName != packageName }
                .take(3)
                .map { AppEntry(it) }
        }
        val icons = IconStore(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            background = ui.shape(ui.blend(Ui.BACKGROUND, ui.accent, 0.12f), 22)
        }
        apps.forEach { app ->
            box.addView(LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(8), 0, dp(8))
                val size = dp(settings.get(Settings.ICON))
                addView(ImageView(context).apply { setImageDrawable(icons.get(app)) },
                    LinearLayout.LayoutParams(size, size))
                addView(ui.text(app.label, settings.get(Settings.TEXT).toFloat()).apply {
                    maxLines = 1
                    Fonts.apply(this, Typeface.create("sans-serif-medium", Typeface.NORMAL))
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(23) })
            })
        }
        return box
    }

    private fun homeScreenPage(content: LinearLayout) {
        content.addView(ui.section("Reloj"))
        content.addView(ui.card(
            ui.slider("Tamaño", Settings.CLOCK),
            ui.toggle("Mostrar fecha", "Debajo de la hora", settings.showDate) { settings.showDate = it }
        ))
    }

    private fun barPage(content: LinearLayout) {
        content.addView(ui.section("Letras"))
        content.addView(ui.card(
            ui.slider("Tamaño", Settings.BAR),
            ui.toggle("Negrita", "Letras más gruesas", settings.boldBar) { settings.boldBar = it }
        ))
        content.addView(ui.note("La burbuja usa el color que elijas para los iconos."))
    }

    private fun wallpaperPage(content: LinearLayout) {
        val type = settings.wallpaperType
        val current = when (type) {
            WallpaperLayer.IMAGE -> "Usando una imagen propia"
            WallpaperLayer.VIDEO -> "Usando un video propio"
            else -> "Usando el fondo del celu"
        }
        content.addView(ui.section("Fondo de Droxm"))
        content.addView(ui.card(
            ui.row("Elegir imagen, GIF o video", current) {
                pickFile(PICK_WALLPAPER, "*/*", arrayOf("image/*", "video/*"))
            },
            if (type == WallpaperLayer.NONE) null else ui.row("Quitar", "Volver al fondo del celu", arrow = false) {
                WallpaperLayer.remove(this)
                render()
            }
        ))
        content.addView(ui.note("Se ve solo dentro del launcher. Los videos van sin sonido."))
        content.addView(ui.card(ui.slider("Oscurecer", Settings.DIM)))
        content.addView(ui.section("Fondo del celu"))
        content.addView(ui.card(ui.row("Cambiar fondo del sistema") {
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Elegir fondo"))
        }))
    }

    private fun fontPage(content: LinearLayout) {
        val imported = Fonts.exists(this)
        content.addView(ui.text("12:45\nAaBbCc Ññ 0123", 28f).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
            background = ui.shape(ui.blend(Ui.BACKGROUND, ui.accent, 0.12f), 22)
            Fonts.apply(this)
        }, LinearLayout.LayoutParams(-1, -2))
        content.addView(ui.section("Tu fuente"))
        content.addView(ui.card(
            ui.row("Importar fuente", "Archivos .ttf u .otf") { pickFile(PICK_FONT, "*/*") },
            if (!imported) null else ui.row("Quitar fuente", "Volver a la del celu", arrow = false) {
                Fonts.remove(this)
                render()
            }
        ))
    }

    private fun musicPage(content: LinearLayout) {
        content.addView(ui.section("Reproductor"))
        content.addView(ui.card(
            ui.toggle("Mostrar en el inicio", "Aparece cuando hay música activa", settings.showMusic) {
                settings.showMusic = it
            }
        ))
        content.addView(ui.section("Permiso"))
        if (MediaAccess.granted(this)) {
            content.addView(ui.card(ui.row("Acceso concedido", "Tocá para administrarlo") { openNotificationAccess() }))
        } else {
            content.addView(ui.note(
                "Para ver qué suena, Android pide acceso a notificaciones. " +
                    "Droxm no lee ni guarda tus notificaciones. " +
                    "Si el interruptor aparece bloqueado, entrá a Info de la app > ⋮ > " +
                    "Permitir ajustes restringidos."
            ))
            content.addView(ui.pill("Dar acceso", true) { openNotificationAccess() })
            content.addView(ui.pill("Info de la app", false) {
                startActivity(Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", packageName, null)
                ))
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
    }

    private fun openNotificationAccess() {
        startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    private fun confirmReset() {
        AlertDialog.Builder(this)
            .setTitle("¿Restablecer apariencia?")
            .setMessage("Vuelven los tamaños, colores y opciones iniciales. Tus favoritos no se borran.")
            .setPositiveButton("Restablecer") { _, _ ->
                settings.reset()
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun pickColor() {
        ColorPicker.show(this, settings.iconColor) { color ->
            settings.iconColor = color
            settings.iconTheme = IconStyle.CUSTOM
            render()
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
                    render()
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
        val chosen = settings.iconPack ?: return "Ninguno"
        return IconPack.installed(this).firstOrNull { it.first == chosen }?.second ?: "No disponible"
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
                render()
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
                render()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private companion object {
        const val STATE_PAGE = "page"
        const val HOME = 0
        const val ICONS = 1
        const val HOME_SCREEN = 2
        const val BAR = 3
        const val WALLPAPER = 4
        const val FONT = 5
        const val MUSIC = 6
        const val PICK_FONT = 1
        const val PICK_WALLPAPER = 2
    }
}
