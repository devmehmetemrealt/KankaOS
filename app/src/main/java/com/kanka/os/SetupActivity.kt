package com.kanka.os

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Samsung One UI tarzı ilk açılış kurulumu. */
class SetupActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var stepHost: FrameLayout
    private lateinit var dots: LinearLayout
    private lateinit var nextBtn: Button
    private lateinit var skipBtn: TextView
    private lateinit var glow: View
    private var current: View? = null
    private var step = -1
    private val total = 7

    private var termsOk = false
    private var nameInput: EditText? = null
    private var helloRunnable: Runnable? = null

    // adım içi durum görünümleri
    private val permRows = ArrayList<Pair<String, TextView>>()
    private var homeStatus: TextView? = null
    private var dialerStatus: TextView? = null
    private var rootResult: TextView? = null

    private val permList = arrayOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.READ_CALL_LOG
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        C.load(this)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = C.BG

        val root = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B0D12"), Color.parseColor("#141A2B"))
            )
        }
        glow = View(this)
        root.addView(glow, FrameLayout.LayoutParams(dp(560), dp(560)).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = -dp(220)
            rightMargin = -dp(200)
        })
        applyGlow()
        ObjectAnimator.ofFloat(glow, "translationY", 0f, dp(40).toFloat()).apply {
            duration = 4200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setPadding(dp(24), dp(12), dp(24), dp(16))
        }
        dots = LinearLayout(this).apply { gravity = Gravity.CENTER }
        for (i in 1..5) {
            val d = View(this).apply { background = round(Color.argb(70, 255, 255, 255), 4) }
            dots.addView(d, lp(dp(8), dp(8)).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        col.addView(dots, lp(MATCH, dp(24)))
        stepHost = FrameLayout(this)
        col.addView(stepHost, lp(MATCH, 0, 1f))
        skipBtn = tv("Şimdilik atla", 14f, C.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { show(step + 1) }
        }
        col.addView(skipBtn, lp(MATCH, WRAP))
        nextBtn = Button(this).apply {
            isAllCaps = false
            textSize = 17f
            setTextColor(Color.WHITE)
            stateListAnimator = null
            typeface = Typeface.DEFAULT_BOLD
            setOnClickListener { onNext() }
            pressable(0.96f)
        }
        col.addView(nextBtn, lp(MATCH, dp(56)))
        root.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(root)
        paintNext()
        show(0)
    }

    private fun applyGlow() {
        glow.background = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = dp(280).toFloat()
            colors = intArrayOf(Color.argb(110, Color.red(C.ACCENT), Color.green(C.ACCENT), Color.blue(C.ACCENT)), Color.TRANSPARENT)
            setGradientCenter(0.5f, 0.5f)
        }
    }

    private fun paintNext() {
        nextBtn.background = round(C.ACCENT, 28)
        applyGlow()
    }

    private fun setNextEnabled(on: Boolean) {
        nextBtn.isEnabled = on
        nextBtn.animate().alpha(if (on) 1f else 0.4f).setDuration(200).start()
    }

    private fun onNext() {
        when (step) {
            3 -> nameInput?.text?.toString()?.trim()?.let { Prefs.setName(this, it) }
            6 -> {
                Prefs.setSetupDone(this, true)
                startActivity(
                    Intent(this, MainActivity::class.java),
                    ActivityOptions.makeCustomAnimation(this, R.anim.open_enter, R.anim.open_exit).toBundle()
                )
                finish()
                return
            }
        }
        show(step + 1)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (step > 0) show(step - 1)
    }

    override fun onDestroy() {
        helloRunnable?.let { handler.removeCallbacks(it) }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshStatuses()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        refreshStatuses()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatuses()
    }

    // ------------------------------------------------------------ adım geçişi

    private fun show(i: Int) {
        if (i < 0 || i >= total) return
        helloRunnable?.let { handler.removeCallbacks(it) }
        val dir = if (i >= step) 1 else -1
        val old = current
        val v = build(i)
        stepHost.addView(v, FrameLayout.LayoutParams(MATCH, MATCH))
        v.alpha = 0f
        v.translationX = (dir * dp(56)).toFloat()
        v.animate().alpha(1f).translationX(0f).setDuration(340)
            .setInterpolator(DecelerateInterpolator(2f)).start()
        old?.animate()?.alpha(0f)?.translationX((-dir * dp(56)).toFloat())?.setDuration(220)
            ?.withEndAction { stepHost.removeView(old) }?.start()
        current = v
        step = i
        chrome()
        refreshStatuses()
    }

    private fun chrome() {
        val showDots = step in 1..5
        dots.animate().alpha(if (showDots) 1f else 0f).setDuration(200).start()
        for (k in 0 until dots.childCount) {
            val d = dots.getChildAt(k)
            val active = (k + 1) == step
            d.background = round(if (active) C.ACCENT else Color.argb(70, 255, 255, 255), 4)
            val target = if (active) dp(24) else dp(8)
            val from = d.layoutParams.width
            ValueAnimator.ofInt(from, target).apply {
                duration = 260
                addUpdateListener {
                    d.layoutParams.width = it.animatedValue as Int
                    d.requestLayout()
                }
                start()
            }
        }
        nextBtn.text = when (step) {
            0 -> "Başla"
            6 -> "Başlayalım"
            else -> "İleri"
        }
        skipBtn.visibility = if (step == 2 || step == 4 || step == 5) View.VISIBLE else View.GONE
        paintNext()
        setNextEnabled(if (step == 1) termsOk else true)
    }

    private fun build(i: Int): View = when (i) {
        0 -> welcome()
        1 -> terms()
        2 -> permissions()
        3 -> personalize()
        4 -> roles()
        5 -> rootStep()
        else -> done()
    }

    private fun page(title: String, subtitle: String, content: View?): LinearLayout {
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(18), dp(4), dp(8))
        }
        p.addView(tv(title, 30f, Color.WHITE, true), lp(MATCH, WRAP))
        p.addView(tv(subtitle, 15f, C.MUTED).apply { setLineSpacing(0f, 1.15f) }, lp(MATCH, WRAP).apply {
            topMargin = dp(10)
            bottomMargin = dp(20)
        })
        if (content != null) p.addView(content, lp(MATCH, 0, 1f))
        return p
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = round(Color.argb(150, 23, 26, 34), 22)
        setPadding(dp(18), dp(16), dp(18), dp(16))
    }

    // ------------------------------------------------------------ 0: karşılama

    private fun welcome(): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val hero = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#5B7CFF"), Color.parseColor("#2A2F8F"))
            ).apply { cornerRadius = dp(34).toFloat() }
            addView(icon(R.drawable.ic_launcher_fg), FrameLayout.LayoutParams(dp(120), dp(120), Gravity.CENTER))
        }
        c.addView(hero, lp(dp(104), dp(104)))
        hero.scaleX = 0f
        hero.scaleY = 0f
        hero.animate().scaleX(1f).scaleY(1f).setStartDelay(150).setDuration(700)
            .setInterpolator(OvershootInterpolator(1.6f)).start()

        val hello = tv("Merhaba", 44f, Color.WHITE).apply {
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        c.addView(hello, lp(MATCH, WRAP).apply { topMargin = dp(40) })
        val sub = tv("Kanka OS'a hoş geldin", 17f, C.MUTED).apply { gravity = Gravity.CENTER }
        c.addView(sub, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        val words = arrayOf("Merhaba", "Hello", "Hola", "Bonjour", "Hallo", "Ciao", "こんにちは", "مرحبا", "Привет")
        var k = 0
        val r = object : Runnable {
            override fun run() {
                hello.animate().alpha(0f).translationY(-dp(10).toFloat()).setDuration(260).withEndAction {
                    k = (k + 1) % words.size
                    hello.text = words[k]
                    hello.translationY = dp(10).toFloat()
                    hello.animate().alpha(1f).translationY(0f).setDuration(320).start()
                }.start()
                handler.postDelayed(this, 1900)
            }
        }
        helloRunnable = r
        handler.postDelayed(r, 1900)
        return c
    }

    // ------------------------------------------------------------ 1: şartlar

    private fun terms(): View {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val c = card()
        val txt = tv(
            "• Kanka OS bir ana ekran (launcher) uygulamasıdır; kendi telefon, not, hesap makinesi ve terminal uygulamalarını içerir.\n\n" +
                "• Telefon uygulaması rehberine ve arama geçmişine yalnızca cihaz üzerinde erişir, hiçbir veri sunucuya gönderilmez.\n\n" +
                "• Terminal root (su) ile komut çalıştırabilir. Yanlış komutlar cihazına zarar verebilir; sorumluluk sana aittir.\n\n" +
                "• Yazılım \"olduğu gibi\" sunulur, garanti verilmez.",
            14f, Color.argb(230, 255, 255, 255)
        ).apply { setLineSpacing(0f, 1.2f) }
        val sv = ScrollView(this)
        sv.addView(txt)
        c.addView(sv, lp(MATCH, WRAP))
        body.addView(c, lp(MATCH, 0, 1f))
        body.addView(toggleRow("Kullanım koşullarını okudum, kabul ediyorum") {
            termsOk = it
            setNextEnabled(it)
        }, lp(MATCH, WRAP).apply { topMargin = dp(14) })
        return page("Koşullar", "Devam etmeden önce kısaca göz at.", body)
    }

    private fun toggleRow(label: String, onChange: (Boolean) -> Unit): View {
        var on = termsOk
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(Color.argb(150, 23, 26, 34), 18)
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        val box = FrameLayout(this)
        val tick = icon(R.drawable.ic_check)
        box.addView(tick, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        fun paint(animate: Boolean) {
            box.background = if (on) circleBg(C.ACCENT) else GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), C.MUTED)
                setColor(Color.TRANSPARENT)
            }
            tick.animate().cancel()
            if (animate) {
                tick.scaleX = if (on) 0f else 1f
                tick.scaleY = tick.scaleX
                tick.animate().scaleX(if (on) 1f else 0f).scaleY(if (on) 1f else 0f).setDuration(260)
                    .setInterpolator(OvershootInterpolator(2.5f)).start()
            } else {
                tick.scaleX = if (on) 1f else 0f
                tick.scaleY = tick.scaleX
            }
        }
        paint(false)
        row.addView(box, lp(dp(28), dp(28)))
        row.addView(tv(label, 15f, Color.WHITE).apply { setPadding(dp(14), 0, 0, 0) }, lp(0, WRAP, 1f))
        row.setOnClickListener {
            on = !on
            paint(true)
            onChange(on)
        }
        row.pressable(0.98f)
        return row
    }

    // ------------------------------------------------------------ 2: izinler

    private fun permissions(): View {
        permRows.clear()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val items = listOf(
            Triple("Telefon", "Arama yapmak ve gelen aramaları yönetmek için", Manifest.permission.CALL_PHONE),
            Triple("Rehber", "Kişilerini listelemek ve aramak için", Manifest.permission.READ_CONTACTS),
            Triple("Arama geçmişi", "Son aramalarını göstermek için", Manifest.permission.READ_CALL_LOG)
        )
        val icons = intArrayOf(R.drawable.ic_phone, R.drawable.ic_user, R.drawable.ic_recent)
        val c1 = intArrayOf(Color.parseColor("#3DDC6B"), Color.parseColor("#5B7CFF"), Color.parseColor("#FF9F43"))
        val c2 = intArrayOf(Color.parseColor("#14A44D"), Color.parseColor("#2A2F8F"), Color.parseColor("#F2562B"))
        items.forEachIndexed { idx, it ->
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = round(Color.argb(150, 23, 26, 34), 20)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            row.addView(tile(icons[idx], c1[idx], c2[idx], 44), lp(dp(44), dp(44)))
            val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            tx.addView(tv(it.first, 16f, Color.WHITE, true))
            tx.addView(tv(it.second, 12.5f, C.MUTED))
            row.addView(tx, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
            val st = tv("", 13f, C.GREEN, true)
            row.addView(st)
            permRows.add(Pair(it.third, st))
            body.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(10) })
            row.popIn(100L * idx + 120, 20)
        }
        body.addView(btn("İzinleri ver", C.ACCENT) {
            requestPermissions(permList + arrayOf(Manifest.permission.POST_NOTIFICATIONS), 77)
        }, lp(MATCH, dp(52)).apply { topMargin = dp(6) })
        return page("İzinler", "Telefon uygulamasının çalışması için birkaç izne ihtiyacımız var.", body)
    }

    // ------------------------------------------------------------ 3: kişiselleştir

    private fun personalize(): View {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(tv("Adın", 13f, C.MUTED, true))
        nameInput = EditText(this).apply {
            hint = "Sana nasıl hitap edelim?"
            setHintTextColor(C.MUTED)
            setTextColor(Color.WHITE)
            textSize = 17f
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            background = round(Color.argb(150, 23, 26, 34), 18)
            setPadding(dp(18), dp(16), dp(18), dp(16))
            setText(Prefs.name(this@SetupActivity))
        }
        body.addView(nameInput, lp(MATCH, WRAP).apply { topMargin = dp(8) })

        body.addView(tv("Vurgu rengi", 13f, C.MUTED, true), lp(MATCH, WRAP).apply { topMargin = dp(28) })
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val circles = ArrayList<FrameLayout>()
        C.ACCENTS.forEachIndexed { idx, col ->
            val f = FrameLayout(this)
            f.addView(icon(R.drawable.ic_check), FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER))
            circles.add(f)
            row.addView(f, lp(0, dp(46), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        fun paintAll() {
            circles.forEachIndexed { idx, f ->
                val sel = C.ACCENTS[idx] == C.ACCENT
                f.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(C.ACCENTS[idx])
                    if (sel) setStroke(dp(3), Color.WHITE)
                }
                (f.getChildAt(0) as View).visibility = if (sel) View.VISIBLE else View.INVISIBLE
                f.animate().scaleX(if (sel) 1.15f else 1f).scaleY(if (sel) 1.15f else 1f).setDuration(220)
                    .setInterpolator(OvershootInterpolator(3f)).start()
            }
        }
        circles.forEachIndexed { idx, f ->
            f.setOnClickListener {
                Prefs.setAccent(this, C.ACCENTS[idx])
                paintAll()
                paintNext()
            }
        }
        paintAll()
        body.addView(row, lp(MATCH, WRAP).apply { topMargin = dp(12) })
        return page("Kişiselleştir", "İstediğin zaman Ayarlar'dan değiştirebilirsin.", body)
    }

    // ------------------------------------------------------------ 4: roller

    private fun roles(): View {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun roleCard(title: String, desc: String, iconRes: Int, c1: Int, c2: Int, role: String, code: Int): TextView {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = round(Color.argb(150, 23, 26, 34), 22)
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }
            val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            top.addView(tile(iconRes, c1, c2, 44), lp(dp(44), dp(44)))
            top.addView(tv(title, 16.5f, Color.WHITE, true), lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
            val st = tv("", 13f, C.GREEN, true)
            top.addView(st)
            row.addView(top, lp(MATCH, WRAP))
            row.addView(tv(desc, 13f, C.MUTED).apply { setLineSpacing(0f, 1.15f) }, lp(MATCH, WRAP).apply { topMargin = dp(10) })
            row.addView(btn("Varsayılan yap", C.ACCENT) { Roles.request(this, role, code) },
                lp(MATCH, dp(46)).apply { topMargin = dp(12) })
            body.addView(row, lp(MATCH, WRAP).apply { bottomMargin = dp(12) })
            return st
        }
        homeStatus = roleCard(
            "Ana ekran", "Ana ekran tuşuna basınca Kanka OS açılır.",
            R.drawable.ic_home, Color.parseColor("#5B7CFF"), Color.parseColor("#2A2F8F"),
            RoleManager.ROLE_HOME, Roles.REQ_HOME
        )
        dialerStatus = roleCard(
            "Telefon uygulaması", "Gelen ve giden aramalar tamamen Kanka OS'un kendi arama ekranıyla yönetilir. Atlarsan aramalar sistemin arama ekranında görünür.",
            R.drawable.ic_phone, Color.parseColor("#3DDC6B"), Color.parseColor("#14A44D"),
            RoleManager.ROLE_DIALER, Roles.REQ_DIALER
        )
        val sv = ScrollView(this)
        sv.addView(body)
        return page("Varsayılanlar", "Kanka OS'u gerçekten telefonun ana uygulaması yap.", sv)
    }

    // ------------------------------------------------------------ 5: root

    private fun rootStep(): View {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val c = card()
        c.addView(tv("Root durumu", 15f, Color.WHITE, true))
        rootResult = tv("Henüz denenmedi", 13.5f, C.MUTED).apply { setPadding(0, dp(8), 0, 0) }
        c.addView(rootResult)
        body.addView(c, lp(MATCH, WRAP))
        body.addView(btn("Root'u dene", C.ACCENT) {
            rootResult?.text = "Kontrol ediliyor… (Magisk izin penceresi çıkabilir)"
            rootResult?.setTextColor(C.MUTED)
            Thread {
                val out = Su.run("id").trim()
                runOnUiThread {
                    val ok = out.contains("uid=0")
                    rootResult?.text = if (ok) "Root erişimi var ✓\n$out" else "Root alınamadı\n$out"
                    rootResult?.setTextColor(if (ok) C.GREEN else C.RED)
                }
            }.start()
        }, lp(MATCH, dp(52)).apply { topMargin = dp(14) })
        return page("Root (isteğe bağlı)", "Terminal uygulaması root ile komut çalıştırabilir. İstemiyorsan atlayabilirsin.", body)
    }

    // ------------------------------------------------------------ 6: bitti

    private fun done(): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val circle = FrameLayout(this).apply {
            background = circleBg(C.ACCENT)
            addView(icon(R.drawable.ic_check), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        }
        c.addView(circle, lp(dp(104), dp(104)))
        circle.scaleX = 0f
        circle.scaleY = 0f
        circle.animate().scaleX(1f).scaleY(1f).setStartDelay(200).setDuration(800)
            .setInterpolator(OvershootInterpolator(2.2f)).start()
        val n = Prefs.name(this)
        c.addView(tv(if (n.isBlank()) "Hazırsın!" else "Hazırsın, $n!", 30f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
        }, lp(MATCH, WRAP).apply { topMargin = dp(32) })
        c.addView(tv("Kanka OS kullanıma hazır.", 16f, C.MUTED).apply { gravity = Gravity.CENTER },
            lp(MATCH, WRAP).apply { topMargin = dp(8) })
        return c
    }

    // ------------------------------------------------------------ durum yenileme

    private fun refreshStatuses() {
        for ((perm, tvw) in permRows) {
            val ok = checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
            tvw.text = if (ok) "Verildi ✓" else ""
        }
        homeStatus?.text = if (Roles.held(this, RoleManager.ROLE_HOME)) "Ayarlandı ✓" else ""
        dialerStatus?.text = if (Roles.held(this, RoleManager.ROLE_DIALER)) "Ayarlandı ✓" else ""
    }
}
