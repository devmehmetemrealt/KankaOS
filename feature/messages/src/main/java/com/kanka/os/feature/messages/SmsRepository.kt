package com.kanka.os.feature.messages

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.ContactsContract.PhoneLookup
import android.provider.Telephony
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import com.kanka.os.core.common.Channels
import com.kanka.os.core.common.Nav
import com.kanka.os.core.model.SmsMsg
import com.kanka.os.core.model.SmsThread
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SmsRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val cr get() = ctx.contentResolver

    fun isDefault(): Boolean = Sms.getDefaultSmsPackage(ctx) == ctx.packageName

    /** İlk değeri hemen, sonra SMS veritabanı her değiştiğinde yeni sinyal verir. */
    fun changes(): Flow<Unit> = callbackFlow {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        try { cr.registerContentObserver(Uri.parse("content://sms"), true, obs) } catch (_: SecurityException) {}
        trySend(Unit)
        awaitClose { cr.unregisterContentObserver(obs) }
    }

    private fun nameOf(address: String): String? = try {
        cr.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(address)), arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }

    fun threads(): List<SmsThread> = try {
        class Acc(var address: String, var snippet: String, var date: Long, var unread: Int)
        val map = LinkedHashMap<Long, Acc>()
        cr.query(Sms.CONTENT_URI, arrayOf(Sms.THREAD_ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.READ, Sms.TYPE), null, null, "${Sms.DATE} DESC")?.use { c ->
            var n = 0
            while (c.moveToNext() && n++ < 4000) {
                val id = c.getLong(0)
                val a = map.getOrPut(id) { Acc(c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3), 0) }
                if (c.getInt(4) == 0 && c.getInt(5) == Sms.MESSAGE_TYPE_INBOX) a.unread++
            }
        }
        map.map { (id, a) -> SmsThread(id, a.address, nameOf(a.address), a.snippet, a.date, a.unread) }
    } catch (e: SecurityException) { emptyList() }

    fun messages(threadId: Long): List<SmsMsg> = try {
        cr.query(Sms.CONTENT_URI, arrayOf(Sms._ID, Sms.ADDRESS, Sms.BODY, Sms.DATE, Sms.TYPE), "${Sms.THREAD_ID}=?", arrayOf(threadId.toString()), "${Sms.DATE} ASC")
            ?.use { c ->
                val out = ArrayList<SmsMsg>()
                while (c.moveToNext()) out.add(SmsMsg(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getLong(3), c.getInt(4) != Sms.MESSAGE_TYPE_INBOX))
                out
            } ?: emptyList()
    } catch (e: SecurityException) { emptyList() }

    fun markRead(threadId: Long) {
        if (!isDefault()) return
        try {
            cr.update(Sms.CONTENT_URI, ContentValues().apply { put(Sms.READ, 1); put(Sms.SEEN, 1) }, "${Sms.THREAD_ID}=? AND ${Sms.READ}=0", arrayOf(threadId.toString()))
        } catch (_: Exception) {}
    }

    fun send(address: String, body: String) {
        val sm = ctx.getSystemService(SmsManager::class.java)
        sm.sendMultipartTextMessage(address, null, sm.divideMessage(body), null, null)
        if (isDefault()) {
            try {
                cr.insert(Sms.Sent.CONTENT_URI, ContentValues().apply {
                    put(Sms.ADDRESS, address); put(Sms.BODY, body); put(Sms.DATE, System.currentTimeMillis()); put(Sms.READ, 1)
                })
            } catch (_: Exception) {}
        }
    }

    fun insertIncoming(address: String, body: String) {
        try {
            cr.insert(Sms.Inbox.CONTENT_URI, ContentValues().apply {
                put(Sms.ADDRESS, address); put(Sms.BODY, body)
                put(Sms.DATE, System.currentTimeMillis()); put(Sms.READ, 0); put(Sms.SEEN, 0)
            })
        } catch (_: Exception) {}
    }
}

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val addr = msgs.firstOrNull()?.originatingAddress ?: return
        val body = msgs.joinToString("") { it.messageBody.orEmpty() }
        SmsRepository(context.applicationContext).insertIncoming(addr, body)
        try {
            val pi = PendingIntent.getActivity(context, addr.hashCode(), Nav.messages(addr), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(context, Channels.SMS).setSmallIcon(android.R.drawable.sym_action_email)
                .setContentTitle(addr).setContentText(body).setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi).setAutoCancel(true).build()
            context.getSystemService(android.app.NotificationManager::class.java).notify(addr.hashCode(), n)
        } catch (_: Exception) {}
    }
}

/** MMS şimdilik desteklenmiyor; rol için bileşenin var olması yeterli. */
class MmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {}
}

class RespondViaMessageService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val to = intent?.data?.schemeSpecificPart
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)
        if (!to.isNullOrBlank() && !text.isNullOrBlank()) runCatching { SmsRepository(applicationContext).send(to, text) }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
