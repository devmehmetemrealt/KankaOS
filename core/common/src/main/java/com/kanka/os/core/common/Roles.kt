package com.kanka.os.core.common

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

object Roles {
    const val HOME = RoleManager.ROLE_HOME
    const val DIALER = RoleManager.ROLE_DIALER
    const val SMS = RoleManager.ROLE_SMS
    const val CALL_SCREENING = RoleManager.ROLE_CALL_SCREENING
}

@Singleton
class RoleHelper @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val rm: RoleManager get() = ctx.getSystemService(RoleManager::class.java)
    fun held(role: String): Boolean = rm.isRoleAvailable(role) && rm.isRoleHeld(role)
    fun requestIntent(role: String): Intent? =
        if (rm.isRoleAvailable(role) && !rm.isRoleHeld(role)) rm.createRequestRoleIntent(role) else null
}
