package com.droxm.launcher

import android.content.Context

/** Ajustes de personalización guardados en el celu. */
class Settings(context: Context) {
    val prefs = context.getSharedPreferences("droxm", Context.MODE_PRIVATE)

    class Range(val key: String, val label: String, val min: Int, val max: Int, val default: Int, val unit: String)

    fun get(range: Range) = prefs.getInt(range.key, range.default).coerceIn(range.min, range.max)
    fun set(range: Range, value: Int) = prefs.edit().putInt(range.key, value).apply()

    var boldBar: Boolean
        get() = prefs.getBoolean("bar_bold", false)
        set(value) = prefs.edit().putBoolean("bar_bold", value).apply()

    var showDate: Boolean
        get() = prefs.getBoolean("show_date", true)
        set(value) = prefs.edit().putBoolean("show_date", value).apply()

    var showMusic: Boolean
        get() = prefs.getBoolean("show_music", true)
        set(value) = prefs.edit().putBoolean("show_music", value).apply()

    var iconColor: Int
        get() = prefs.getInt("icon_color", 0xFFF48FB1.toInt())
        set(value) = prefs.edit().putInt("icon_color", value).apply()

    var iconTheme: Int
        get() = prefs.getInt("icon_theme", 0)
        set(value) = prefs.edit().putInt("icon_theme", value).apply()

    var iconPack: String?
        get() = prefs.getString("icon_pack", null)
        set(value) = prefs.edit().putString("icon_pack", value).apply()

    var wallpaperType: Int
        get() = prefs.getInt("wallpaper_type", 0)
        set(value) = prefs.edit().putInt("wallpaper_type", value).apply()

    /** Marca un cambio en apps o archivos (nombres, iconos, fondo, fuente...). */
    fun touch() = prefs.edit().putInt("revision", prefs.getInt("revision", 0) + 1).apply()

    /** Cambia cuando se modifica algo que obliga a redibujar el inicio. */
    fun signature(): String =
        ALL.joinToString(",") { get(it).toString() } + ",$boldBar,$showDate,$showMusic,$iconTheme,$iconColor,$iconPack,${prefs.getInt("revision", 0)}"

    fun reset() {
        val editor = prefs.edit()
        ALL.forEach { editor.remove(it.key) }
        editor.remove("bar_bold").remove("show_date").remove("show_music").remove("icon_theme").remove("icon_color").apply()
    }

    companion object {
        val ICON = Range("icon_size", "Tamaño de iconos", 28, 56, 37, " dp")
        val TEXT = Range("text_size", "Tamaño de nombres", 12, 22, 16, " sp")
        val CLOCK = Range("clock_size", "Tamaño del reloj", 32, 72, 50, " sp")
        val BAR = Range("bar_size", "Tamaño de letras A-Z", 10, 18, 14, " dp")
        val DIM = Range("dim", "Oscurecer fondo", 0, 80, 0, " %")
        val ALL = listOf(ICON, TEXT, CLOCK, BAR, DIM)
    }
}
