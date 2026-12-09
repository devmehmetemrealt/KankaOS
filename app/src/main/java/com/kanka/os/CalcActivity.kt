package com.kanka.os

import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.math.BigDecimal
import java.math.RoundingMode

class CalcActivity : BaseActivity() {

    private var expr = ""
    private lateinit var disp: TextView
    private lateinit var hist: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(14), dp(14))
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM or Gravity.END
            setPadding(dp(10), 0, dp(10), dp(12))
        }
        hist = tv("", 17f, C.MUTED).apply { gravity = Gravity.END; maxLines = 1 }
        disp = tv("0", 56f, Color.WHITE).apply {
            gravity = Gravity.END
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(26, 64, 2, TypedValue.COMPLEX_UNIT_SP)
        }
        top.addView(hist, lp(MATCH, WRAP))
        top.addView(disp, lp(MATCH, dp(84)))
        body.addView(top, lp(MATCH, 0, 1.1f))

        val rows = arrayOf(
            arrayOf("C", "(", ")", "÷"),
            arrayOf("7", "8", "9", "×"),
            arrayOf("4", "5", "6", "-"),
            arrayOf("1", "2", "3", "+"),
            arrayOf("0", ".", "⌫", "=")
        )
        rows.forEachIndexed { ri, row ->
            val r = LinearLayout(this)
            row.forEach { k ->
                val isOp = k in arrayOf("÷", "×", "-", "+")
                val color = when {
                    k == "=" -> C.ACCENT
                    isOp -> Color.argb(255, Color.red(C.ACCENT) / 3 + 30, Color.green(C.ACCENT) / 3 + 30, Color.blue(C.ACCENT) / 3 + 30)
                    k == "C" -> C.RED
                    k == "(" || k == ")" || k == "⌫" -> C.CARD2
                    else -> C.CARD
                }
                val b = btn(k, color) { press(k) }.apply {
                    textSize = 24f
                    background = round(color, 26)
                    if (isOp) setTextColor(C.ACCENT)
                }
                r.addView(b, lp(0, MATCH, 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) })
            }
            body.addView(r, lp(MATCH, 0, 1f))
            r.popIn(40L * ri + 100, 30)
        }
        screen("Hesap Makinesi", body)
    }

    private fun press(k: String) {
        when (k) {
            "C" -> {
                expr = ""
                hist.text = ""
            }
            "⌫" -> if (expr.isNotEmpty()) expr = expr.dropLast(1)
            "=" -> {
                if (expr.isEmpty()) return
                try {
                    val res = fmt(Parser(expr).parse())
                    hist.text = expr
                    expr = res
                } catch (e: Exception) {
                    hist.text = expr
                    disp.text = "Hata"
                    expr = ""
                    return
                }
            }
            else -> expr += k
        }
        disp.text = if (expr.isEmpty()) "0" else expr
    }

    private fun fmt(v: Double): String {
        if (v.isNaN() || v.isInfinite()) throw ArithmeticException()
        val bd = BigDecimal(v).setScale(10, RoundingMode.HALF_UP).stripTrailingZeros()
        return bd.toPlainString()
    }

    private class Parser(val s: String) {
        var i = 0

        fun parse(): Double {
            val v = expr()
            if (i != s.length) throw IllegalArgumentException()
            return v
        }

        private fun expr(): Double {
            var v = term()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val t = term()
                v = if (op == '+') v + t else v - t
            }
            return v
        }

        private fun term(): Double {
            var v = factor()
            while (i < s.length && (s[i] == '×' || s[i] == '÷')) {
                val op = s[i++]
                val f = factor()
                v = if (op == '×') v * f else v / f
            }
            return v
        }

        private fun factor(): Double {
            if (i < s.length && s[i] == '-') {
                i++
                return -factor()
            }
            if (i < s.length && s[i] == '(') {
                i++
                val v = expr()
                if (i >= s.length || s[i] != ')') throw IllegalArgumentException()
                i++
                return v
            }
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (st == i) throw IllegalArgumentException()
            return s.substring(st, i).toDouble()
        }
    }
}
