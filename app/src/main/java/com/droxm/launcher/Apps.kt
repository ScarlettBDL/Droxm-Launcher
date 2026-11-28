package com.droxm.launcher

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

    // Se carga recién cuando la app se muestra por primera vez.
    val icon: Drawable by lazy { info.getBadgedIcon(0) }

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
    fun load(service: LauncherApps, ownPackage: String): List<AppEntry> {
        val collator = Collator.getInstance()
        return service.getActivityList(null, Process.myUserHandle())
            .filter { it.componentName.packageName != ownPackage }
            .map { AppEntry(it) }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
    }
}
