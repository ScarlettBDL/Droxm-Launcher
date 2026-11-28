package com.droxm.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors

/** Cambia el icono de una sola app. */
class IconActivity : Activity() {
    private lateinit var key: String
    private val worker = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        key = intent.getStringExtra(EXTRA_KEY) ?: return finish()
        showMenu()
    }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    private fun showMenu() {
        setContentView(page("Cambiar icono").apply {
            addView(TextView(context).apply { text = intent.getStringExtra(EXTRA_NAME) })
            addView(button("Elegir una imagen") {
                val pick = Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*")
                startActivityForResult(pick, PICK_IMAGE)
            })
            addView(button("Elegir de un icon pack") { choosePack() })
            addView(button("Restaurar el automático") {
                IconStore.remove(this@IconActivity, key)
                finish()
            })
        })
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != PICK_IMAGE || resultCode != RESULT_OK || uri == null) return
        if (IconStore.saveImage(this, key, uri)) finish()
        else toast("No se pudo usar esa imagen")
    }

    private fun choosePack() {
        val packs = IconPack.installed(this)
        if (packs.isEmpty()) return toast("No encontré icon packs instalados")
        AlertDialog.Builder(this)
            .setTitle("Icon pack")
            .setItems(packs.map { it.second }.toTypedArray()) { _, which ->
                toast("Cargando…")
                worker.execute {
                    val pack = IconPack.load(this, packs[which].first)
                    runOnUiThread {
                        if (isDestroyed) return@runOnUiThread
                        if (pack == null) toast("Ese pack usa un formato que no pude leer")
                        else showGrid(pack)
                    }
                }
            }
            .show()
    }

    private fun showGrid(pack: IconPack) {
        // Si el pack tiene icono para esta app, aparece primero.
        val own = pack.iconFor(key)
        var shown = pack.names
        val adapter = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(position: Int) = shown[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val image = convertView as? ImageView ?: ImageView(this@IconActivity).apply {
                    layoutParams = AbsListView.LayoutParams(-1, dp(64))
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                }
                image.setImageDrawable(pack.drawable(shown[position]))
                image.contentDescription = shown[position]
                return image
            }
        }
        val grid = GridView(this).apply {
            numColumns = 4
            this.adapter = adapter
            setOnItemClickListener { _, _, position, _ ->
                val drawable = pack.drawable(shown[position])
                if (drawable != null && IconStore.saveDrawable(this@IconActivity, key, drawable)) finish()
                else toast("No se pudo usar ese icono")
            }
        }
        val search = EditText(this).apply {
            hint = "Buscar icono"
            isSingleLine = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val query = s.toString().trim().lowercase().replace(' ', '_')
                    shown = pack.names.filter { it.contains(query) }
                    adapter.notifyDataSetChanged()
                }
            })
        }
        setContentView(page("Elegir icono").apply {
            if (own != null) {
                addView(button("Usar el que el pack trae para esta app") {
                    if (IconStore.saveDrawable(this@IconActivity, key, own)) finish()
                })
            }
            addView(search)
            addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        })
    }

    private fun page(title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        fitsSystemWindows = true
        setPadding(dp(20), dp(20), dp(20), dp(16))
        addView(TextView(context).apply {
            text = title
            textSize = 22f
        })
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        const val EXTRA_KEY = "key"
        const val EXTRA_NAME = "name"
        private const val PICK_IMAGE = 1
    }
}
