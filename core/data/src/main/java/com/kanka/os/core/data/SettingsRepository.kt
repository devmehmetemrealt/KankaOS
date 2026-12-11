package com.kanka.os.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kanka.os.core.common.Nav
import com.kanka.os.core.model.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

private val Context.kankaStore: DataStore<Preferences> by preferencesDataStore(name = "kanka_settings")

private object K {
    val ROWS = intPreferencesKey("l_rows"); val COLS = intPreferencesKey("l_cols")
    val SHAPE = stringPreferencesKey("l_shape"); val SCALE = intPreferencesKey("l_scale")
    val DMODE = stringPreferencesKey("l_dmode"); val DSORT = stringPreferencesKey("l_dsort")
    val AUTOFOCUS = booleanPreferencesKey("l_autofocus"); val BADGES = booleanPreferencesKey("l_badges")
    val DYNAMIC = booleanPreferencesKey("l_dynamic")
    val DOCK = stringPreferencesKey("l_dock"); val HIDDEN = stringSetPreferencesKey("l_hidden")
    val HOME = stringPreferencesKey("home_layout"); val COUNTS = stringPreferencesKey("launch_counts")
    val KB_LAYOUT = stringPreferencesKey("kb_layout"); val KB_HAPTIC = booleanPreferencesKey("kb_haptic")
    val KB_SOUND = booleanPreferencesKey("kb_sound"); val KB_ONE = stringPreferencesKey("kb_one")
    val KB_SUGG = booleanPreferencesKey("kb_sugg"); val KB_CLIP = booleanPreferencesKey("kb_clip")
    val KB_NUM = booleanPreferencesKey("kb_numrow"); val KB_H = intPreferencesKey("kb_height")
    val KB_LEARNED = stringSetPreferencesKey("kb_learned")
    val PH_BLOCKED = stringSetPreferencesKey("ph_blocked"); val PH_SPEED = stringPreferencesKey("ph_speed")
    val PH_PROX = booleanPreferencesKey("ph_prox")
}

private inline fun <reified E : Enum<E>> enumOr(s: String?, d: E): E =
    if (s == null) d else runCatching { enumValueOf<E>(s) }.getOrDefault(d)

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    val store: DataStore<Preferences> get() = ctx.kankaStore

    val launcher: Flow<LauncherPrefs> = ctx.kankaStore.data.map { p ->
        LauncherPrefs(
            rows = p[K.ROWS] ?: 5, cols = p[K.COLS] ?: 4,
            iconShape = enumOr(p[K.SHAPE], IconShape.SQUIRCLE), iconScalePct = p[K.SCALE] ?: 100,
            drawerMode = enumOr(p[K.DMODE], DrawerMode.VERTICAL), drawerSort = enumOr(p[K.DSORT], DrawerSort.ALPHA),
            autoFocusSearch = p[K.AUTOFOCUS] ?: false, badges = p[K.BADGES] ?: true,
            dynamicColor = p[K.DYNAMIC] ?: true,
            dock = p[K.DOCK]?.split("|")?.filter { it.isNotBlank() } ?: Nav.DEFAULT_DOCK,
            hidden = p[K.HIDDEN] ?: emptySet(),
        )
    }

    suspend fun updateLauncher(f: (LauncherPrefs) -> LauncherPrefs) {
        val n = f(launcher.first())
        store.edit { p ->
            p[K.ROWS] = n.rows; p[K.COLS] = n.cols; p[K.SHAPE] = n.iconShape.name; p[K.SCALE] = n.iconScalePct
            p[K.DMODE] = n.drawerMode.name; p[K.DSORT] = n.drawerSort.name
            p[K.AUTOFOCUS] = n.autoFocusSearch; p[K.BADGES] = n.badges; p[K.DYNAMIC] = n.dynamicColor
            p[K.DOCK] = n.dock.joinToString("|"); p[K.HIDDEN] = n.hidden
        }
    }

    val keyboard: Flow<KeyboardPrefs> = ctx.kankaStore.data.map { p ->
        KeyboardPrefs(
            layout = enumOr(p[K.KB_LAYOUT], KbLayout.TR_Q), haptics = p[K.KB_HAPTIC] ?: true,
            sound = p[K.KB_SOUND] ?: false, oneHanded = enumOr(p[K.KB_ONE], OneHanded.OFF),
            suggestions = p[K.KB_SUGG] ?: true, clipboard = p[K.KB_CLIP] ?: true,
            numberRow = p[K.KB_NUM] ?: true, heightPct = p[K.KB_H] ?: 100,
        )
    }

    suspend fun updateKeyboard(f: (KeyboardPrefs) -> KeyboardPrefs) {
        val n = f(keyboard.first())
        store.edit { p ->
            p[K.KB_LAYOUT] = n.layout.name; p[K.KB_HAPTIC] = n.haptics; p[K.KB_SOUND] = n.sound
            p[K.KB_ONE] = n.oneHanded.name; p[K.KB_SUGG] = n.suggestions; p[K.KB_CLIP] = n.clipboard
            p[K.KB_NUM] = n.numberRow; p[K.KB_H] = n.heightPct
        }
    }

    val learned: Flow<Set<String>> = ctx.kankaStore.data.map { it[K.KB_LEARNED] ?: emptySet() }
    suspend fun addLearned(w: String) {
        if (w.length < 3) return
        store.edit { p ->
            val cur = (p[K.KB_LEARNED] ?: emptySet()).toMutableSet()
            if (cur.size < 3000) cur.add(w)
            p[K.KB_LEARNED] = cur
        }
    }
    suspend fun clearLearned() { store.edit { it[K.KB_LEARNED] = emptySet() } }

    val phone: Flow<PhonePrefs> = ctx.kankaStore.data.map { p ->
        val sd = runCatching { JSONObject(p[K.PH_SPEED] ?: "{}") }.getOrDefault(JSONObject())
        PhonePrefs(
            blocked = p[K.PH_BLOCKED] ?: emptySet(),
            speedDial = sd.keys().asSequence().associateWith { sd.optString(it) },
            proximity = p[K.PH_PROX] ?: true,
        )
    }

    suspend fun updatePhone(f: (PhonePrefs) -> PhonePrefs) {
        val n = f(phone.first())
        store.edit { p ->
            p[K.PH_BLOCKED] = n.blocked
            p[K.PH_SPEED] = JSONObject(n.speedDial as Map<*, *>).toString()
            p[K.PH_PROX] = n.proximity
        }
    }

    val homeLayout: Flow<HomeLayout> = ctx.kankaStore.data.map { HomeJson.decode(it[K.HOME]) }
    suspend fun updateHome(f: (HomeLayout) -> HomeLayout) {
        val n = f(homeLayout.first())
        store.edit { it[K.HOME] = HomeJson.encode(n) }
    }

    val launchCounts: Flow<Map<String, Int>> = ctx.kankaStore.data.map { p ->
        val o = runCatching { JSONObject(p[K.COUNTS] ?: "{}") }.getOrDefault(JSONObject())
        o.keys().asSequence().associateWith { o.optInt(it) }
    }
    suspend fun incrementLaunch(key: String) {
        store.edit { p ->
            val o = runCatching { JSONObject(p[K.COUNTS] ?: "{}") }.getOrDefault(JSONObject())
            o.put(key, o.optInt(key) + 1)
            p[K.COUNTS] = o.toString()
        }
    }
}

object HomeJson {
    fun encode(l: HomeLayout): String {
        val pages = JSONArray()
        l.pages.forEach { pg ->
            val a = JSONArray()
            pg.forEach { item ->
                val o = when (item) {
                    is HomeItem.App -> JSONObject().put("t", "a").put("k", item.key)
                    is HomeItem.Folder -> JSONObject().put("t", "f").put("id", item.id)
                        .put("n", item.name).put("a", JSONArray(item.apps))
                    is HomeItem.Widget -> JSONObject().put("t", "w").put("i", item.id)
                }
                a.put(o)
            }
            pages.put(a)
        }
        return pages.toString()
    }

    fun decode(s: String?): HomeLayout = try {
        val pages = JSONArray(s ?: "[[]]")
        val out = ArrayList<List<HomeItem>>()
        for (i in 0 until pages.length()) {
            val a = pages.getJSONArray(i)
            val items = ArrayList<HomeItem>()
            for (j in 0 until a.length()) {
                val o = a.getJSONObject(j)
                when (o.optString("t")) {
                    "a" -> items.add(HomeItem.App(o.getString("k")))
                    "f" -> {
                        val arr = o.getJSONArray("a")
                        items.add(HomeItem.Folder(o.getString("id"), o.optString("n"), List(arr.length()) { arr.getString(it) }))
                    }
                    "w" -> items.add(HomeItem.Widget(o.getInt("i")))
                }
            }
            out.add(items)
        }
        if (out.isEmpty()) HomeLayout() else HomeLayout(out)
    } catch (e: Exception) { HomeLayout() }
}
