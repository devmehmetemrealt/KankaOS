package com.kanka.os

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONArray

class NotesActivity : BaseActivity() {

    private val notes = ArrayList<String>()
    private lateinit var listBox: LinearLayout
    private lateinit var editor: LinearLayout
    private lateinit var input: EditText
    private var editing = -1
    private var editorOpen = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        load()
        val frame = FrameLayout(this)

        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), dp(100))
        }
        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        sv.addView(listBox)
        frame.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))

        val fab = FrameLayout(this).apply {
            background = circleBg(C.ACCENT)
            addView(icon(R.drawable.ic_add), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
            setOnClickListener { openEditor(-1) }
            pressable(0.88f)
            elevation = dp(6).toFloat()
        }
        frame.addView(fab, FrameLayout.LayoutParams(dp(62), dp(62), Gravity.BOTTOM or Gravity.END).apply {
            setMargins(0, 0, dp(22), dp(22))
        })

        editor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.BG)
            setPadding(dp(16), dp(8), dp(16), dp(16))
            visibility = View.GONE
            isClickable = true
        }
        input = EditText(this).apply {
            setTextColor(Color.WHITE)
            setHintTextColor(C.MUTED)
            hint = "Notunu yaz…"
            textSize = 17f
            gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            background = round(C.CARD, 20)
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        editor.addView(input, lp(MATCH, 0, 1f))
        val buttons = LinearLayout(this)
        buttons.addView(btn("Sil", C.RED) { deleteCurrent() }, lp(0, dp(52), 1f).apply { rightMargin = dp(8) })
        buttons.addView(btn("Kaydet", C.ACCENT) { saveCurrent() }, lp(0, dp(52), 2f))
        editor.addView(buttons, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        frame.addView(editor, FrameLayout.LayoutParams(MATCH, MATCH))

        screen("Notlar", frame)
        render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editorOpen) closeEditor() else super.onBackPressed()
    }

    private fun prefs() = getSharedPreferences("kanka", Context.MODE_PRIVATE)

    private fun load() {
        notes.clear()
        val arr = JSONArray(prefs().getString("notes", "[]") ?: "[]")
        for (i in 0 until arr.length()) notes.add(arr.getString(i))
    }

    private fun save() {
        prefs().edit().putString("notes", JSONArray(notes).toString()).apply()
    }

    private fun render() {
        listBox.removeAllViews()
        if (notes.isEmpty()) {
            listBox.addView(tv("Henüz not yok.\nSağ alttaki + ile ilk notunu ekle.", 15f, C.MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(80), 0, 0)
            }, lp(MATCH, WRAP))
            return
        }
        notes.forEachIndexed { idx, n ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(C.CARD, 20)
                setPadding(dp(18), dp(16), dp(18), dp(16))
                setOnClickListener { openEditor(idx) }
                pressable(0.97f)
            }
            val lines = n.trim().lines()
            card.addView(tv(lines.firstOrNull() ?: "", 16.5f, Color.WHITE, true).apply { maxLines = 1 })
            if (lines.size > 1) {
                card.addView(tv(lines.drop(1).joinToString(" ").trim(), 13.5f, C.MUTED).apply {
                    maxLines = 2
                    setPadding(0, dp(6), 0, 0)
                })
            }
            listBox.addView(card, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
            card.popIn(50L * idx.coerceAtMost(10), 22)
        }
    }

    private fun openEditor(index: Int) {
        editing = index
        input.setText(if (index >= 0) notes[index] else "")
        input.setSelection(input.text.length)
        editorOpen = true
        editor.visibility = View.VISIBLE
        editor.alpha = 0f
        editor.translationY = dp(60).toFloat()
        editor.animate().alpha(1f).translationY(0f).setDuration(320)
            .setInterpolator(DecelerateInterpolator(2f)).start()
        input.requestFocus()
    }

    private fun closeEditor() {
        editorOpen = false
        val imm = getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        imm.hideSoftInputFromWindow(input.windowToken, 0)
        editor.animate().alpha(0f).translationY(dp(60).toFloat()).setDuration(220)
            .withEndAction { editor.visibility = View.GONE }.start()
    }

    private fun saveCurrent() {
        val t = input.text.toString().trim()
        if (t.isNotEmpty()) {
            if (editing >= 0) notes[editing] = t else notes.add(0, t)
            save()
        }
        closeEditor()
        render()
    }

    private fun deleteCurrent() {
        if (editing >= 0) {
            notes.removeAt(editing)
            save()
        }
        closeEditor()
        render()
    }
}
