package com.kanka.os.feature.dialer

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.CallLog
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.kanka.os.core.common.Channels
import com.kanka.os.core.common.Nav
import com.kanka.os.core.data.ContactsRepository
import com.kanka.os.core.model.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** InCallService'in gördüğü Call nesnelerini UI state'ine (StateFlow) çeviren tek kaynak. */
@Singleton
@Suppress("DEPRECATION")
class CallRepository @Inject constructor(private val contacts: ContactsRepository) {
    private val calls = LinkedHashMap<String, Call>()
    private val names = ConcurrentHashMap<String, String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _calls = MutableStateFlow<List<CallUi>>(emptyList())
    val callsFlow: StateFlow<List<CallUi>> = _calls.asStateFlow()
    private val _audio = MutableStateFlow(AudioUi())
    val audio: StateFlow<AudioUi> = _audio.asStateFlow()
    @Volatile var service: InCallService? = null

    private val cb = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
    }

    private fun idOf(c: Call) = System.identityHashCode(c).toString()

    fun onCallAdded(c: Call) {
        synchronized(calls) { calls[idOf(c)] = c }
        c.registerCallback(cb)
        publish()
    }

    fun onCallRemoved(c: Call) {
        c.unregisterCallback(cb)
        synchronized(calls) { calls.remove(idOf(c)) }
        publish()
    }

    private fun publish() {
        val list = synchronized(calls) { calls.map { (id, c) -> toUi(id, c) } }
        _calls.value = list
    }

    private fun toUi(id: String, c: Call): CallUi {
        val d = c.details
        val num = d.handle?.schemeSpecificPart.orEmpty()
        val display = d.callerDisplayName?.takeIf { it.isNotBlank() }
        if (display == null && num.isNotEmpty() && !names.containsKey(num)) {
            names[num] = ""
            scope.launch { names[num] = contacts.lookupName(num).orEmpty(); publish() }
        }
        val st = when (c.state) {
            Call.STATE_DIALING, Call.STATE_PULLING_CALL -> CallStateUi.DIALING
            Call.STATE_RINGING -> CallStateUi.RINGING
            Call.STATE_ACTIVE -> CallStateUi.ACTIVE
            Call.STATE_HOLDING -> CallStateUi.HOLDING
            Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> CallStateUi.CONNECTING
            Call.STATE_DISCONNECTING -> CallStateUi.DISCONNECTING
            Call.STATE_DISCONNECTED -> CallStateUi.DISCONNECTED
            else -> CallStateUi.NEW
        }
        return CallUi(
            id = id, number = num, name = display ?: names[num]?.ifBlank { null }, state = st,
            connectTimeMs = d.connectTimeMillis,
            incoming = d.callDirection == Call.Details.DIRECTION_INCOMING,
            canHold = d.can(Call.Details.CAPABILITY_HOLD),
            canMerge = d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE),
        )
    }

    private fun call(id: String): Call? = synchronized(calls) { calls[id] }

    fun answer(id: String) { call(id)?.answer(VideoProfile.STATE_AUDIO_ONLY) }
    fun decline(id: String, sms: String? = null) { call(id)?.reject(sms != null, sms) }
    fun end(id: String) { call(id)?.disconnect() }
    fun hold(id: String, on: Boolean) { call(id)?.let { if (on) it.hold() else it.unhold() } }
    fun merge(id: String) { call(id)?.mergeConference() }
    fun dtmfStart(id: String, ch: Char) { call(id)?.playDtmfTone(ch) }
    fun dtmfStop(id: String) { call(id)?.stopDtmfTone() }
    fun mute(on: Boolean) { service?.setMuted(on) }

    fun route(r: AudioRouteUi) {
        service?.setAudioRoute(when (r) {
            AudioRouteUi.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            AudioRouteUi.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            AudioRouteUi.WIRED -> CallAudioState.ROUTE_WIRED_HEADSET
            AudioRouteUi.EARPIECE -> CallAudioState.ROUTE_EARPIECE
        })
    }

    fun onAudio(s: CallAudioState) {
        _audio.value = AudioUi(
            route = when (s.route) {
                CallAudioState.ROUTE_SPEAKER -> AudioRouteUi.SPEAKER
                CallAudioState.ROUTE_BLUETOOTH -> AudioRouteUi.BLUETOOTH
                CallAudioState.ROUTE_WIRED_HEADSET -> AudioRouteUi.WIRED
                else -> AudioRouteUi.EARPIECE
            },
            muted = s.isMuted,
            hasBluetooth = s.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH != 0,
            hasWired = s.supportedRouteMask and CallAudioState.ROUTE_WIRED_HEADSET != 0,
        )
    }
}

@Singleton
class CallLogRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    fun observe(filter: CallFilter): Flow<List<CallLogEntry>> = callbackFlow {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { launch(Dispatchers.IO) { trySend(query(filter)) } }
        }
        try { ctx.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, obs) } catch (_: SecurityException) {}
        launch(Dispatchers.IO) { trySend(query(filter)) }
        awaitClose { ctx.contentResolver.unregisterContentObserver(obs) }
    }

    private fun query(f: CallFilter): List<CallLogEntry> = try {
        val type = when (f) {
            CallFilter.ALL -> null
            CallFilter.MISSED -> CallLog.Calls.MISSED_TYPE
            CallFilter.OUTGOING -> CallLog.Calls.OUTGOING_TYPE
            CallFilter.INCOMING -> CallLog.Calls.INCOMING_TYPE
        }
        val args = Bundle().apply {
            if (type != null) {
                putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${CallLog.Calls.TYPE}=?")
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(type.toString()))
            }
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${CallLog.Calls.DATE} DESC")
            putInt(ContentResolver.QUERY_ARG_LIMIT, 200)
        }
        ctx.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
            args, null,
        )?.use { c ->
            val out = ArrayList<CallLogEntry>()
            while (c.moveToNext()) out.add(CallLogEntry(c.getLong(0), c.getString(1).orEmpty(), c.getString(2), c.getInt(3), c.getLong(4), c.getLong(5)))
            out
        } ?: emptyList()
    } catch (e: SecurityException) { emptyList() }

    fun delete(id: Long) {
        try { ctx.contentResolver.delete(CallLog.Calls.CONTENT_URI, "${CallLog.Calls._ID}=?", arrayOf(id.toString())) } catch (_: SecurityException) {}
    }
}

object T9 {
    private val map = HashMap<Char, Char>().apply {
        mapOf("abc" to '2', "def" to '3', "ghi" to '4', "jkl" to '5', "mno" to '6', "pqrs" to '7', "tuv" to '8', "wxyz" to '9',
            "çâ" to '2', "ğıî" to '4', "ö" to '6', "ş" to '7', "üû" to '8')
            .forEach { (letters, d) -> letters.forEach { put(it, d) } }
    }
    fun digits(s: String): String = buildString {
        s.lowercase(Locale("tr")).forEach { c -> if (c.isDigit()) append(c) else map[c]?.let { append(it) } }
    }
    fun matches(c: ContactUi, input: String): Boolean =
        digits(c.name).contains(input) || (c.number?.filter { it.isDigit() }?.contains(input) == true)
}

/** Yakınlık sensörü: kulakta ekranı kapatır. Telecom bunu dialer uygulamasına bırakır. */
class ProximityController(ctx: Context) {
    private val pm = ctx.getSystemService(PowerManager::class.java)
    private val lock: PowerManager.WakeLock? =
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK))
            pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "kanka:proximity").apply { setReferenceCounted(false) }
        else null

    fun set(on: Boolean) {
        val l = lock ?: return
        if (on && !l.isHeld) l.acquire(4 * 60 * 60 * 1000L)
        if (!on && l.isHeld) l.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }
}

@Singleton
class CallNotifier @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val id = 4242

    private fun pi(action: String, callId: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code,
        Intent(ctx, CallActionReceiver::class.java).setAction(action).putExtra("id", callId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // Android 12 bildirim trampolin kısıtı: eylem doğrudan Activity açmalı, receiver aracılığıyla değil.
    private fun answerPi(callId: String): PendingIntent = PendingIntent.getActivity(
        ctx, 2, Nav.incall().putExtra("answer", callId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun ui(): PendingIntent = PendingIntent.getActivity(
        ctx, 1, Nav.incall(), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun update(calls: List<CallUi>) {
        val ringing = calls.firstOrNull { it.state == CallStateUi.RINGING }
        val live = calls.firstOrNull { it.state != CallStateUi.DISCONNECTED && it.state != CallStateUi.RINGING }
        val target = ringing ?: live
        if (target == null) { nm.cancel(id); return }
        val person = Person.Builder().setName(target.name ?: target.number.ifBlank { "Bilinmeyen" }).setImportant(true).build()
        val b = if (ringing != null) {
            Notification.Builder(ctx, Channels.INCOMING)
                .setStyle(Notification.CallStyle.forIncomingCall(person, pi("decline", target.id, 1), answerPi(target.id)))
                .setFullScreenIntent(ui(), true)
                .setSmallIcon(android.R.drawable.sym_call_incoming)
        } else {
            Notification.Builder(ctx, Channels.ONGOING)
                .setStyle(Notification.CallStyle.forOngoingCall(person, pi("end", target.id, 3)))
                .setSmallIcon(android.R.drawable.sym_action_call)
                .setUsesChronometer(target.connectTimeMs > 0)
                .setWhen(if (target.connectTimeMs > 0) target.connectTimeMs else System.currentTimeMillis())
        }
        nm.notify(id, b.setCategory(Notification.CATEGORY_CALL).setOngoing(true).setContentIntent(ui()).build())
    }

    fun cancel() = nm.cancel(id)
}

@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {
    @Inject lateinit var repo: CallRepository
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        when (intent.action) {
            "decline" -> repo.decline(id)
            "end" -> repo.end(id)
        }
    }
}
