package com.kanka.os.core.common

import android.content.Context
import android.content.Intent
import android.net.Uri

/** Feature modülleri birbirini görmez; aralarındaki geçiş sınıf adı + explicit intent ile yapılır. */
object Nav {
    const val PKG = "com.kanka.os"
    const val LAUNCHER = "com.kanka.os.feature.launcher.LauncherActivity"
    const val DIALER = "com.kanka.os.feature.dialer.DialerActivity"
    const val INCALL = "com.kanka.os.feature.dialer.InCallActivity"
    const val MESSAGES = "com.kanka.os.feature.messages.MessagesActivity"
    const val CONTACTS = "com.kanka.os.feature.contacts.ContactsActivity"
    const val NOTES = "com.kanka.os.feature.notes.NotesActivity"
    const val SETTINGS = "com.kanka.os.feature.settings.SettingsActivity"
    const val IME = "com.kanka.os.feature.keyboard.KankaImeService"

    fun key(cls: String) = "$PKG/$cls"
    val DEFAULT_DOCK = listOf(key(DIALER), key(MESSAGES), key(CONTACTS), key(NOTES), key(SETTINGS))

    private fun intent(cls: String) = Intent().setClassName(PKG, cls)

    fun dialer(number: String? = null): Intent = intent(DIALER).apply {
        if (number != null) { action = Intent.ACTION_DIAL; data = Uri.fromParts("tel", number, null) }
    }
    fun settings(page: String? = null): Intent = intent(SETTINGS).putExtra("page", page)
    fun messages(number: String? = null): Intent = intent(MESSAGES).putExtra("address", number)
    fun notes(newNote: Boolean = false): Intent = intent(NOTES).putExtra("new", newNote)
    fun contacts(): Intent = intent(CONTACTS)
    fun incall(): Intent = intent(INCALL)
}

fun Context.startSafely(i: Intent) {
    try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
}
