package com.kanka.os

import android.app.Activity

data class Builtin(val label: String, val emoji: String, val cls: Class<out Activity>)

object Apps {
    /** Kanka OS'un kendi uygulamaları. Yeni uygulama eklemek için buraya bir satır ekle. */
    val builtIn = listOf(
        Builtin("Telefon", "📞", PhoneActivity::class.java),
        Builtin("Notlar", "📝", NotesActivity::class.java),
        Builtin("Hesap", "🧮", CalcActivity::class.java),
        Builtin("Terminal", "💻", TerminalActivity::class.java),
        Builtin("Ayarlar", "⚙️", SettingsActivity::class.java),
    )

    /** Kendi uygulamamızla yer değiştirdiği için ilk açılışta çekmeceden gizlenen sistem uygulamaları. */
    val DEFAULT_HIDDEN = listOf(
        "com.sec.android.app.popupcalculator",
        "com.samsung.android.app.notes",
    )
}
