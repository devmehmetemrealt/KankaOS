package com.kanka.os

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var count = 0
    private var homeSub: TextView? = null
    private var dialerSub: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(24))
        }

        section("KANKA OS")
        accentRow()
        homeSub = row(R.drawable.ic_home, Color.parseColor("#5B7CFF"), Color.parseColor("#2A2F8F"), "Varsayılan ana ekran", "") {
            Roles.request(this, RoleManager.ROLE_HOME, Roles.REQ_HOME)
        }
        dialerSub = row(R.drawable.ic_phone, Color.parseColor("#3DDC6B"), Color.parseColor("#14A44D"), "Varsayılan telefon uygulaması", "") {
            Roles.request(this, RoleManager.ROLE_DIALER, Roles.REQ_DIALER)
        }
        row(R.drawable.ic_eye, Color.parseColor("#8A9BB4"), Color.parseColor("#4B5A72"), "Gizli uygulamaları sıfırla", "Tüm gizlenen uygulamalar tekrar görünür") {
            Prefs.raw(this).edit().remove("hidden").apply()
            Toast.makeText(this, "Gizli uygulamalar sıfırlandı", Toast.LENGTH_SHORT).show()
        }
        row(R.drawable.ic_refresh, Color.parseColor("#FF9F43"), Color.parseColor("#F2562B"), "Kurulumu yeniden çalıştır", "Karşılama ekranını tekrar göster") {
            Prefs.setSetupDone(this, false)
            startActivity(Intent(this, SetupActivity::class.java))
        }

        section("SİSTEM")
        sys(R.drawable.ic_wifi, "#3B82F6", "Wi-Fi", Settings.ACTION_WIFI_SETTINGS)
        sys(R.drawable.ic_bluetooth, "#2563EB", "Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS)
        sys(R.drawable.ic_display, "#F59E0B", "Ekran", Settings.ACTION_DISPLAY_SETTINGS)
        sys(R.drawable.ic_speaker, "#EC4899", "Ses", Settings.ACTION_SOUND_SETTINGS)
        sys(R.drawable.ic_battery, "#10B981", "Pil", Intent.ACTION_POWER_USAGE_SUMMARY)
        sys(R.drawable.ic_apps, "#8B5CF6", "Uygulamalar", Settings.ACTION_APPLICATION_SETTINGS)
        sys(R.drawable.ic_settings, "#64748B", "Tüm Android ayarları", Settings.ACTION_SETTINGS)

        section("ROOT")
        row(R.drawable.ic_lock, Color.parseColor("#1D2A22"), Color.parseColor("#070B09"), "Root durumunu kontrol et", "su -c id") {
            Thread {
                val o = Su.run("id").trim()
                runOnUiThread { AlertDialog.Builder(this).setTitle("Root").setMessage(o).setPositiveButton("Tamam", null).show() }
            }.start()
        }
        row(R.drawable.ic_power, Color.parseColor("#F87171"), Color.parseColor("#B91C1C"), "Yeniden başlat", "Onay ister") { confirmRoot("Cihaz yeniden başlatılsın mı?", "reboot") }
        row(R.drawable.ic_power, Color.parseColor("#FB923C"), Color.parseColor("#C2410C"), "Kurtarma moduna yeniden başlat", "Onay ister") { confirmRoot("Recovery moduna geçilsin mi?", "reboot recovery") }

        section("HAKKINDA")
        row(R.drawable.ic_info, Color.parseColor("#4C6FFF"), Color.parseColor("#2A2F8F"), "Kanka OS", "Sürüm 0.2") {}

        val sv = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        sv.addView(box)
        screen("Ayarlar", sv)
        refreshRoles()
    }

    override fun onResume() {
        super.onResume()
        if (homeSub != null) refreshRoles()
    }

    private fun refreshRoles() {
        homeSub?.text = if (Roles.held(this, RoleManager.ROLE_HOME)) "Kanka OS şu an varsayılan ✓" else "Dokun ve Kanka OS'u seç"
        dialerSub?.text = if (Roles.held(this, RoleManager.ROLE_DIALER)) "Kanka OS şu an varsayılan ✓" else "Kendi arama ekranı için dokun"
    }

    private fun confirmRoot(msg: String, cmd: String) {
        AlertDialog.Builder(this).setMessage(msg)
            .setPositiveButton("Evet") { _, _ -> Thread { Su.run(cmd) }.start() }
            .setNegativeButton("İptal", null).show()
    }

    private fun section(t: String) {
        box.addView(tv(t, 12f, C.MUTED, true).apply { setPadding(dp(6), dp(18), 0, dp(8)) }, lp(MATCH, WRAP))
    }

    private fun sys(iconRes: Int, color: String, title: String, action: String) {
        val c = Color.parseColor(color)
        row(iconRes, c, c, title, "") {
            try {
                startActivity(Intent(action))
            } catch (e: Exception) {
                Toast.makeText(this, "Açılamadı", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Dönüş değeri: alt başlık TextView'ı (durum güncellemek için). */
    private fun row(iconRes: Int, c1: Int, c2: Int, title: String, sub: String, onClick: () -> Unit): TextView {
        val r = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(C.CARD, 20)
            setPadding(dp(14), dp(13), dp(14), dp(13))
            setOnClickListener { onClick() }
            pressable(0.98f)
        }
        r.addView(tile(iconRes, c1, c2, 42), lp(dp(42), dp(42)))
        val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(tv(title, 15.5f, Color.WHITE, true))
        val s = tv(sub, 12.5f, C.MUTED)
        if (sub.isEmpty() && (title.startsWith("Varsayılan"))) s.text = ""
        if (sub.isNotEmpty() || title.startsWith("Varsayılan")) tx.addView(s)
        r.addView(tx, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
        r.addView(icon(R.drawable.ic_chevron_right, C.MUTED), lp(dp(20), dp(20)))
        box.addView(r, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        r.popIn(30L * (count++).coerceAtMost(14), 18)
        return s
    }

    private fun accentRow() {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = round(C.CARD, 20)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(tile(R.drawable.ic_palette, Color.parseColor("#EC4899"), Color.parseColor("#8B5CF6"), 42), lp(dp(42), dp(42)))
        val tx = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(tv("Vurgu rengi", 15.5f, Color.WHITE, true))
        tx.addView(tv("Yeni açılan ekranlarda uygulanır", 12.5f, C.MUTED))
        top.addView(tx, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
        r.addView(top, lp(MATCH, WRAP))
        val dots = LinearLayout(this)
        val circles = ArrayList<FrameLayout>()
        C.ACCENTS.forEach { _ ->
            val f = FrameLayout(this)
            circles.add(f)
            dots.addView(f, lp(0, dp(40), 1f).apply { setMargins(dp(4), 0, dp(4), 0) })
        }
        fun paint() {
            circles.forEachIndexed { i, f ->
                val sel = C.ACCENTS[i] == C.ACCENT
                f.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(C.ACCENTS[i])
                    if (sel) setStroke(dp(3), Color.WHITE)
                }
                f.animate().scaleX(if (sel) 1.12f else 1f).scaleY(if (sel) 1.12f else 1f).setDuration(220)
                    .setInterpolator(OvershootInterpolator(3f)).start()
            }
        }
        circles.forEachIndexed { i, f ->
            f.setOnClickListener {
                Prefs.setAccent(this, C.ACCENTS[i])
                paint()
            }
        }
        paint()
        r.addView(dots, lp(MATCH, WRAP).apply { topMargin = dp(14) })
        box.addView(r, lp(MATCH, WRAP).apply { bottomMargin = dp(8) })
        r.popIn(0, 18)
    }
}
