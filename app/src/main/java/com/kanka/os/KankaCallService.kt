package com.kanka.os

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService

object CallManager {
    var service: KankaCallService? = null
    val calls = ArrayList<Call>()
    var listener: (() -> Unit)? = null

    fun primary(): Call? =
        calls.firstOrNull { it.state == Call.STATE_RINGING } ?: calls.firstOrNull()
}

/** Kanka OS varsayılan telefon uygulaması olduğunda aramalar buraya gelir. */
class KankaCallService : InCallService() {

    private val cb = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            if (state != Call.STATE_RINGING) {
                getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
            }
            CallManager.listener?.invoke()
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            CallManager.listener?.invoke()
        }
    }

    override fun onCreate() {
        super.onCreate()
        CallManager.service = this
    }

    override fun onDestroy() {
        CallManager.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        CallManager.calls.add(call)
        call.registerCallback(cb)
        showUi(call)
        CallManager.listener?.invoke()
    }

    override fun onCallRemoved(call: Call) {
        call.unregisterCallback(cb)
        CallManager.calls.remove(call)
        getSystemService(NotificationManager::class.java).cancel(NOTIF_ID)
        CallManager.listener?.invoke()
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        CallManager.listener?.invoke()
    }

    private fun showUi(call: Call) {
        val i = Intent(this, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (call.state == Call.STATE_RINGING) {
            try {
                val nm = getSystemService(NotificationManager::class.java)
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Aramalar", NotificationManager.IMPORTANCE_HIGH).apply {
                        setSound(null, null)
                    }
                )
                val pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                val num = call.details.handle?.schemeSpecificPart ?: ""
                val n = Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_phone)
                    .setContentTitle("Gelen arama")
                    .setContentText(num)
                    .setCategory(Notification.CATEGORY_CALL)
                    .setOngoing(true)
                    .setContentIntent(pi)
                    .setFullScreenIntent(pi, true)
                    .build()
                nm.notify(NOTIF_ID, n)
            } catch (e: Exception) {
                // bildirim gösterilemedi
            }
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
            // arka plandan açılamadı; bildirim devrede
        }
    }

    companion object {
        const val CHANNEL = "kanka_calls"
        const val NOTIF_ID = 4242
    }
}
