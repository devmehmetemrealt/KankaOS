package com.kanka.os.core.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.PhoneLookup
import android.provider.ContactsContract.RawContacts
import com.kanka.os.core.model.ContactUi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContactsRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val cr get() = ctx.contentResolver

    fun observeAll(): Flow<List<ContactUi>> = callbackFlow {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { launch(Dispatchers.IO) { trySend(queryAll()) } }
        }
        try { cr.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, obs) } catch (_: SecurityException) {}
        launch(Dispatchers.IO) { trySend(queryAll()) }
        awaitClose { cr.unregisterContentObserver(obs) }
    }

    fun queryAll(): List<ContactUi> = try {
        cr.query(
            Phone.CONTENT_URI,
            arrayOf(
                Phone.CONTACT_ID, Phone.LOOKUP_KEY, Phone.DISPLAY_NAME, Phone.NUMBER,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, ContactsContract.Contacts.STARRED,
            ),
            null, null, "${Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC",
        )?.use { c ->
            val seen = HashSet<Long>()
            val out = ArrayList<ContactUi>()
            while (c.moveToNext()) {
                val id = c.getLong(0)
                if (!seen.add(id)) continue
                out.add(ContactUi(id, c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3), c.getString(4), c.getInt(5) == 1))
            }
            out
        } ?: emptyList()
    } catch (e: SecurityException) { emptyList() }

    fun lookupName(number: String): String? = try {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        cr.query(uri, arrayOf(PhoneLookup.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (e: Exception) { null }

    suspend fun create(name: String, number: String) = withContext(Dispatchers.IO) {
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
            .withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null).build())
        ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
            .withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            .withValue(StructuredName.DISPLAY_NAME, name).build())
        ops.add(ContentProviderOperation.newInsert(Data.CONTENT_URI)
            .withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
            .withValue(Phone.NUMBER, number).withValue(Phone.TYPE, Phone.TYPE_MOBILE).build())
        cr.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    suspend fun update(contactId: Long, name: String, number: String) = withContext(Dispatchers.IO) {
        val ops = ArrayList<ContentProviderOperation>()
        ops.add(ContentProviderOperation.newUpdate(Data.CONTENT_URI)
            .withSelection("${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(contactId.toString(), StructuredName.CONTENT_ITEM_TYPE))
            .withValue(StructuredName.DISPLAY_NAME, name).build())
        ops.add(ContentProviderOperation.newUpdate(Data.CONTENT_URI)
            .withSelection("${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(contactId.toString(), Phone.CONTENT_ITEM_TYPE))
            .withValue(Phone.NUMBER, number).build())
        cr.applyBatch(ContactsContract.AUTHORITY, ops)
    }

    suspend fun delete(lookupKey: String) = withContext(Dispatchers.IO) {
        cr.delete(Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, lookupKey), null, null)
    }

    suspend fun setStarred(id: Long, starred: Boolean) = withContext(Dispatchers.IO) {
        val v = ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (starred) 1 else 0) }
        cr.update(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), v, null, null)
    }
}
