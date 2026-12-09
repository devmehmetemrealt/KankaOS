package com.kanka.os

import android.app.Activity
import android.graphics.Color

data class Builtin(
    val label: String,
    val icon: Int,
    val c1: Int,
    val c2: Int,
    val cls: Class<out Activity>,
    val glyph: Int = Color.WHITE
)

object Apps {
    val builtIn: List<Builtin> = listOf(
        Builtin("Telefon", R.drawable.ic_phone, Color.parseColor("#3DDC6B"), Color.parseColor("#14A44D"), PhoneActivity::class.java),
        Builtin("Notlar", R.drawable.ic_notes, Color.parseColor("#FFC531"), Color.parseColor("#FF8F00"), NotesActivity::class.java),
        Builtin("Hesap", R.drawable.ic_calc, Color.parseColor("#FF9F43"), Color.parseColor("#F2562B"), CalcActivity::class.java),
        Builtin("Terminal", R.drawable.ic_terminal, Color.parseColor("#1D2A22"), Color.parseColor("#070B09"), TerminalActivity::class.java, Color.parseColor("#4ADE80")),
        Builtin("Ayarlar", R.drawable.ic_settings, Color.parseColor("#8A9BB4"), Color.parseColor("#4B5A72"), SettingsActivity::class.java)
    )
}
