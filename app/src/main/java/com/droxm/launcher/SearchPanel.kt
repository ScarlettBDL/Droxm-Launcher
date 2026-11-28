package com.droxm.launcher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.Toast

/** Buscador de apps instaladas, con acceso a la búsqueda de Play Store. */
class SearchPanel(
    context: Context,
    icons: IconStore,
    private val apps: () -> List<AppEntry>,
    private val onOpen: (AppEntry) -> Unit,
    onOptions: (AppEntry) -> Unit
) : LinearLayout(context) {
    private val adapter = AppAdapter(context, icons)
    private var results: List<AppEntry> = emptyList()

    private val input = EditText(context).apply {
        hint = "Buscar apps"
        setTextColor(Color.WHITE)
        setHintTextColor(0x99FFFFFF.toInt())
        textSize = 18f
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        background = GradientDrawable().apply {
            setColor(0x33FFFFFF)
            cornerRadius = context.dp(24).toFloat()
        }
        setPadding(context.dp(20), context.dp(12), context.dp(20), context.dp(12))
        Fonts.apply(this)
    }

    private val more = Button(context).apply {
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(0x33FFFFFF)
            cornerRadius = context.dp(24).toFloat()
        }
        Fonts.apply(this)
        setOnClickListener { searchStore() }
    }

    val isOpen get() = visibility == View.VISIBLE

    init {
        orientation = VERTICAL
        setBackgroundColor(0xE6000000.toInt())
        isClickable = true // que los toques no pasen al inicio
        visibility = View.GONE

        val content = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(context.dp(24), context.dp(20), context.dp(24), context.dp(8))
        }
        val list = ListView(context).apply {
            adapter = this@SearchPanel.adapter
            divider = null
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, _, position, _ -> onOpen(results[position]) }
            setOnItemLongClickListener { _, _, position, _ ->
                onOptions(results[position])
                true
            }
        }
        content.addView(input, LayoutParams(-1, -2))
        content.addView(list, LayoutParams(-1, 0, 1f).apply { topMargin = context.dp(8) })
        content.addView(more, LayoutParams(-1, context.dp(48)))
        addView(content, LayoutParams(-1, -1))

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = filter()
        })
        // Enter abre el primer resultado; si no hay, busca en la tienda.
        input.setOnEditorActionListener { _, _, _ ->
            val first = results.firstOrNull()
            if (first != null) onOpen(first)
            else if (input.text.isNotBlank()) searchStore()
            true
        }
    }

    fun open() {
        visibility = View.VISIBLE
        input.setText("")
        filter()
        input.requestFocus()
        input.post {
            keyboard().showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun close() {
        if (!isOpen) return
        keyboard().hideSoftInputFromWindow(windowToken, 0)
        input.clearFocus()
        visibility = View.GONE
    }

    fun refresh() {
        if (isOpen) filter()
    }

    private fun keyboard() = context.getSystemService(InputMethodManager::class.java)

    private fun filter() {
        val query = Apps.simplify(input.text.toString())
        // Sin texto no se muestra nada. Con una letra, solo palabras que empiecen con ella;
        // con más, también coincidencias en el medio (después de las del principio).
        results = if (query.isEmpty()) emptyList() else apps()
            .filter { app ->
                if (query.length == 1) app.searchNames.any { startsWord(it, query) }
                else app.searchNames.any { it.contains(query) }
            }
            .sortedBy { app -> if (app.searchNames.any { it.startsWith(query) }) 0 else 1 }
        adapter.submit(results)
        more.text = if (query.isEmpty()) "Más apps en Play Store"
        else "Más apps: buscar \"${input.text.toString().trim()}\""
    }

    private fun startsWord(name: String, query: String) =
        name.startsWith(query) || name.contains(" $query")

    private fun searchStore() {
        val query = Uri.encode(input.text.toString().trim())
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$query&c=apps"))
            .setPackage("com.android.vending")
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$query&c=apps"))
        try {
            context.startActivity(store)
        } catch (e: ActivityNotFoundException) {
            try {
                context.startActivity(web)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No hay una app para abrir Play Store", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
