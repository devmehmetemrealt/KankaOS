package com.kanka.os

import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ListView
import org.json.JSONArray

class NotesActivity : BaseActivity() {
    private var notes = JSONArray()
    private val titles = ArrayList<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = FrameLayout(this)
        val list = ListView(this)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, titles)
        list.adapter = adapter
        list.setOnItemClickListener { _, _, pos, _ -> edit(pos) }
        body.addView(list)
        body.addView(
            btn("＋ Yeni", C.ACCENT) { edit(-1) },
            FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.END).apply {
                setMargins(0, 0, dp(16), dp(16))
            }
        )
        load()
        screen("Notlar", body)
    }

    private fun prefs() = getSharedPreferences("kanka_notes", MODE_PRIVATE)

    private fun load() {
        notes = JSONArray(prefs().getString("notes", "[]"))
        titles.clear()
        for (i in 0 until notes.length()) {
            val first = notes.getString(i).lines().firstOrNull().orEmpty().take(40)
            titles.add(first.ifBlank { "(boş not)" })
        }
        adapter.notifyDataSetChanged()
    }

    private fun save() {
        prefs().edit().putString("notes", notes.toString()).apply()
        load()
    }

    private fun edit(index: Int) {
        val input = EditText(this).apply {
            minLines = 6
            gravity = Gravity.TOP
            setPadding(dp(20), dp(16), dp(20), dp(16))
            if (index >= 0) setText(notes.getString(index))
        }
        val b = AlertDialog.Builder(this)
            .setTitle(if (index >= 0) "Notu düzenle" else "Yeni not")
            .setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                val t = input.text.toString()
                if (index >= 0) notes.put(index, t) else if (t.isNotBlank()) notes.put(t)
                save()
            }
            .setNegativeButton("İptal", null)
        if (index >= 0) b.setNeutralButton("Sil") { _, _ -> notes.remove(index); save() }
        b.show()
    }
}
