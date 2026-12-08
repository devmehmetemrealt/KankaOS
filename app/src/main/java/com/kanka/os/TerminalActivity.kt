package com.kanka.os

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class TerminalActivity : BaseActivity() {
    private lateinit var out: TextView
    private lateinit var sv: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(12), dp(12))
        }
        out = tv("# Kanka Terminal (root)\n", 13f, Color.parseColor("#9DFFB0")).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        sv = ScrollView(this)
        sv.addView(out)
        body.addView(sv, lp(MATCH, 0, 1f))

        val input = EditText(this).apply {
            hint = "komut yaz, Enter"
            setHintTextColor(C.MUTED)
            setTextColor(C.TEXT)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            background = round(C.CARD, 12)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        input.setOnEditorActionListener { _, _, _ -> exec(input); true }
        body.addView(input, lp(MATCH, WRAP))
        screen("Terminal", body)
    }

    private fun exec(input: EditText) {
        val cmd = input.text.toString().trim()
        if (cmd.isEmpty()) return
        input.setText("")
        out.append("# $cmd\n")
        Thread {
            val r = Su.run(cmd)
            runOnUiThread {
                out.append(r + "\n")
                sv.post { sv.fullScroll(View.FOCUS_DOWN) }
            }
        }.start()
    }
}
