package com.kanka.os.core.common

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.util.Date

/** Çökmeleri ve başlatma hatalarını dosyaya yazar; launcher bir sonraki açılışta ekranda gösterir. */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    fun install(app: Application) {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            record(app, e, "ÇÖKME (${t.name})")
            prev?.uncaughtException(t, e)
        }
    }

    fun record(ctx: Context, e: Throwable, tag: String = "HATA") {
        runCatching {
            File(ctx.filesDir, FILE).writeText(
                "$tag · ${Date()} · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n\n${Log.getStackTraceString(e)}"
            )
        }
    }

    fun read(ctx: Context): String? =
        runCatching { File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText() }.getOrNull()

    fun clear(ctx: Context) { runCatching { File(ctx.filesDir, FILE).delete() } }
}
