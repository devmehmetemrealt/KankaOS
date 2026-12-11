package com.kanka.os.core.common

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.core.content.ContextCompat

object Channels {
    const val INCOMING = "incoming_call"
    const val ONGOING = "ongoing_call"
    const val SMS = "sms"

    fun ensure(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(INCOMING, "Gelen aramalar", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(ONGOING, "Devam eden arama", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(SMS, "Mesajlar", NotificationManager.IMPORTANCE_HIGH))
    }
}

object CallPlacer {
    /** Telecom üzerinden doğrudan arama başlatır; izin yoksa numarayı Kanka çeviriciye bırakır. */
    fun place(ctx: Context, number: String) {
        if (number.isBlank()) return
        val ok = ContextCompat.checkSelfPermission(ctx, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        if (ok) {
            try {
                ctx.getSystemService(TelecomManager::class.java)
                    .placeCall(Uri.fromParts("tel", number, null), Bundle())
                return
            } catch (_: SecurityException) {}
        }
        ctx.startSafely(Nav.dialer(number))
    }
}

fun View.keyTap() { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP) }

object RootTools {
    fun run(cmd: String): String = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    } catch (e: Exception) { "su hatası: ${e.message}" }

    fun available(): Boolean = run("id").contains("uid=0")

    fun grantRole(role: String): String =
        run("cmd role add-role-holder --user 0 $role ${Nav.PKG}")

    fun enableIme(): String {
        val id = "${Nav.PKG}/${Nav.IME}"
        return run("ime enable $id; ime set $id")
    }
}
