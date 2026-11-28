package com.droxm.launcher

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

/** Lee un icon pack instalado (formato appfilter.xml, el que usan la mayoría). */
class IconPack private constructor(
    private val packageName: String,
    private val resources: Resources,
    private val byComponent: Map<String, String>
) {
    /** Nombres de los dibujos que el pack asigna a alguna app. */
    val names: List<String> = byComponent.values.distinct().sorted()

    fun iconFor(componentKey: String): Drawable? = byComponent[componentKey]?.let { drawable(it) }

    fun drawable(name: String): Drawable? = runCatching {
        var id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) id = resources.getIdentifier(name, "mipmap", packageName)
        if (id == 0) null else resources.getDrawable(id, null)
    }.getOrNull()

    companion object {
        private val ACTIONS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.gau.go.launcherex.theme"
        )

        /** Paquete y nombre de cada icon pack instalado. */
        fun installed(context: Context): List<Pair<String, String>> {
            val manager = context.packageManager
            return ACTIONS.flatMap { manager.queryIntentActivities(Intent(it), 0) }
                .distinctBy { it.activityInfo.packageName }
                .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
                .sortedBy { it.second.lowercase() }
        }

        fun load(context: Context, packageName: String): IconPack? = runCatching {
            val resources = context.packageManager.getResourcesForApplication(packageName)
            val map = HashMap<String, String>()
            val id = resources.getIdentifier("appfilter", "xml", packageName)
            if (id != 0) {
                val parser = resources.getXml(id)
                try {
                    read(parser, map)
                } finally {
                    parser.close()
                }
            } else {
                resources.assets.open("appfilter.xml").use { stream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(stream, null)
                    read(parser, map)
                }
            }
            if (map.isEmpty()) null else IconPack(packageName, resources, map)
        }.getOrNull()

        // <item component="ComponentInfo{paquete/clase}" drawable="nombre"/>
        private fun read(parser: XmlPullParser, map: HashMap<String, String>) {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    if (component != null && drawable != null && component.startsWith("ComponentInfo{")) {
                        val flat = component.removePrefix("ComponentInfo{").removeSuffix("}")
                        android.content.ComponentName.unflattenFromString(flat)?.let {
                            map[it.flattenToString()] = drawable
                        }
                    }
                }
                event = parser.next()
            }
        }
    }
}
