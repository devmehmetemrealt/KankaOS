package com.kanka.os.core.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Launcher düzeni + tüm ayarlar + notları tek bir JSON dosyasına yedekler / geri yükler. */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val settings: SettingsRepository,
    private val notes: NoteDao,
) {
    suspend fun export(uri: Uri) = withContext(Dispatchers.IO) {
        val prefs = JSONObject()
        settings.store.data.first().asMap().forEach { (k, v) ->
            val o = JSONObject()
            when (v) {
                is String -> o.put("t", "s").put("v", v)
                is Int -> o.put("t", "i").put("v", v)
                is Long -> o.put("t", "l").put("v", v)
                is Boolean -> o.put("t", "b").put("v", v)
                is Float -> o.put("t", "f").put("v", v.toDouble())
                is Set<*> -> o.put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                else -> return@forEach
            }
            prefs.put(k.name, o)
        }
        val n = JSONArray()
        notes.all().forEach {
            n.put(JSONObject().put("title", it.title).put("body", it.body).put("at", it.updatedAt).put("pin", it.pinned))
        }
        val root = JSONObject().put("version", 1).put("prefs", prefs).put("notes", n)
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(root.toString(2).toByteArray()) }
    }

    suspend fun restore(uri: Uri) = withContext(Dispatchers.IO) {
        val text = ctx.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } ?: return@withContext
        val root = JSONObject(text)
        val prefs = root.getJSONObject("prefs")
        settings.store.edit { p ->
            prefs.keys().forEach { name ->
                val o = prefs.getJSONObject(name)
                when (o.getString("t")) {
                    "s" -> p[stringPreferencesKey(name)] = o.getString("v")
                    "i" -> p[intPreferencesKey(name)] = o.getInt("v")
                    "l" -> p[longPreferencesKey(name)] = o.getLong("v")
                    "b" -> p[booleanPreferencesKey(name)] = o.getBoolean("v")
                    "f" -> p[floatPreferencesKey(name)] = o.getDouble("v").toFloat()
                    "ss" -> {
                        val a = o.getJSONArray("v")
                        p[stringSetPreferencesKey(name)] = HashSet<String>().apply { for (i in 0 until a.length()) add(a.getString(i)) }
                    }
                }
            }
        }
        val arr = root.optJSONArray("notes") ?: JSONArray()
        notes.deleteAll()
        notes.insertAll(List(arr.length()) {
            val o = arr.getJSONObject(it)
            NoteEntity(title = o.optString("title"), body = o.optString("body"), updatedAt = o.optLong("at"), pinned = o.optBoolean("pin"))
        })
    }
}
