package com.kanka.os

import android.app.Application
import com.kanka.os.core.common.Channels
import com.kanka.os.core.common.CrashReporter
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class KankaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
        Channels.ensure(this)
    }
}
