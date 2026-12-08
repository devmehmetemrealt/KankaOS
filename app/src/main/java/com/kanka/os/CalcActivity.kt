package com.kanka.os

import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.floor

class CalcActivity : BaseActivity() {
    private lateinit var disp: TextView
    private var expr = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(16))
        }
        disp = tv("0", 44f).apply { gravity = Gravity.END or Gravity.BOTTOM }
        body.addView(disp, lp(MATCH, 0, 1f))

        val rows = listOf(
            listOf("C", "⌫"),
            listOf("7", "8", "9", "÷"),
            listOf("4", "5", "6", "×"),
            listOf("1", "2", "3", "-"),
            listOf("0", ".", "=", "+"),
        )
        rows.forEach { row ->
            val r = LinearLayout(this)
            row.forEach { k ->
                val color = if (k == "=") C.ACCENT else C.CARD
                val weight = if (row.size == 2) 2f else 1f
                r.addView(btn(k, color) { press(k) }, lp(0, dp(68), weight).apply {
                    setMargins(dp(4), dp(4), dp(4), dp(4))
                })
            }
            body.addView(r)
        }
        screen("Hesap Makinesi", body)
    }

    private fun press(k: String) {
        when (k) {
            "C" -> expr = ""
            "⌫" -> expr = expr.dropLast(1)
            "=" -> try {
                expr = fmt(Parser(expr).parse())
            } catch (e: Exception) {
                expr = ""
                disp.text = "Hata"
                return
            }
            else -> expr += k
        }
        disp.text = expr.ifEmpty { "0" }
    }

    private fun fmt(v: Double): String =
        if (v == floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()

    private class Parser(val s: String) {
        var p = 0
        fun parse(): Double {
            val v = expr()
            if (p < s.length) throw IllegalStateException("x")
            return v
        }
        fun expr(): Double {
            var v = term()
            while (p < s.length) {
                when (s[p]) {
                    '+' -> { p++; v += term() }
                    '-' -> { p++; v -= term() }
                    else -> return v
                }
            }
            return v
        }
        fun term(): Double {
            var v = factor()
            while (p < s.length) {
                when (s[p]) {
                    '×' -> { p++; v *= factor() }
                    '÷' -> { p++; v /= factor() }
                    else -> return v
                }
            }
            return v
        }
        fun factor(): Double {
            if (p < s.length && s[p] == '-') { p++; return -factor() }
            val st = p
            while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++
            if (st == p) throw IllegalStateException("x")
            return s.substring(st, p).toDouble()
        }
    }
}
