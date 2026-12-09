package com.kanka.os

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager

/** Varsayılan ana ekran / telefon uygulaması rolleri. */
object Roles {
    const val REQ_HOME = 501
    const val REQ_DIALER = 502

    fun held(ctx: Context, role: String): Boolean = try {
        ctx.getSystemService(RoleManager::class.java).isRoleHeld(role)
    } catch (e: Exception) {
        false
    }

    fun request(act: Activity, role: String, code: Int) {
        try {
            val rm = act.getSystemService(RoleManager::class.java)
            if (rm.isRoleAvailable(role) && !rm.isRoleHeld(role)) {
                act.startActivityForResult(rm.createRequestRoleIntent(role), code)
                return
            }
        } catch (e: Exception) {
            // aşağıdaki yedek yola düş
        }
        try {
            if (role == RoleManager.ROLE_DIALER) {
                act.startActivity(
                    Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER)
                        .putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, act.packageName)
                )
            } else {
                act.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        } catch (e: Exception) {
            // yapacak bir şey yok
        }
    }
}
