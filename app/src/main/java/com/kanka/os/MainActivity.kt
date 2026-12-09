package com.kanka.os

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.DecelerateInterpolator
import android.view.animation.LayoutAnimationController
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import java.util.Calendar
import kotlin.math.abs

class AppItem(val label: String, val pkg: String, val intent: Intent, val icon: android.graphics.drawable.Drawable)

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var scrim: View
    private lateinit var drawer: LinearLayout
    private lateinit var grid: GridView
    private lateinit var search: EditText
    private lateinit var eye: ImageView
    private lateinit var greeting: TextView
    private lateinit var battery: TextView
    private lateinit var chevron: ImageView
    private var bob: ObjectAnimator? = null

    private val adapter = DrawerAdapter()
    private var all = listOf<AppItem>()
    private var shown = listOf<AppItem>()
    private var showHidden = false

    private var progress = 0f
    private var anim: ValueAnimator? = null

    private var downX = 0f
    private var downY = 0f
    private var dragOriginY = 0f
    private var startProgress = 0f
    private var dragging = false
    private var tracker: VelocityTracker? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        C.load(this)
        if (!Prefs.setupDone(this)) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        root = FrameLayout(this)
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#33000000"), Color.parseColor("#99000000"))
        )
        home = buildHome()
        scrim = View(this).apply {
            setBackgroundColor(Color.BLACK)
            alpha = 0f
        }
        drawer = buildDrawer()
        root.addView(home, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(scrim, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)

        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> setProgress(progress) }
        setProgress(0f)

        for (i in 0 until home.childCount) {
            val child = home.getChildAt(i)
            if (child.layoutParams.height != 0) child.popIn(80L * i + 60, 30)
        }
        bob = ObjectAnimator.ofFloat(chevron, "translationY", 0f, -dp(7).toFloat()).apply {
            duration = 900
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
        loadApps()
    }

    override fun onResume() {
        super.onResume()
        if (!::root.isInitialized) return
        C.load(this)
        updateGreeting()
        updateBattery()
        loadApps()
    }

    override fun onStop() {
        super.onStop()
        if (!::root.isInitialized) return
        anim?.cancel()
        setProgress(0f)
        hideKeyboard()
    }

    override fun onDestroy() {
        bob?.cancel()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (::drawer.isInitialized && progress > 0f) animateTo(0f)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::drawer.isInitialized && progress > 0f) animateTo(0f)
    }

    // ---------------------------------------------------------------- ana ekran

    private fun buildHome(): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(56), dp(24), dp(22))
        }
        greeting = tv("", 15f, Color.argb(220, 255, 255, 255))
        col.addView(greeting, lp(MATCH, WRAP))
        col.addView(TextClock(this).apply {
            format24Hour = "HH:mm"
            format12Hour = "HH:mm"
            textSize = 78f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            includeFontPadding = false
        }, lp(MATCH, WRAP))
        col.addView(TextClock(this).apply {
            format24Hour = "d MMMM EEEE"
            format12Hour = "d MMMM EEEE"
            textSize = 17f
            setTextColor(Color.argb(230, 255, 255, 255))
        }, lp(MATCH, WRAP))
        battery = tv("", 13f, Color.argb(170, 255, 255, 255))
        col.addView(battery, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        col.addView(View(this), lp(MATCH, 0, 1f))

        val dock = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            background = round(Color.argb(64, 255, 255, 255), 30)
            setPadding(dp(6), dp(14), dp(6), dp(10))
        }
        Apps.builtIn.forEach { app ->
            val c = cell(tile(app.icon, app.c1, app.c2, 54, app.glyph), app.label, { v ->
                startActivity(
                    Intent(this, app.cls),
                    ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle()
                )
            }, null)
            dock.addView(c, lp(0, WRAP, 1f))
        }
        col.addView(dock, lp(MATCH, WRAP))

        chevron = icon(R.drawable.ic_chevron_up, Color.argb(200, 255, 255, 255))
        val hint = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, dp(12), 0, 0)
            setOnClickListener { openDrawer() }
        }
        hint.addView(chevron, lp(dp(26), dp(26)))
        hint.addView(tv("Tüm uygulamalar", 11.5f, Color.argb(170, 255, 255, 255)))
        col.addView(hint, lp(MATCH, WRAP))
        return col
    }

    private fun cell(iconView: View, title: String, click: (View) -> Unit, onLong: (() -> Unit)?): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(8), dp(2), dp(4))
            setOnClickListener { click(it) }
            if (onLong != null) setOnLongClickListener { onLong(); true }
        }
        c.addView(iconView, lp(dp(54), dp(54)))
        c.addView(tv(title, 11.5f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        }, lp(MATCH, WRAP))
        c.pressable(0.9f)
        return c
    }

    private fun updateGreeting() {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val g = when {
            h < 5 -> "İyi geceler"
            h < 12 -> "Günaydın"
            h < 18 -> "İyi günler"
            else -> "İyi akşamlar"
        }
        val n = Prefs.name(this)
        greeting.text = if (n.isBlank()) g else "$g, $n"
    }

    private fun updateBattery() {
        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        battery.text = if (lvl >= 0 && sc > 0) "Pil %" + (lvl * 100 / sc) else ""
    }

    // ---------------------------------------------------------------- çekmece

    private fun buildDrawer(): LinearLayout {
        val r = dp(28).toFloat()
        val d = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2101319"))
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(dp(14), dp(10), dp(14), dp(6))
            visibility = View.INVISIBLE
        }
        val handle = View(this).apply { background = round(Color.argb(90, 255, 255, 255), 3) }
        d.addView(handle, lp(dp(44), dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        })

        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(C.CARD2, 26)
            setPadding(dp(16), 0, dp(6), 0)
        }
        bar.addView(icon(R.drawable.ic_search, C.MUTED), lp(dp(20), dp(20)))
        search = EditText(this).apply {
            hint = "Uygulama ara"
            setHintTextColor(C.MUTED)
            setTextColor(Color.WHITE)
            textSize = 15f
            background = null
            isSingleLine = true
            setPadding(dp(10), dp(14), dp(10), dp(14))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { refresh() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        bar.addView(search, lp(0, WRAP, 1f))
        eye = icon(R.drawable.ic_eye, C.MUTED).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setOnClickListener {
                showHidden = !showHidden
                setColorFilter(if (showHidden) C.ACCENT else C.MUTED)
                refresh()
            }
            pressable(0.85f)
        }
        bar.addView(eye, lp(dp(42), dp(42)))
        d.addView(bar, lp(MATCH, WRAP))

        grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(6)
            clipToPadding = false
            setPadding(0, dp(14), 0, dp(10))
            isVerticalScrollBarEnabled = false
            selector = ColorDrawable(Color.TRANSPARENT)
            adapter = this@MainActivity.adapter
            layoutAnimation = makeLayoutAnimation()
        }
        d.addView(grid, lp(MATCH, 0, 1f))
        return d
    }

    private fun makeLayoutAnimation(): LayoutAnimationController {
        val set = AnimationSet(true).apply {
            addAnimation(AlphaAnimation(0f, 1f).apply { duration = 280 })
            addAnimation(TranslateAnimation(
                Animation.RELATIVE_TO_SELF, 0f, Animation.RELATIVE_TO_SELF, 0f,
                Animation.ABSOLUTE, dp(46).toFloat(), Animation.ABSOLUTE, 0f
            ).apply {
                duration = 380
                interpolator = DecelerateInterpolator(2f)
            })
            addAnimation(ScaleAnimation(
                0.8f, 1f, 0.8f, 1f,
                Animation.RELATIVE_TO_SELF, 0.5f, Animation.RELATIVE_TO_SELF, 0.5f
            ).apply { duration = 380 })
        }
        return LayoutAnimationController(set, 0.045f)
    }

    private fun hidden(): MutableSet<String> =
        (Prefs.raw(this).getStringSet("hidden", emptySet()) ?: emptySet()).toMutableSet()

    private fun loadApps() {
        val pm = packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        all = pm.queryIntentActivities(main, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map {
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(it.activityInfo.packageName, it.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                AppItem(it.loadLabel(pm).toString(), it.activityInfo.packageName, i, it.loadIcon(pm))
            }
            .sortedBy { it.label.lowercase() }
        refresh()
    }

    private fun refresh(animate: Boolean = false) {
        val h = hidden()
        val q = search.text.toString().trim().lowercase()
        shown = all.filter { (showHidden || it.pkg !in h) && (q.isEmpty() || it.label.lowercase().contains(q)) }
        if (animate) grid.scheduleLayoutAnimation()
        adapter.notifyDataSetChanged()
    }

    private fun launch(a: AppItem, v: View) {
        try {
            startActivity(a.intent, ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width, v.height).toBundle())
        } catch (e: Exception) {
            // uygulama açılamadı
        }
    }

    private fun options(a: AppItem) {
        val h = hidden()
        val isHidden = a.pkg in h
        AlertDialog.Builder(this)
            .setTitle(a.label)
            .setItems(arrayOf(if (isHidden) "Göster" else "Gizle", "Uygulama bilgisi", "Kaldır")) { _, which ->
                when (which) {
                    0 -> {
                        if (isHidden) h.remove(a.pkg) else h.add(a.pkg)
                        Prefs.raw(this).edit().putStringSet("hidden", h).apply()
                        refresh()
                    }
                    1 -> startActivity(
                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.parse("package:" + a.pkg))
                    )
                    2 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)))
                }
            }.show()
    }

    inner class DrawerAdapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val app = shown[position]
            val ic = ImageView(this@MainActivity).apply { setImageDrawable(app.icon) }
            return cell(ic, app.label, { v -> launch(app, v) }, { options(app) })
        }
    }

    // ---------------------------------------------------------------- sürükleme + animasyon

    private fun setProgress(p: Float) {
        progress = p.coerceIn(0f, 1f)
        val h = root.height.toFloat().coerceAtLeast(1f)
        drawer.visibility = if (progress <= 0.001f) View.INVISIBLE else View.VISIBLE
        drawer.translationY = (1f - progress) * h
        home.alpha = 1f - progress * 0.9f
        home.scaleX = 1f - 0.08f * progress
        home.scaleY = 1f - 0.08f * progress
        scrim.alpha = progress * 0.45f
    }

    private fun prepareOpen() {
        if (progress <= 0.001f) {
            search.setText("")
            showHidden = false
            eye.setColorFilter(C.MUTED)
            refresh(true)
            grid.setSelection(0)
        }
    }

    private fun openDrawer() {
        prepareOpen()
        animateTo(1f)
    }

    private fun animateTo(target: Float) {
        anim?.cancel()
        if (target > 0f) prepareOpen()
        val a = ValueAnimator.ofFloat(progress, target)
        a.duration = (abs(target - progress) * 420f).toLong().coerceIn(200L, 420L)
        a.interpolator = DecelerateInterpolator(1.7f)
        a.addUpdateListener { setProgress(it.animatedValue as Float) }
        if (target == 0f) {
            a.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (progress <= 0.001f) {
                        hideKeyboard()
                        search.setText("")
                    }
                }
            })
        }
        a.start()
        anim = a
    }

    private fun hideKeyboard() {
        val imm = getSystemService(InputMethodManager::class.java)
        imm.hideSoftInputFromWindow(root.windowToken, 0)
        search.clearFocus()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!::root.isInitialized) return super.dispatchTouchEvent(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                dragging = false
                anim?.cancel()
                startProgress = progress
                tracker?.recycle()
                tracker = VelocityTracker.obtain()
                tracker?.addMovement(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                tracker?.addMovement(ev)
                if (!dragging) {
                    val dy = ev.rawY - downY
                    val dx = ev.rawX - downX
                    val slop = ViewConfiguration.get(this).scaledTouchSlop
                    val up = dy < -slop && abs(dy) > abs(dx) * 1.2f && startProgress < 1f
                    val down = dy > slop && abs(dy) > abs(dx) * 1.2f && startProgress > 0f &&
                        (startProgress < 1f || !grid.canScrollVertically(-1))
                    if (up || down) {
                        dragging = true
                        dragOriginY = ev.rawY
                        if (startProgress <= 0.001f) prepareOpen()
                        val cancel = MotionEvent.obtain(ev)
                        cancel.action = MotionEvent.ACTION_CANCEL
                        super.dispatchTouchEvent(cancel)
                        cancel.recycle()
                    }
                }
                if (dragging) {
                    val h = root.height.toFloat().coerceAtLeast(1f)
                    setProgress(startProgress - (ev.rawY - dragOriginY) / h)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    tracker?.addMovement(ev)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    dragging = false
                    tracker?.recycle()
                    tracker = null
                    val target = when {
                        vy < -900f -> 1f
                        vy > 900f -> 0f
                        progress > 0.5f -> 1f
                        else -> 0f
                    }
                    animateTo(target)
                    return true
                }
                tracker?.recycle()
                tracker = null
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
