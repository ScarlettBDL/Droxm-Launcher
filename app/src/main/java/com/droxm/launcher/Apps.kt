package com.droxm.launcher

import android.content.ComponentName
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import java.text.Collator
import java.text.Normalizer

class AppEntry(val info: LauncherActivityInfo, customName: String? = null) {
    val originalLabel: String = info.label.toString()
    val label: String = customName ?: originalLabel
    val key: String = info.componentName.flattenToString()
    val letter: Char = letterOf(label)

    // Para buscar sin importar mayúsculas ni acentos, por el nombre nuevo o el original.
    val searchNames: List<String> = listOf(Apps.simplify(label), Apps.simplify(originalLabel))

    // Sin insignias, conserva las capas del icono adaptativo.
    fun rawIcon(): Drawable = info.getIcon(0)

    private fun letterOf(text: String): Char {
        val first = text.trim().take(1)
        val upper = first.uppercase()
        if (upper == "Ñ") return 'Ñ'
        val plain = Normalizer.normalize(upper, Normalizer.Form.NFD).firstOrNull()
        return if (plain != null && plain in 'A'..'Z') plain else '#'
    }
}

object Apps {
    private val marks = Regex("\\p{Mn}+")

    fun simplify(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(marks, "").trim()

    /** Busca solo las apps pedidas: mucho más rápido que cargar todas. */
    fun find(service: LauncherApps, prefs: AppPrefs, keys: List<String>): List<AppEntry> {
        val hidden = prefs.hidden()
        return keys.filter { it !in hidden }.mapNotNull { key ->
            val component = ComponentName.unflattenFromString(key) ?: return@mapNotNull null
            runCatching {
                service.getActivityList(component.packageName, Process.myUserHandle())
                    .firstOrNull { it.componentName == component }
                    ?.let { AppEntry(it, prefs.customName(key)) }
            }.getOrNull()
        }
    }

    /** Todas las apps visibles, ordenadas por el nombre que se muestra. */
    fun load(service: LauncherApps, prefs: AppPrefs, ownPackage: String): List<AppEntry> {
        val collator = Collator.getInstance()
        val hidden = prefs.hidden()
        return service.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != ownPackage }
            .filter { it.componentName.flattenToString() !in hidden }
            .map { AppEntry(it, prefs.customName(it.componentName.flattenToString())) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
