package com.kanka.os.core.model

data class AppEntry(val label: String, val pkg: String, val cls: String) {
    val key: String get() = "$pkg/$cls"
}

enum class IconShape { CIRCLE, SQUIRCLE, ROUNDED, SQUARE }
enum class DrawerMode { VERTICAL, HORIZONTAL }
enum class DrawerSort { ALPHA, USAGE }

data class LauncherPrefs(
    val rows: Int = 5,
    val cols: Int = 4,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val iconScalePct: Int = 100,
    val drawerMode: DrawerMode = DrawerMode.VERTICAL,
    val drawerSort: DrawerSort = DrawerSort.ALPHA,
    val autoFocusSearch: Boolean = false,
    val badges: Boolean = true,
    val dynamicColor: Boolean = true,
    val dock: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
)

sealed interface HomeItem {
    data class App(val key: String) : HomeItem
    data class Folder(val id: String, val name: String, val apps: List<String>) : HomeItem
    data class Widget(val id: Int) : HomeItem
}

data class HomeLayout(val pages: List<List<HomeItem>> = listOf(emptyList()))

enum class CallStateUi { NEW, DIALING, RINGING, ACTIVE, HOLDING, CONNECTING, DISCONNECTING, DISCONNECTED }
enum class AudioRouteUi { EARPIECE, SPEAKER, BLUETOOTH, WIRED }

data class CallUi(
    val id: String,
    val number: String,
    val name: String?,
    val state: CallStateUi,
    val connectTimeMs: Long,
    val incoming: Boolean,
    val canHold: Boolean,
    val canMerge: Boolean,
)

data class AudioUi(
    val route: AudioRouteUi = AudioRouteUi.EARPIECE,
    val muted: Boolean = false,
    val hasBluetooth: Boolean = false,
    val hasWired: Boolean = false,
)

enum class CallFilter { ALL, MISSED, OUTGOING, INCOMING }

data class CallLogEntry(
    val id: Long, val number: String, val name: String?,
    val type: Int, val date: Long, val durationSec: Long,
)

data class ContactUi(
    val id: Long, val lookupKey: String, val name: String,
    val number: String?, val photoUri: String?, val starred: Boolean,
)

enum class KbLayout { TR_Q, TR_F, EN }
enum class OneHanded { OFF, LEFT, RIGHT }

data class KeyboardPrefs(
    val layout: KbLayout = KbLayout.TR_Q,
    val haptics: Boolean = true,
    val sound: Boolean = false,
    val oneHanded: OneHanded = OneHanded.OFF,
    val suggestions: Boolean = true,
    val clipboard: Boolean = true,
    val numberRow: Boolean = true,
    val heightPct: Int = 100,
)

data class PhonePrefs(
    val blocked: Set<String> = emptySet(),
    val speedDial: Map<String, String> = emptyMap(),
    val proximity: Boolean = true,
)

data class SmsThread(
    val threadId: Long, val address: String, val name: String?,
    val snippet: String, val date: Long, val unread: Int,
)

data class SmsMsg(val id: Long, val address: String, val body: String, val date: Long, val outgoing: Boolean)
