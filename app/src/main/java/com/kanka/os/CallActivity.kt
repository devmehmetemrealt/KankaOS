package com.kanka.os

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Kanka OS'un kendi arama ekranı (gelen / giden / görüşme). */
class CallActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var avatar: FrameLayout
    private lateinit var letter: TextView
    private lateinit var nameTv: TextView
    private lateinit var numTv: TextView
    private lateinit var stateTv: TextView
    private lateinit var ringingBox: LinearLayout
    private lateinit var activeBox: LinearLayout
    private lateinit var muteBtn: FrameLayout
    private lateinit var speakerBtn: FrameLayout
    private lateinit var holdBtn: FrameLayout
    private var ending = false
    private var shownNumber: String? = null

    private val tick = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        C.load(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.parseColor("#0B0D12")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#1B2340"), Color.parseColor("#0B0D12"))
            )
            fitsSystemWindows = true
            setPadding(dp(24), dp(48), dp(24), dp(32))
        }
        avatar = FrameLayout(this)
        letter = tv("?", 44f, Color.WHITE, true).apply { gravity = Gravity.CENTER }
        avatar.addView(letter, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(avatar, lp(dp(120), dp(120)))
        nameTv = tv("", 30f, Color.WHITE, true).apply { gravity = Gravity.CENTER; maxLines = 2 }
        root.addView(nameTv, lp(MATCH, WRAP).apply { topMargin = dp(28) })
        numTv = tv("", 15f, C.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(numTv, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        stateTv = tv("", 17f, Color.argb(220, 255, 255, 255)).apply { gravity = Gravity.CENTER }
        root.addView(stateTv, lp(MATCH, WRAP).apply { topMargin = dp(18) })
        root.addView(View(this), lp(MATCH, 0, 1f))

        // gelen arama: reddet / cevapla
        ringingBox = LinearLayout(this).apply { gravity = Gravity.CENTER }
        ringingBox.addView(
            action(R.drawable.ic_call_end, "Reddet", C.RED) { CallManager.primary()?.reject(false, null) },
            lp(0, WRAP, 1f)
        )
        ringingBox.addView(
            action(R.drawable.ic_phone, "Cevapla", C.GREEN) { CallManager.primary()?.answer(VideoProfile.STATE_AUDIO_ONLY) },
            lp(0, WRAP, 1f)
        )
        root.addView(ringingBox, lp(MATCH, WRAP))

        // görüşme: sessiz / hoparlör / beklet + bitir
        activeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val toggles = LinearLayout(this).apply { gravity = Gravity.CENTER }
        muteBtn = circle(R.drawable.ic_mic, C.CARD2)
        speakerBtn = circle(R.drawable.ic_speaker, C.CARD2)
        holdBtn = circle(R.drawable.ic_pause, C.CARD2)
        muteBtn.setOnClickListener {
            val muted = CallManager.service?.callAudioState?.isMuted ?: false
            CallManager.service?.setMuted(!muted)
            render()
        }
        speakerBtn.setOnClickListener {
            val route = CallManager.service?.callAudioState?.route ?: CallAudioState.ROUTE_EARPIECE
            CallManager.service?.setAudioRoute(
                if (route == CallAudioState.ROUTE_SPEAKER) CallAudioState.ROUTE_EARPIECE else CallAudioState.ROUTE_SPEAKER
            )
            render()
        }
        holdBtn.setOnClickListener {
            val c = CallManager.primary()
            if (c != null) {
                if (c.state == Call.STATE_HOLDING) c.unhold() else c.hold()
            }
            render()
        }
        toggles.addView(labeled(muteBtn, "Sessiz"), lp(0, WRAP, 1f))
        toggles.addView(labeled(speakerBtn, "Hoparlör"), lp(0, WRAP, 1f))
        toggles.addView(labeled(holdBtn, "Beklet"), lp(0, WRAP, 1f))
        activeBox.addView(toggles, lp(MATCH, WRAP))
        val end = action(R.drawable.ic_call_end, "Bitir", C.RED) { CallManager.primary()?.disconnect() }
        activeBox.addView(end, lp(MATCH, WRAP).apply { topMargin = dp(28) })
        root.addView(activeBox, lp(MATCH, WRAP))

        setContentView(root)
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(300).start()
        pulse()
        CallManager.listener = { render() }
    }

    private fun pulse() {
        avatar.animate().scaleX(1.08f).scaleY(1.08f).setDuration(900)
            .setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
                avatar.animate().scaleX(1f).scaleY(1f).setDuration(900)
                    .setInterpolator(AccelerateDecelerateInterpolator()).withEndAction { if (!ending) pulse() }.start()
            }.start()
    }

    private fun circle(iconRes: Int, color: Int): FrameLayout = FrameLayout(this).apply {
        background = circleBg(color)
        addView(icon(iconRes), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        pressable(0.9f)
    }

    private fun labeled(btn: FrameLayout, label: String): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        c.addView(btn, lp(dp(68), dp(68)))
        c.addView(tv(label, 12.5f, C.MUTED).apply { gravity = Gravity.CENTER }, lp(WRAP, WRAP).apply { topMargin = dp(8) })
        return c
    }

    private fun action(iconRes: Int, label: String, color: Int, onClick: () -> Unit): View {
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val b = circle(iconRes, color)
        b.setOnClickListener { onClick() }
        c.addView(b, lp(dp(76), dp(76)))
        c.addView(tv(label, 13f, Color.WHITE).apply { gravity = Gravity.CENTER }, lp(WRAP, WRAP).apply { topMargin = dp(8) })
        return c
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    override fun onDestroy() {
        ending = true
        CallManager.listener = null
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // arama sırasında geri tuşu ekranı kapatmasın
    }

    private fun lookupName(num: String): String? {
        if (num.isBlank() || checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            contentResolver.query(
                Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num)),
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    private fun render() {
        val call = CallManager.primary()
        if (call == null) {
            if (!ending) {
                ending = true
                stateTv.text = "Arama bitti"
                handler.postDelayed({ finish() }, 700)
            }
            return
        }
        val num = call.details.handle?.schemeSpecificPart ?: ""
        if (num != shownNumber) {
            shownNumber = num
            val name = lookupName(num) ?: call.details.callerDisplayName
            nameTv.text = if (name.isNullOrBlank()) (if (num.isBlank()) "Bilinmeyen" else num) else name
            numTv.text = if (name.isNullOrBlank()) "" else num
            val seed = if (name.isNullOrBlank()) num else name
            letter.text = seed.take(1).uppercase().ifEmpty { "?" }
            avatar.background = circleBg(avatarColor(seed))
        }
        val st = call.state
        val ringing = st == Call.STATE_RINGING
        ringingBox.visibility = if (ringing) View.VISIBLE else View.GONE
        activeBox.visibility = if (ringing) View.GONE else View.VISIBLE
        stateTv.text = when (st) {
            Call.STATE_RINGING -> "Gelen arama"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "Aranıyor…"
            Call.STATE_ACTIVE -> {
                val t = call.details.connectTimeMillis
                val s = if (t > 0) ((System.currentTimeMillis() - t) / 1000).coerceAtLeast(0) else 0
                String.format("%02d:%02d", s / 60, s % 60)
            }
            Call.STATE_HOLDING -> "Beklemede"
            Call.STATE_DISCONNECTING, Call.STATE_DISCONNECTED -> "Sonlandırılıyor…"
            else -> "…"
        }
        val audio = CallManager.service?.callAudioState
        muteBtn.background = circleBg(if (audio?.isMuted == true) C.ACCENT else C.CARD2)
        speakerBtn.background = circleBg(if (audio?.route == CallAudioState.ROUTE_SPEAKER) C.ACCENT else C.CARD2)
        holdBtn.background = circleBg(if (st == Call.STATE_HOLDING) C.ACCENT else C.CARD2)
    }
}
