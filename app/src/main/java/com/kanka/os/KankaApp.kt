package com.kanka.os

import android.app.Application
import com.kanka.os.core.common.Channels
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class KankaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Channels.ensure(this)
    }
}
