package com.kanka.os

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

const val MATCH = -1
const val WRAP = -2

object C {
    val BG = Color.parseColor("#0B0D12")
    val CARD = Color.parseColor("#171A22")
    val CARD2 = Color.parseColor("#222733")
    val TEXT = Color.WHITE
    val MUTED = Color.parseColor("#9AA3B2")
    val GREEN = Color.parseColor("#34C759")
    val RED = Color.parseColor("#FF453A")
    val ACCENTS = intArrayOf(
        Color.parseColor("#4C6FFF"), Color.parseColor("#8B5CF6"), Color.parseColor("#EC4899"),
        Color.parseColor("#F97316"), Color.parseColor("#10B981"), Color.parseColor("#06B6D4")
    )
    var ACCENT = ACCENTS[0]

    fun load(ctx: Context) {
        ACCENT = Prefs.accent(ctx)
    }
}

object Prefs {
    fun raw(c: Context) = c.getSharedPreferences("kanka", Context.MODE_PRIVATE)
    fun setupDone(c: Context) = raw(c).getBoolean("setup_done", false)
    fun setSetupDone(c: Context, v: Boolean) = raw(c).edit().putBoolean("setup_done", v).apply()
    fun name(c: Context): String = raw(c).getString("user_name", "") ?: ""
    fun setName(c: Context, v: String) = raw(c).edit().putString("user_name", v).apply()
    fun accent(c: Context): Int = raw(c).getInt("accent", C.ACCENTS[0])
    fun setAccent(c: Context, v: Int) {
        C.ACCENT = v
        raw(c).edit().putInt("accent", v).apply()
    }
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.round(color: Int, r: Int = 16): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(r).toFloat()
    }

fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

fun Context.tv(text: String, size: Float = 15f, color: Int = C.TEXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

fun Context.icon(res: Int, tint: Int = Color.WHITE): ImageView =
    ImageView(this).apply {
        setImageResource(res)
        setColorFilter(tint)
    }

/** Gradyanlı yuvarlak köşeli uygulama simgesi (içinde vektör glif). */
fun Context.tile(iconRes: Int, c1: Int, c2: Int, sizeDp: Int, glyph: Int = Color.WHITE): View {
    val f = FrameLayout(this)
    f.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
        cornerRadius = dp(sizeDp * 3 / 10).toFloat()
    }
    val pad = dp(sizeDp * 22 / 100)
    f.addView(
        ImageView(this).apply {
            setImageResource(iconRes)
            setColorFilter(glyph)
        },
        FrameLayout.LayoutParams(MATCH, MATCH).apply { setMargins(pad, pad, pad, pad) }
    )
    return f
}

/** Basınca küçülüp bırakınca yaylanan efekt. */
@SuppressLint("ClickableViewAccessibility")
fun View.pressable(scale: Float = 0.94f): View {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN ->
                v.animate().scaleX(scale).scaleY(scale).setDuration(90).setInterpolator(null).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(OvershootInterpolator(2.2f)).start()
        }
        false
    }
    return this
}

/** Aşağıdan yukarı kayarak ve büyüyerek belirme. */
fun View.popIn(delay: Long = 0, distance: Int = 24) {
    alpha = 0f
    translationY = distance * resources.displayMetrics.density
    scaleX = 0.94f
    scaleY = 0.94f
    animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
        .setStartDelay(delay).setDuration(380).setInterpolator(DecelerateInterpolator(2f)).start()
}

fun Context.btn(text: String, color: Int = C.CARD, onClick: () -> Unit): Button =
    Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 15f
        setTextColor(Color.WHITE)
        background = round(color, 16)
        stateListAnimator = null
        setOnClickListener { onClick() }
        pressable()
    }

fun Context.circleBg(color: Int): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

open class BaseActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        C.load(this)
        window.statusBarColor = C.BG
        window.navigationBarColor = C.BG
    }

    /** Üstte geri düğmesi + başlık olan standart ekran iskeleti. */
    fun screen(title: String, body: View, actions: View? = null) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.BG)
            fitsSystemWindows = true
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(6))
        }
        val back = FrameLayout(this).apply {
            background = circleBg(C.CARD)
            addView(
                icon(R.drawable.ic_back),
                FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
            )
            setOnClickListener { @Suppress("DEPRECATION") onBackPressed() }
            pressable(0.9f)
        }
        bar.addView(back, lp(dp(44), dp(44)))
        bar.addView(tv(title, 22f, C.TEXT, true).apply { setPadding(dp(14), 0, 0, 0) }, lp(0, WRAP, 1f))
        if (actions != null) bar.addView(actions)
        root.addView(bar, lp(MATCH, WRAP))
        root.addView(body, lp(MATCH, 0, 1f))
        setContentView(root)
        body.alpha = 0f
        body.translationY = dp(28).toFloat()
        body.animate().alpha(1f).translationY(0f).setDuration(360)
            .setInterpolator(DecelerateInterpolator(2f)).start()
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        overridePendingTransition(R.anim.close_enter, R.anim.close_exit)
    }
}
