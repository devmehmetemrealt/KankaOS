package com.kanka.os

/** Magisk root üzerinden komut çalıştırır. Magisk izin penceresi ilk seferde çıkar. */
object Su {
    fun run(cmd: String): String = try {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out
    } catch (e: Exception) {
        "su hatası: ${e.message}\n"
    }
}
