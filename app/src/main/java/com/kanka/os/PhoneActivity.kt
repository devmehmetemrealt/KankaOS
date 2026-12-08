package com.kanka.os

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class PhoneActivity : BaseActivity() {
    private lateinit var disp: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(16))
        }
        disp = tv("", 36f).apply { gravity = Gravity.CENTER }
        body.addView(disp, lp(MATCH, 0, 1f))

        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").chunked(3).forEach { row ->
            val r = LinearLayout(this)
            row.forEach { k ->
                r.addView(btn(k) { disp.append(k) }, lp(0, dp(68), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            body.addView(r)
        }
        val last = LinearLayout(this)
        last.addView(btn("👤 Rehber") {
            startActivity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
        }, lp(0, dp(68), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        last.addView(btn("📞 Ara", Color.parseColor("#2E7D32")) {
            val n = disp.text.toString()
            if (n.isNotEmpty()) startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
        }, lp(0, dp(68), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        last.addView(btn("⌫") {
            val t = disp.text.toString()
            if (t.isNotEmpty()) disp.text = t.dropLast(1)
        }, lp(0, dp(68), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
        body.addView(last)
        screen("Telefon", body)
    }
}
