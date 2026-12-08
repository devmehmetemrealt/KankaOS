package com.kanka.os

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView

data class AppItem(val label: String, val pkg: String, val intent: Intent, val icon: Drawable)

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private val adapter = DrawerAdapter()
    private var all = listOf<AppItem>()
    private var shown = listOf<AppItem>()
    private var showHidden = false
    private var downY = 0f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("kanka", MODE_PRIVATE)
        if (!prefs.contains("hidden")) {
            prefs.edit().putStringSet("hidden", Apps.DEFAULT_HIDDEN.toSet()).apply()
        }
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.argb(90, 0, 0, 0))
        root.fitsSystemWindows = true
        root.addView(buildHome(), FrameLayout.LayoutParams(MATCH, MATCH))
        drawer = buildDrawer()
        drawer.visibility = View.GONE
        root.addView(drawer, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        loadApps()
        refresh()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        closeDrawer()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer()
    }

    // Ana ekranda yukarı kaydırınca uygulama çekmecesi açılır.
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) downY = ev.rawY
        if (ev.action == MotionEvent.ACTION_UP &&
            drawer.visibility != View.VISIBLE && downY - ev.rawY > dp(120)
        ) openDrawer()
        return super.dispatchTouchEvent(ev)
    }

    private fun buildHome(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(40), dp(20), dp(20))
        }
        col.addView(TextClock(this).apply {
            format24Hour = "HH:mm"; format12Hour = "HH:mm"
            textSize = 72f; setTextColor(Color.WHITE)
        })
        col.addView(TextClock(this).apply {
            format24Hour = "d MMMM EEEE"; format12Hour = "d MMMM EEEE"
            textSize = 16f; setTextColor(C.MUTED)
        })
        col.addView(View(this), lp(MATCH, 0, 1f))
        col.addView(tv("KANKA UYGULAMALARI", 12f, C.MUTED))
        Apps.builtIn.chunked(4).forEach { rowApps ->
            val r = LinearLayout(this)
            rowApps.forEach { app ->
                r.addView(
                    cell(emojiIcon(app.emoji), app.label, {
                        startActivity(Intent(this@MainActivity, app.cls))
                    }, null),
                    lp(0, WRAP, 1f)
                )
            }
            repeat(4 - rowApps.size) { r.addView(View(this), lp(0, 1, 1f)) }
            col.addView(r)
        }
        col.addView(
            btn("Tüm uygulamalar  ⌃") { openDrawer() },
            lp(MATCH, WRAP).apply { topMargin = dp(16) }
        )
        return col
    }

    private fun buildDrawer(): LinearLayout {
        val d = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F00F1115"))
            setPadding(dp(12), dp(8), dp(12), dp(8))
        }
        search = EditText(this).apply {
            hint = "Uygulama ara…"
            setHintTextColor(C.MUTED)
            setTextColor(C.TEXT)
            isSingleLine = true
            background = round(C.CARD, 14)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { refresh() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(search, lp(0, WRAP, 1f))
        top.addView(btn("👁") { showHidden = !showHidden; refresh() }, lp(WRAP, WRAP))
        d.addView(top)
        val grid = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dp(8)
            adapter = this@MainActivity.adapter
            selector = round(Color.TRANSPARENT, 0)
        }
        d.addView(grid, lp(MATCH, 0, 1f).apply { topMargin = dp(8) })
        return d
    }

    private fun loadApps() {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        all = pm.queryIntentActivities(q, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { ri ->
                AppItem(
                    ri.loadLabel(pm).toString(),
                    ri.activityInfo.packageName,
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(ri.activityInfo.packageName, ri.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    ri.loadIcon(pm)
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    private fun hidden(): Set<String> = prefs.getStringSet("hidden", emptySet()) ?: emptySet()

    private fun refresh() {
        val h = hidden()
        val q = search.text.toString()
        shown = all.filter { (showHidden || it.pkg !in h) && it.label.contains(q, ignoreCase = true) }
        adapter.notifyDataSetChanged()
    }

    private fun openDrawer() {
        search.setText("")
        drawer.visibility = View.VISIBLE
        refresh()
    }

    private fun closeDrawer() {
        if (!::drawer.isInitialized || drawer.visibility != View.VISIBLE) return
        drawer.visibility = View.GONE
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun launch(a: AppItem) {
        try { startActivity(a.intent) } catch (_: Exception) {}
        closeDrawer()
    }

    private fun options(a: AppItem) {
        val isHidden = a.pkg in hidden()
        val items = arrayOf(if (isHidden) "Göster" else "Gizle", "Uygulama bilgisi", "Kaldır")
        AlertDialog.Builder(this).setTitle(a.label).setItems(items) { _, which ->
            when (which) {
                0 -> {
                    val h = hidden().toMutableSet()
                    if (isHidden) h.remove(a.pkg) else h.add(a.pkg)
                    prefs.edit().putStringSet("hidden", h).apply()
                    refresh()
                }
                1 -> startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                )
                2 -> startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
            }
        }.show()
    }

    private fun emojiIcon(emoji: String): View = TextView(this).apply {
        text = emoji
        textSize = 28f
        gravity = Gravity.CENTER
        background = round(C.CARD, 16)
    }

    private fun cell(icon: View, title: String, click: () -> Unit, onLong: (() -> Unit)?): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(4), dp(10), dp(4), dp(10))
            isClickable = true
            setOnClickListener { click() }
            if (onLong != null) setOnLongClickListener { onLong(); true }
        }
        c.addView(icon, lp(dp(56), dp(56)))
        c.addView(tv(title, 12f).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
        }, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        return c
    }

    inner class DrawerAdapter : BaseAdapter() {
        override fun getCount() = shown.size
        override fun getItem(position: Int) = shown[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val a = shown[position]
            val img = ImageView(this@MainActivity).apply { setImageDrawable(a.icon) }
            return cell(img, a.label, { launch(a) }, { options(a) })
        }
    }
}
