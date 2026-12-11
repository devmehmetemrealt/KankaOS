package com.kanka.os.feature.dialer

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallScreeningService
import android.telecom.InCallService
import com.kanka.os.core.common.Nav
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.model.AudioRouteUi
import com.kanka.os.core.model.CallStateUi
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.inject.Inject

@AndroidEntryPoint
@Suppress("DEPRECATION")
class KankaInCallService : InCallService() {
    @Inject lateinit var repo: CallRepository
    @Inject lateinit var notifier: CallNotifier
    @Inject lateinit var settings: SettingsRepository
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prox: ProximityController

    override fun onCreate() {
        super.onCreate()
        prox = ProximityController(this)
        repo.service = this
        scope.launch {
            combine(repo.callsFlow, repo.audio, settings.phone) { c, a, p -> Triple(c, a, p) }.collect { (calls, audio, phone) ->
                notifier.update(calls)
                val near = phone.proximity && audio.route == AudioRouteUi.EARPIECE &&
                    calls.any { it.state == CallStateUi.ACTIVE || it.state == CallStateUi.DIALING }
                prox.set(near)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        prox.set(false)
        notifier.cancel()
        repo.service = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        repo.onCallAdded(call)
        // Gelen aramada tam ekran bildirimi devreye girer; giden aramada ekranı biz açarız.
        if (call.state != Call.STATE_RINGING) startActivity(Nav.incall().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        repo.onCallRemoved(call)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        audioState?.let { repo.onAudio(it) }
    }
}

/** M10: Engellenen numaralar. ROLE_CALL_SCREENING verilince çalışır. */
@AndroidEntryPoint
class KankaScreeningService : CallScreeningService() {
    @Inject lateinit var settings: SettingsRepository

    override fun onScreenCall(callDetails: Call.Details) {
        val num = callDetails.handle?.schemeSpecificPart?.filter { it.isDigit() }.orEmpty()
        val blocked = runBlocking { settings.phone.first().blocked }
        val hit = num.isNotEmpty() && blocked.any { b ->
            val d = b.filter { it.isDigit() }
            d.isNotEmpty() && (num.endsWith(d) || d.endsWith(num))
        }
        val r = CallResponse.Builder()
        if (hit) r.setDisallowCall(true).setRejectCall(true).setSkipNotification(false)
        respondToCall(callDetails, r.build())
    }
}
