package com.kanka.os

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

const val MATCH = -1
const val WRAP = -2

object C {
    val BG = Color.parseColor("#0F1115")
    val CARD = Color.parseColor("#1B1F27")
    val ACCENT = Color.parseColor("#4C6FFF")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9AA3B2")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.round(color: Int, r: Int = 16): GradientDrawable =
    GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

fun Context.tv(text: String, size: Float = 16f, color: Int = C.TEXT): TextView =
    TextView(this).apply { this.text = text; textSize = size; setTextColor(color) }

fun Context.btn(text: String, color: Int = C.CARD, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(C.TEXT)
        background = round(color, 14)
        setOnClickListener { onClick() }
    }

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

/** Tüm Kanka uygulamalarının ortak iskeleti: koyu tema + üst çubuk + geri tuşu. */
open class BaseActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = C.BG
        window.navigationBarColor = C.BG
    }

    fun screen(title: String, body: View) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.BG)
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(8), dp(16), dp(8))
        }
        bar.addView(btn("←", C.BG) { finish() })
        bar.addView(tv(title, 20f))
        root.addView(bar)
        root.addView(body, lp(MATCH, 0, 1f))
        setContentView(root)
    }
}
