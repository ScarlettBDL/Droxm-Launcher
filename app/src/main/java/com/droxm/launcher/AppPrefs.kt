package com.droxm.launcher

import android.content.Context

/** Lo que el usuario decide sobre sus apps: favoritos, nombres y ocultas. */
class AppPrefs(context: Context) {
    private val settings = Settings(context)
    private val prefs = settings.prefs

    // Una por línea para respetar el orden.
    fun favorites(): List<String> {
        prefs.getString("favorite_order", null)?.let { saved ->
            return saved.split('\n').filter { it.isNotEmpty() }
        }
        // Favoritos guardados por la primera versión.
        return prefs.getStringSet("favorites", emptySet())?.toList() ?: emptyList()
    }

    fun saveFavorites(keys: List<String>) {
        prefs.edit().putString("favorite_order", keys.joinToString("\n")).apply()
        settings.touch()
    }

    fun customName(key: String): String? = prefs.getString("name:$key", null)

    /** Un nombre vacío devuelve el original. */
    fun rename(key: String, name: String) {
        val editor = prefs.edit()
        if (name.isBlank()) editor.remove("name:$key") else editor.putString("name:$key", name.trim())
        editor.apply()
        settings.touch()
    }

    fun hidden(): Set<String> = HashSet(prefs.getStringSet("hidden", emptySet()) ?: emptySet())

    fun setHidden(key: String, hide: Boolean) {
        val updated = HashSet(hidden())
        if (hide) updated.add(key) else updated.remove(key)
        prefs.edit().putStringSet("hidden", updated).apply()
        settings.touch()
    }
}
