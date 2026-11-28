package com.droxm.launcher

import android.content.ComponentName
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.os.Process
import java.text.Collator
import java.text.Normalizer

class AppEntry(val info: LauncherActivityInfo) {
    val label: String = info.label.toString()
    val key: String = info.componentName.flattenToString()
    val letter: Char = letterOf(label)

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
    /** Busca solo las apps pedidas: mucho más rápido que cargar todas. */
    fun find(service: LauncherApps, keys: List<String>): List<AppEntry> = keys.mapNotNull { key ->
        val component = ComponentName.unflattenFromString(key) ?: return@mapNotNull null
        runCatching {
            service.getActivityList(component.packageName, Process.myUserHandle())
                .firstOrNull { it.componentName == component }
                ?.let { AppEntry(it) }
        }.getOrNull()
    }

    fun load(service: LauncherApps, ownPackage: String): List<AppEntry> {
        val collator = Collator.getInstance()
        return service.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != ownPackage }
            .map { AppEntry(it) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
