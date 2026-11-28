package com.droxm.launcher

import android.app.Activity
import android.content.pm.LauncherApps
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Collections

/** Ordenar favoritos arrastrando desde ≡. */
class FavoritesActivity : Activity() {
    private lateinit var appPrefs: AppPrefs
    private lateinit var rows: LinearLayout
    private val keys = ArrayList<String>() // orden de las filas visibles

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appPrefs = AppPrefs(this)
        val found = Apps.find(getSystemService(LauncherApps::class.java), appPrefs, appPrefs.favorites())
        val icons = IconStore(this)

        rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(12), dp(24))
            addView(TextView(context).apply {
                text = "Organizar favoritos"
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
            })
            addView(TextView(context).apply {
                text = if (found.isEmpty()) {
                    "Todavía no hay favoritos. Mantené apretada una app para agregarla."
                } else "Arrastrá desde ≡ para cambiar el orden."
                setPadding(0, dp(8), 0, dp(12))
            })
            addView(rows)
        }
        found.forEach { app ->
            keys.add(app.key)
            rows.addView(row(app, icons), LinearLayout.LayoutParams(-1, dp(64)))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
    }

    private fun row(app: AppEntry, icons: IconStore): View {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(ImageView(this).apply { setImageDrawable(icons.get(app)) },
            LinearLayout.LayoutParams(dp(40), dp(40)))
        row.addView(TextView(this).apply {
            text = app.label
            textSize = 16f
            maxLines = 1
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) })

        val handle = TextView(this).apply {
            text = "≡"
            textSize = 28f
            gravity = Gravity.CENTER
            contentDescription = "Mover ${app.label}"
        }
        var lastY = 0f
        handle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.parent.requestDisallowInterceptTouchEvent(true)
                    lastY = event.rawY
                    row.alpha = 0.7f
                    row.translationZ = dp(8).toFloat()
                }
                MotionEvent.ACTION_MOVE -> {
                    row.translationY += event.rawY - lastY
                    lastY = event.rawY
                    swap(row)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    row.alpha = 1f
                    row.translationY = 0f
                    row.translationZ = 0f
                    save()
                }
            }
            true
        }
        row.addView(handle, LinearLayout.LayoutParams(dp(64), -1))
        return row
    }

    // Al pasar media fila se intercambian. Se mueve la vecina para no cortar el gesto.
    private fun swap(row: View) {
        val index = rows.indexOfChild(row)
        val height = row.height
        val direction = when {
            row.translationY > height / 2 && index < rows.childCount - 1 -> 1
            row.translationY < -height / 2 && index > 0 -> -1
            else -> return
        }
        val other = rows.getChildAt(index + direction)
        rows.removeView(other)
        rows.addView(other, index)
        row.translationY -= (direction * height).toFloat()
        Collections.swap(keys, index, index + direction)
    }

    private fun save() {
        // Las favoritas que no se ven (ocultas o desinstaladas) quedan al final.
        val others = appPrefs.favorites().filter { it !in keys }
        val updated = keys + others
        if (updated != appPrefs.favorites()) appPrefs.saveFavorites(updated)
    }
}
