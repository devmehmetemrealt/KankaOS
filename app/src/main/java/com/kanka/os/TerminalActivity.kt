package com.kanka.os

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class TerminalActivity : BaseActivity() {

    private lateinit var out: TextView
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var prompt: TextView
    private var cwd = "/"
    private val history = ArrayList<String>()
    private var hIdx = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(6), dp(14), dp(14))
        }
        scroll = ScrollView(this).apply {
            background = round(Color.parseColor("#06090A"), 18)
        }
        out = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 12.5f
            setTextColor(Color.parseColor("#C8F7D2"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextIsSelectable(true)
            text = "Kanka OS Terminal — komutlar root (su) ile çalışır.\n"
        }
        scroll.addView(out)
        body.addView(scroll, lp(MATCH, 0, 1f))

        val chips = LinearLayout(this)
        listOf("id", "ls", "df -h", "uptime", "getprop ro.product.model", "clear").forEach { c ->
            chips.addView(btn(c, C.CARD2) { run(c) }.apply {
                textSize = 12f
                typeface = Typeface.MONOSPACE
                setPadding(dp(12), 0, dp(12), 0)
            }, lp(WRAP, dp(38)).apply { setMargins(0, dp(10), dp(8), 0) })
        }
        val hs = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        hs.addView(chips)
        body.addView(hs, lp(MATCH, WRAP))

        val row = LinearLayout(this).apply {
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = round(C.CARD, 18)
            setPadding(dp(14), 0, dp(6), 0)
        }
        prompt = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 14f
            setTextColor(Color.parseColor("#4ADE80"))
        }
        row.addView(prompt)
        input = EditText(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(C.MUTED)
            hint = "komut"
            background = null
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(dp(8), dp(14), dp(8), dp(14))
            setOnEditorActionListener { _, _, _ ->
                run(text.toString())
                true
            }
        }
        row.addView(input, lp(0, WRAP, 1f))
        row.addView(btn("↑", C.CARD2) { histMove(-1) }, lp(dp(44), dp(40)).apply { rightMargin = dp(4) })
        row.addView(btn("↓", C.CARD2) { histMove(1) }, lp(dp(44), dp(40)))
        body.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(10) })
        updatePrompt()
        screen("Terminal", body)
    }

    private fun updatePrompt() {
        prompt.text = "$cwd # "
    }

    private fun histMove(d: Int) {
        if (history.isEmpty()) return
        hIdx = (hIdx + d).coerceIn(0, history.size)
        input.setText(if (hIdx < history.size) history[hIdx] else "")
        input.setSelection(input.text.length)
    }

    private fun append(s: String) {
        out.append(s)
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun q(s: String) = "'" + s.replace("'", "'\\''") + "'"

    private fun run(raw: String) {
        val cmd = raw.trim()
        input.setText("")
        if (cmd.isEmpty()) return
        history.add(cmd)
        hIdx = history.size
        append("$cwd # $cmd\n")
        if (cmd == "clear") {
            out.text = ""
            return
        }
        Thread {
            if (cmd == "cd" || cmd.startsWith("cd ")) {
                val arg = cmd.removePrefix("cd").trim().ifEmpty { "/" }
                val r = Su.run("cd ${q(cwd)} && cd $arg && pwd").trim()
                runOnUiThread {
                    if (r.startsWith("/")) {
                        cwd = r.lines().last()
                        updatePrompt()
                    } else append(r + "\n")
                }
            } else {
                val r = Su.run("cd ${q(cwd)} && $cmd")
                runOnUiThread { append(if (r.endsWith("\n")) r else r + "\n") }
            }
        }.start()
    }
}
