package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var music: MusicCard
    private lateinit var settingsButton: View
    private var appliedSettings = ""
    private lateinit var launcherApps: LauncherApps
    private lateinit var adapter: AppAdapter
    private lateinit var list: ListView
    private lateinit var header: View
    private var showingSections = false
    private var previewing = false // mientras se arrastra se ve una sola letra
    private var sectionRows: List<Any> = emptyList()
    private var sectionGroups: Map<Char, List<AppEntry>> = emptyMap()
    private var sectionStarts: Map<Char, Int> = emptyMap()
    private lateinit var column: LinearLayout
    private lateinit var bar: AlphabetBar

    private var apps: List<AppEntry> = emptyList()
    private var current = AlphabetBar.FAVORITES
    private val worker = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("droxm", Context.MODE_PRIVATE) }

    // Recarga la lista al instalar, borrar o actualizar apps.
    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(name: String, user: UserHandle) = reload()
        override fun onPackageAdded(name: String, user: UserHandle) = reload()
        override fun onPackageChanged(name: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(names: Array<String>, user: UserHandle, replacing: Boolean) = reload()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        launcherApps = getSystemService(LauncherApps::class.java)
        settings = Settings(this)
        appliedSettings = settings.signature()
        setContentView(buildUi())
        drawBehindSystemBars()
        launcherApps.registerCallback(packageCallback, Handler(Looper.getMainLooper()))
        loadFavoritesFirst()
        reload()
    }

    // Al abrir, los favoritos aparecen sin esperar a que cargue el resto.
    private fun loadFavoritesFirst() {
        val saved = favorites()
        if (saved.isEmpty()) return
        worker.execute {
            val found = Apps.find(launcherApps, saved)
            adapter.prepare(found)
            runOnUiThread {
                if (isDestroyed || apps.isNotEmpty() || current != AlphabetBar.FAVORITES) return@runOnUiThread
                apps = found
                show(current)
            }
        }
    }

    // El fondo oscurecido llega también detrás de las barras del sistema.
    private fun drawBehindSystemBars() {
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
    }

    // Si cambiaron los ajustes, se reconstruye el inicio.
    override fun onResume() {
        super.onResume()
        if (settings.signature() != appliedSettings) recreate()
    }

    // La música solo se escucha mientras el inicio está visible.
    override fun onStart() {
        super.onStart()
        if (settings.showMusic) music.start()
    }

    override fun onStop() {
        music.stop()
        super.onStop()
    }

    private fun updateMusic() {
        val visible = settings.showMusic && music.hasMusic && current == AlphabetBar.FAVORITES
        music.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        launcherApps.unregisterCallback(packageCallback)
        worker.shutdown()
        super.onDestroy()
    }

    // Botón de inicio estando en el launcher: vuelve a favoritos.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(AlphabetBar.FAVORITES)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        show(AlphabetBar.FAVORITES)
    }

    private fun reload() {
        if (worker.isShutdown) return
        // En la primera carga se conservan los iconos de favoritos ya preparados.
        val changed = apps.size > 0 && bar.letters.size > 2
        worker.execute {
            if (changed) adapter.clearIcons() // una actualización puede cambiar el icono
            val loaded = Apps.load(launcherApps, packageName)
            // Los iconos del inicio quedan listos antes de mostrar la lista.
            adapter.prepare(homeApps(loaded))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                val present = loaded.map { it.letter }.distinct()
                    .sortedWith(compareBy { order(it) })
                bar.letters = listOf(AlphabetBar.FAVORITES) + present + AlphabetBar.ALL
                // En la lista completa se actualiza sin perder por dónde iba.
                if (showingSections) {
                    buildSections()
                    submitSections()
                } else {
                    show(current)
                }
                // Primero se muestra la lista; después se preparan los demás iconos.
                if (!worker.isShutdown) worker.execute { adapter.prepare(loaded) }
            }
        }
    }

    private fun order(c: Char): Float = when (c) {
        '#' -> 0f
        'Ñ' -> 'N'.code + 0.5f
        else -> c.code.toFloat()
    }

    // Se guardan como texto (una por línea) para respetar el orden en que se agregan.
    private fun favorites(): List<String> {
        prefs.getString("favorite_order", null)?.let { saved ->
            return saved.split('\n').filter { it.isNotEmpty() }
        }
        // Favoritos guardados por la versión anterior.
        return prefs.getStringSet("favorites", emptySet())?.toList() ?: emptyList()
    }

    // Sin favoritos guardados, el inicio muestra las primeras apps.
    private fun homeApps(source: List<AppEntry>): List<AppEntry> {
        val byKey = source.associateBy { it.key }
        return favorites().mapNotNull { byKey[it] }.ifEmpty { source.take(8) }
    }

    private fun show(letter: Char) {
        current = letter
        if (letter == AlphabetBar.FAVORITES) showHome() else showSection(letter)
        updateMusic()
    }

    private fun showHome() {
        showingSections = false
        previewing = false
        list.smoothScrollBy(0, 0) // frena el desplazamiento en curso
        header.visibility = View.VISIBLE
        settingsButton.visibility = View.GONE
        column.setPadding(dp(49), homeTop(), dp(48), 0)
        list.setPadding(0, 0, 0, 0)
        list.clipToPadding = true

        adapter.submit(homeApps(apps))
        list.setSelection(0)
    }

    // Al arrastrar se ve solo la letra elegida; ° muestra la lista completa.
    private fun showSection(letter: Char) {
        list.smoothScrollBy(0, 0)
        if (!showingSections) enterSections()
        if (letter == AlphabetBar.ALL) {
            submitSections()
        } else {
            val group = sectionGroups[letter] ?: return
            previewing = true
            settingsButton.visibility = View.GONE
            adapter.submit(listOf<Any>(letter) + group)
        }
        list.setSelectionFromTop(0, 0)
    }

    // Al soltar vuelven las demás letras, sin mover la elegida de su lugar.
    private fun releaseBar() {
        if (!previewing || !showingSections) return
        submitSections()
        list.setSelectionFromTop(sectionStarts[current] ?: 0, 0)
    }

    private fun enterSections() {
        // Las secciones empiezan a la misma altura que las apps del inicio.
        val margin = (list.layoutParams as LinearLayout.LayoutParams).topMargin
        val anchor = if (list.top > 0) list.top else homeTop()
        val start = (anchor - margin).coerceAtLeast(0)

        showingSections = true
        header.visibility = View.GONE
        music.visibility = View.GONE
        column.setPadding(dp(49), 0, dp(48), 0)
        // Arriba se puede seguir deslizando; abajo hay espacio para que la Z llegue a esa altura.
        list.clipToPadding = false
        list.setPadding(0, start, 0, (column.height - start - dp(120)).coerceAtLeast(0))
        buildSections()
    }

    private fun buildSections() {
        val rows = ArrayList<Any>()
        val starts = HashMap<Char, Int>()
        val groups = apps.groupBy { it.letter }
        groups.toSortedMap(compareBy { order(it) }).forEach { (letter, group) ->
            starts[letter] = rows.size
            rows.add(letter)
            rows.addAll(group)
        }
        sectionRows = rows
        sectionGroups = groups
        sectionStarts = starts
    }

    private fun submitSections() {
        previewing = false
        settingsButton.visibility = View.VISIBLE
        adapter.submit(sectionRows)
    }

    // El inicio arranca más abajo, proporcional a la pantalla.
    private fun homeTop(): Int = (resources.displayMetrics.heightPixels * 0.17f).toInt()

    private fun open(app: AppEntry) {
        try {
            launcherApps.startMainActivity(app.info.componentName, Process.myUserHandle(), null, null)
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo abrir ${app.label}", Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    private fun options(app: AppEntry) {
        val isFavorite = app.key in favorites()
        val choices = arrayOf(
            if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
            "Información de la app"
        )
        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(choices) { _, which ->
                if (which == 0) {
                    val updated = favorites().toMutableList()
                    if (isFavorite) updated.remove(app.key) else updated.add(app.key)
                    prefs.edit().putString("favorite_order", updated.joinToString("\n")).apply()
                    if (current == AlphabetBar.FAVORITES) show(current)
                } else {
                    launcherApps.startAppDetailsActivity(
                        app.info.componentName, Process.myUserHandle(), null, null
                    )
                }
            }
            .show()
    }

    private fun text(size: Float) = TextView(this).apply {
        setTextColor(Color.WHITE)
        textSize = size
    }

    private fun clock(size: Float, format12: String, format24: String) = TextClock(this).apply {
        setTextColor(Color.WHITE)
        textSize = size
        format12Hour = format12
        format24Hour = format24
        setShadowLayer(8f, 0f, 2f, 0x99000000.toInt())
    }

    private fun buildUi(): View {
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(clock(settings.get(Settings.CLOCK).toFloat(), "h:mm", "HH:mm"))
            if (settings.showDate) addView(clock(16f, "EEE, d MMM", "EEE, d MMM"))
        }

        adapter = AppAdapter(this)
        list = ListView(this).apply {
            adapter = this@MainActivity.adapter
            divider = null
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { parent, _, position, _ ->
                (parent.getItemAtPosition(position) as? AppEntry)?.let { open(it) }
            }
            setOnItemLongClickListener { parent, _, position, _ ->
                val app = parent.getItemAtPosition(position) as? AppEntry
                if (app != null) options(app)
                app != null
            }
        }

        // Aparece al final de la lista completa.
        settingsButton = text(16f).apply {
            text = "⚙  Configuración de Droxm"
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(64)
            setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
            setOnClickListener {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            }
        }
        val footer = FrameLayout(this).apply { addView(settingsButton) }
        list.addFooterView(footer, null, false)

        music = MusicCard(this).apply {
            visibility = View.GONE
            onAvailability = { updateMusic() }
        }

        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(dp(49), homeTop(), dp(48), 0)
            addView(header)
            addView(music, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(22)
                marginStart = -dp(3)
            })
            addView(list, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(11) })
        }

        bar = AlphabetBar(this).apply {
            onLetter = { show(it) }
            onRelease = { releaseBar() }
            onPullPastEnd = { list.setSelection(list.count - 1) }
        }

        return FrameLayout(this).apply {
            setBackgroundColor(Color.argb(settings.get(Settings.DIM) * 255 / 100, 0, 0, 0))
            addView(column, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(dp(220), -1, Gravity.END).apply {
                // Proporcional para que la A-Z quede baja, cerca del pulgar.
                topMargin = (resources.displayMetrics.heightPixels * 0.29f).toInt()
                bottomMargin = dp(40)
            })
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                    )
                }
                insets
            }
        }
    }
}
