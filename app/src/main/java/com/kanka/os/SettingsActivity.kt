package com.kanka.os

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

class SettingsActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        fun header(t: String) = col.addView(tv(t, 12f, C.MUTED), lp(MATCH, WRAP).apply { topMargin = dp(16) })
        fun row(t: String, f: () -> Unit) =
            col.addView(btn(t) { f() }, lp(MATCH, WRAP).apply { setMargins(0, dp(4), 0, dp(4)) })

        fun go(title: String, action: String) = row(title) {
            try { startActivity(Intent(action)) }
            catch (e: Exception) { Toast.makeText(this, "Açılamadı", Toast.LENGTH_SHORT).show() }
        }
        fun rootDo(title: String, cmd: String) = row(title) {
            AlertDialog.Builder(this).setTitle(title).setMessage("Emin misin?")
                .setPositiveButton("Evet") { _, _ -> Thread { Su.run(cmd) }.start() }
                .setNegativeButton("Hayır", null).show()
        }

        header("SİSTEM")
        go("📶 Wi‑Fi", Settings.ACTION_WIFI_SETTINGS)
        go("🔵 Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS)
        go("🖥 Ekran", Settings.ACTION_DISPLAY_SETTINGS)
        go("🔊 Ses", Settings.ACTION_SOUND_SETTINGS)
        go("🔋 Pil tasarrufu", Settings.ACTION_BATTERY_SAVER_SETTINGS)
        go("📦 Uygulamalar", Settings.ACTION_APPLICATION_SETTINGS)
        go("🏠 Varsayılan ana ekranı seç", Settings.ACTION_HOME_SETTINGS)
        go("⚙️ Tüm sistem ayarları", Settings.ACTION_SETTINGS)

        header("ROOT")
        row("🔑 Root durumunu kontrol et") {
            Thread {
                val r = Su.run("id").trim()
                runOnUiThread { Toast.makeText(this, r, Toast.LENGTH_LONG).show() }
            }.start()
        }
        rootDo("🔄 Yeniden başlat", "reboot")
        rootDo("🛠 Recovery'ye yeniden başlat", "reboot recovery")
        rootDo("⬇️ Download moduna yeniden başlat", "reboot download")

        screen("Ayarlar", ScrollView(this).apply { addView(col) })
    }
}
