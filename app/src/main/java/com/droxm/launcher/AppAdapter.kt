package com.droxm.launcher

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.ConcurrentHashMap

class AppAdapter(private val context: Context) : BaseAdapter() {
    private val settings = Settings(context)
    private val theme = settings.iconTheme
    private val color = settings.iconColor
    private val iconSize = context.dp(settings.get(Settings.ICON))
    private val rendered = ConcurrentHashMap<String, Drawable>()
    private var items: List<AppEntry> = emptyList()

    private class Holder(val icon: ImageView, val label: TextView)

    fun clearIcons() = rendered.clear()

    /** Prepara los iconos en segundo plano para que deslizar la A-Z no trabe. */
    fun prepare(list: List<AppEntry>) = list.forEach { runCatching { icon(it) } }

    // Cada icono se dibuja una sola vez y queda en memoria.
    private fun icon(app: AppEntry): Drawable = rendered[app.key]
        ?: IconStyle.render(context, app.rawIcon(), theme, color, iconSize)
            .also { rendered[app.key] = it }

    fun submit(list: List<AppEntry>) {
        items = list
        notifyDataSetChanged()
    }

    override fun getCount() = items.size
    override fun getItem(position: Int) = items[position]
    override fun getItemId(position: Int) = position.toLong()

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = convertView ?: createRow()
        val holder = row.tag as Holder
        val app = items[position]
        holder.icon.setImageDrawable(icon(app))
        holder.label.text = app.label
        return row
    }

    private fun createRow(): View {
        val icon = ImageView(context)
        val label = TextView(context).apply {
            setTextColor(Color.WHITE)
            textSize = settings.get(Settings.TEXT).toFloat()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
        }
        return LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, context.dp(9), 0, context.dp(10))
            addView(icon, LinearLayout.LayoutParams(context.dp(settings.get(Settings.ICON)), context.dp(settings.get(Settings.ICON))))
            addView(label, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = context.dp(23) })
            tag = Holder(icon, label)
        }
    }
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
