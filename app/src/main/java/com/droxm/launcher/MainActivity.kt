package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.LauncherApps
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : Activity() {
    private lateinit var settings: Settings
    private lateinit var music: MusicCard
    private lateinit var settingsButton: View
    private var appliedSettings = ""
    private lateinit var appPrefs: AppPrefs
    private lateinit var icons: IconStore
    private lateinit var wallpaper: WallpaperLayer
    private lateinit var search: SearchPanel
    private lateinit var searchButton: View
    private var swipeX = 0f
    private var swipeY = 0f
    private var canSwipe = false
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
        appPrefs = AppPrefs(this)
        icons = IconStore(this)
        appliedSettings = settings.signature()
        setContentView(buildUi())
        drawBehindSystemBars()
        launcherApps.registerCallback(packageCallback, Handler(Looper.getMainLooper()))
        loadFavoritesFirst()
        reload()
    }

    // Al abrir, los favoritos aparecen sin esperar a que cargue el resto.
    private fun loadFavoritesFirst() {
        val saved = appPrefs.favorites()
        if (saved.isEmpty()) return
        worker.execute {
            val found = Apps.find(launcherApps, appPrefs, saved)
            icons.prepare(found)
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
        wallpaper.setPlaying(true)
    }

    override fun onStop() {
        music.stop()
        wallpaper.setPlaying(false)
        search.close()
        super.onStop()
    }

    private fun updateMusic() {
        val visible = settings.showMusic && music.hasMusic && current == AlphabetBar.FAVORITES
        music.visibility = if (visible) View.VISIBLE else View.GONE
    }

    override fun onDestroy() {
        launcherApps.unregisterCallback(packageCallback)
        worker.shutdown()
        wallpaper.release()
        super.onDestroy()
    }

    // Botón de inicio estando en el launcher: vuelve a favoritos.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        search.close()
        show(AlphabetBar.FAVORITES)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (search.isOpen) search.close() else show(AlphabetBar.FAVORITES)
    }

    private fun reload() {
        if (worker.isShutdown) return
        // En la primera carga se conservan los iconos de favoritos ya preparados.
        val changed = apps.size > 0 && bar.letters.size > 2
        worker.execute {
            if (changed) icons.clear() // una actualización puede cambiar el icono
            val loaded = Apps.load(launcherApps, appPrefs, packageName)
            // Los iconos del inicio quedan listos antes de mostrar la lista.
            icons.prepare(homeApps(loaded))
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                apps = loaded
                val present = loaded.map { it.letter }.distinct()
                    .sortedWith(compareBy { order(it) })
                bar.letters = listOf(AlphabetBar.FAVORITES) + present + AlphabetBar.ALL
                // En la lista completa se actualiza sin perder por dónde iba.
                search.refresh()
                if (showingSections) {
                    buildSections()
                    submitSections()
                } else {
                    show(current)
                }
                // Primero se muestra la lista; después se preparan los demás iconos.
                if (!worker.isShutdown) worker.execute { icons.prepare(loaded) }
            }
        }
    }

    private fun order(c: Char): Float = when (c) {
        '#' -> 0f
        'Ñ' -> 'N'.code + 0.5f
        else -> c.code.toFloat()
    }

    // Sin favoritos guardados, el inicio muestra las primeras apps.
    private fun homeApps(source: List<AppEntry>): List<AppEntry> {
        val byKey = source.associateBy { it.key }
        return appPrefs.favorites().mapNotNull { byKey[it] }.ifEmpty { source.take(8) }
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
        searchButton.visibility = View.VISIBLE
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
        searchButton.visibility = View.GONE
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
        search.close()
        try {
            launcherApps.startMainActivity(app.info.componentName, Process.myUserHandle(), null, null)
        } catch (e: Exception) {
            Toast.makeText(this, "No se pudo abrir ${app.label}", Toast.LENGTH_SHORT).show()
            reload()
        }
    }

    private fun options(app: AppEntry) {
        val isFavorite = app.key in appPrefs.favorites()
        val choices = ArrayList<Pair<String, () -> Unit>>()
        choices.add((if (isFavorite) "Quitar de favoritos" else "Agregar a favoritos") to {
            val updated = appPrefs.favorites().toMutableList()
            if (isFavorite) updated.remove(app.key) else updated.add(app.key)
            appPrefs.saveFavorites(updated)
            applyChanges()
        })
        if (isFavorite) choices.add("Organizar favoritos" to {
            startActivity(Intent(this, FavoritesActivity::class.java))
        })
        choices.add("Cambiar nombre" to { rename(app) })
        choices.add("Cambiar icono" to {
            startActivity(
                Intent(this, IconActivity::class.java)
                    .putExtra(IconActivity.EXTRA_KEY, app.key)
                    .putExtra(IconActivity.EXTRA_NAME, app.label)
            )
        })
        choices.add("Ocultar app" to {
            appPrefs.setHidden(app.key, true)
            Toast.makeText(this, "Podés mostrarla desde Configuración de Droxm", Toast.LENGTH_LONG).show()
            applyChanges()
        })
        choices.add("Información de la app" to {
            launcherApps.startAppDetailsActivity(
                app.info.componentName, Process.myUserHandle(), null, null
            )
        })
        AlertDialog.Builder(this)
            .setTitle(app.label)
            .setItems(choices.map { it.first }.toTypedArray()) { _, which -> choices[which].second() }
            .show()
    }

    private fun rename(app: AppEntry) {
        val field = EditText(this).apply {
            setText(app.label)
            hint = app.originalLabel
            isSingleLine = true
            selectAll()
        }
        AlertDialog.Builder(this)
            .setTitle("Cambiar nombre")
            .setView(field)
            .setPositiveButton("Guardar") { _, _ ->
                val name = field.text.toString()
                appPrefs.rename(app.key, if (name.trim() == app.originalLabel) "" else name)
                applyChanges()
            }
            .setNeutralButton("Original") { _, _ ->
                appPrefs.rename(app.key, "")
                applyChanges()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // Actualiza nombres, ocultas y favoritos sin reiniciar la pantalla.
    private fun applyChanges() {
        appliedSettings = settings.signature()
        reload()
    }

    // Deslizar hacia abajo en el inicio abre el buscador.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeX = event.x
                swipeY = event.y
                canSwipe = current == AlphabetBar.FAVORITES && !search.isOpen &&
                    event.x < window.decorView.width - dp(56) &&
                    // Se deja libre el borde superior para el panel del sistema.
                    event.y > dp(48) && !list.canScrollVertically(-1)
            }
            MotionEvent.ACTION_POINTER_DOWN -> canSwipe = false
            MotionEvent.ACTION_MOVE -> {
                val down = event.y - swipeY
                if (canSwipe && down > dp(90) && down > abs(event.x - swipeX) * 1.6f) {
                    canSwipe = false
                    // Cancela el toque en curso para que no abra ninguna app.
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    search.open()
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(event)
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
        Fonts.apply(this)
        setShadowLayer(8f, 0f, 2f, 0x99000000.toInt())
    }

    private fun buildUi(): View {
        header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(clock(settings.get(Settings.CLOCK).toFloat(), "h:mm", "HH:mm"))
            if (settings.showDate) addView(clock(16f, "EEE, d MMM", "EEE, d MMM"))
        }

        adapter = AppAdapter(this, icons)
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
            Fonts.apply(this)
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

        wallpaper = WallpaperLayer(this)
        val dim = View(this).apply {
            setBackgroundColor(Color.argb(settings.get(Settings.DIM) * 255 / 100, 0, 0, 0))
        }
        search = SearchPanel(this, icons, { apps }, { open(it) }, { options(it) })
        searchButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_search)
            contentDescription = "Buscar apps"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x66000000)
            }
            setOnClickListener { search.open() }
        }

        val content = FrameLayout(this).apply {
            addView(column, FrameLayout.LayoutParams(-1, -1))
            addView(bar, FrameLayout.LayoutParams(dp(220), -1, Gravity.END).apply {
                // Proporcional para que la A-Z quede baja, cerca del pulgar.
                topMargin = (resources.displayMetrics.heightPixels * 0.29f).toInt()
                bottomMargin = dp(40)
            })
            addView(searchButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.END or Gravity.BOTTOM).apply {
                marginEnd = dp(68)
                bottomMargin = dp(16)
            })
        }

        // El fondo ocupa toda la pantalla; solo el contenido respeta las barras.
        return FrameLayout(this).apply {
            addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
            addView(dim, FrameLayout.LayoutParams(-1, -1))
            addView(content, FrameLayout.LayoutParams(-1, -1))
            addView(search, FrameLayout.LayoutParams(-1, -1))
            setOnApplyWindowInsetsListener { _, insets ->
                var keyboard = 0
                val left: Int
                val top: Int
                val right: Int
                val bottom: Int
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars())
                    keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
                    left = bars.left
                    top = bars.top
                    right = bars.right
                    bottom = bars.bottom
                } else {
                    @Suppress("DEPRECATION")
                    run {
                        left = insets.systemWindowInsetLeft
                        top = insets.systemWindowInsetTop
                        right = insets.systemWindowInsetRight
                        bottom = insets.systemWindowInsetBottom
                    }
                }
                content.setPadding(left, top, right, bottom)
                // En el buscador, el botón queda arriba del teclado.
                search.setPadding(left, top, right, maxOf(bottom, keyboard))
                insets
            }
        }
    }
}
