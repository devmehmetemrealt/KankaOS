package com.kanka.os.feature.settings

import android.content.Context
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanka.os.core.common.*
import com.kanka.os.core.designsystem.*
import com.kanka.os.core.model.*

@Composable
fun SettingsApp(host: SettingsHost, vm: SettingsViewModel, start: String, onExit: () -> Unit) {
    var route by rememberSaveable { mutableStateOf(start) }
    BackHandler(route != "home") { route = "home" }
    val back = { if (route == "home") onExit() else route = "home" }
    when (route) {
        "home" -> HomePage(host, vm) { route = it }
        "launcher" -> LauncherPage(vm, back) { route = it }
        "hidden" -> HiddenPage(vm) { route = "launcher" }
        "phone" -> PhonePage(host, vm, back) { route = it }
        "blocked" -> BlockedPage(vm) { route = "phone" }
        "speed" -> SpeedDialPage(vm) { route = "phone" }
        "keyboard" -> KeyboardPage(host, vm, back)
        "messages" -> MessagesPage(host, back)
        "bridges" -> BridgesPage(host, back)
        "backup" -> BackupPage(host, back)
        "onboarding" -> OnboardingPage(host, back)
        else -> HomePage(host, vm) { route = it }
    }
}

@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    KankaScaffold(title, onBack) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), content = content)
    }
}

@Composable
private fun RoleRow(host: SettingsHost, title: String, role: String) {
    val t = host.tick
    val held = remember(t) { host.held(role) }
    SettingsRow(title, if (held) "Etkin ✓" else "Etkin değil, dokun ve etkinleştir", onClick = { host.requestRole(role) })
}

@Composable
private fun InputDialog(title: String, initial: String = "", hint: String = "", onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TextField(v, { v = it }, singleLine = true, placeholder = { Text(hint) }) },
        confirmButton = { TextButton(onClick = { onDone(v.trim()); onDismiss() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("İptal") } },
    )
}

@Composable
private fun HomePage(host: SettingsHost, vm: SettingsViewModel, go: (String) -> Unit) {
    val t = host.tick
    val homeOk = remember(t) { host.held(Roles.HOME) }
    val dialOk = remember(t) { host.held(Roles.DIALER) }
    val imeOk = remember(t) { host.imeSelected() }
    Page("Kanka Ayarlar", onBack = {}) {
        SettingsGroup {
            SettingsRow("Kurulum sihirbazı",
                "Ana ekran ${if (homeOk) "✓" else "✗"}  ·  Telefon ${if (dialOk) "✓" else "✗"}  ·  Klavye ${if (imeOk) "✓" else "✗"}",
                onClick = { go("onboarding") })
        }
        SettingsGroup("Launcher") {
            SettingsRow("Ana ekran ve çekmece", "Izgara, ikon şekli, dock, gizli uygulamalar", onClick = { go("launcher") })
        }
        SettingsGroup("Sistem uygulamaları") {
            SettingsRow("Kanka Telefon", "Varsayılan arama uygulaması, engelleme, hızlı arama", onClick = { go("phone") })
            SettingsRow("Kanka Klavye", "Düzen, titreşim, tek el, pano", onClick = { go("keyboard") })
            SettingsRow("Kanka Mesajlar", "Varsayılan SMS uygulaması", onClick = { go("messages") })
        }
        SettingsGroup("Genel") {
            SettingsRow("Sistem köprüleri", "Android ayarlarına kısayollar, hareket ipuçları", onClick = { go("bridges") })
            SettingsRow("Yedekle / geri yükle", "Launcher düzeni, ayarlar ve notlar", onClick = { go("backup") })
        }
    }
}

@Composable
private fun LauncherPage(vm: SettingsViewModel, back: () -> Unit, go: (String) -> Unit) {
    val p by vm.launcher.collectAsStateWithLifecycle()
    Page("Ana ekran", back) {
        SettingsGroup("Izgara") {
            SettingsStepper("Satır", p.rows, 3, 8) { v -> vm.editLauncher { it.copy(rows = v) } }
            SettingsStepper("Sütun", p.cols, 3, 6) { v -> vm.editLauncher { it.copy(cols = v) } }
            SettingsStepper("İkon boyutu", p.iconScalePct, 70, 140, 10, "%") { v -> vm.editLauncher { it.copy(iconScalePct = v) } }
        }
        SettingsGroup("Görünüm") {
            SettingsChoice("İkon şekli", listOf("Daire", "Squircle", "Yuvarlak kare", "Kare"), p.iconShape.ordinal) { i ->
                vm.editLauncher { it.copy(iconShape = IconShape.values()[i]) }
            }
            SettingsSwitch("Dinamik renk", "Duvar kağıdından renk al (Material You)", p.dynamicColor) { v -> vm.editLauncher { it.copy(dynamicColor = v) } }
            SettingsSwitch("Bildirim rozetleri", "Kapalıysa rozet gösterilmez. Bildirim erişimi gerekir", p.badges) { v -> vm.editLauncher { it.copy(badges = v) } }
        }
        SettingsGroup("Uygulama çekmecesi") {
            SettingsChoice("Kaydırma", listOf("Dikey", "Yatay sayfalı"), p.drawerMode.ordinal) { i ->
                vm.editLauncher { it.copy(drawerMode = DrawerMode.values()[i]) }
            }
            SettingsChoice("Sıralama", listOf("Alfabetik", "Kullanıma göre"), p.drawerSort.ordinal) { i ->
                vm.editLauncher { it.copy(drawerSort = DrawerSort.values()[i]) }
            }
            SettingsSwitch("Aramaya otomatik odaklan", "Çekmece açılınca klavye gelir", p.autoFocusSearch) { v -> vm.editLauncher { it.copy(autoFocusSearch = v) } }
            SettingsRow("Gizli uygulamalar", "${p.hidden.size} uygulama gizli", onClick = { go("hidden") })
        }
    }
}

@Composable
private fun HiddenPage(vm: SettingsViewModel, back: () -> Unit) {
    val p by vm.launcher.collectAsStateWithLifecycle()
    val pm = LocalContext.current.packageManager
    Page("Gizli uygulamalar", back) {
        if (p.hidden.isEmpty()) Text("Gizli uygulama yok. Çekmecede bir uygulamaya uzun basıp \"Gizle\"yi seç.", Modifier.padding(24.dp))
        SettingsGroup {
            p.hidden.sorted().forEach { key ->
                val pkg = key.substringBefore("/")
                val label = remember(pkg) { runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg) }
                SettingsRow(label, pkg, onClick = { vm.editLauncher { it.copy(hidden = it.hidden - key) } }) { Text("Göster") }
            }
        }
    }
}

@Composable
private fun PhonePage(host: SettingsHost, vm: SettingsViewModel, back: () -> Unit, go: (String) -> Unit) {
    val p by vm.phone.collectAsStateWithLifecycle()
    Page("Kanka Telefon", back) {
        SettingsGroup("Roller") {
            RoleRow(host, "Varsayılan arama uygulaması", Roles.DIALER)
            RoleRow(host, "Arama engelleme (çağrı filtreleme)", Roles.CALL_SCREENING)
            SettingsRow("Telefon izinleri", "Arama, kişiler, arama kaydı, bildirim", onClick = host::requestPerms)
        }
        SettingsGroup("Arama") {
            SettingsSwitch("Yakınlık sensörü", "Kulağa tutunca ekranı kapat", p.proximity) { v -> vm.editPhone { it.copy(proximity = v) } }
            SettingsRow("Engellenen numaralar", "${p.blocked.size} numara", onClick = { go("blocked") })
            SettingsRow("Hızlı arama", "2-9 tuşlarına uzun basınca ara", onClick = { go("speed") })
        }
        SettingsGroup("Sistem ayarları (Android)") {
            SettingsRow("Çağrı ayarları", "Yönlendirme, bekletme, VoLTE/Wi‑Fi çağrı", onClick = { host.open("android.telecom.action.SHOW_CALL_SETTINGS") })
            SettingsRow("Zil sesi ve titreşim", "Zil sesini sistem çalar", onClick = { host.open(Settings.ACTION_SOUND_SETTINGS) })
        }
    }
}

@Composable
private fun BlockedPage(vm: SettingsViewModel, back: () -> Unit) {
    val p by vm.phone.collectAsStateWithLifecycle()
    var add by remember { mutableStateOf(false) }
    Page("Engellenen numaralar", back) {
        SettingsGroup {
            SettingsRow("Numara ekle", onClick = { add = true })
            p.blocked.sorted().forEach { n ->
                SettingsRow(n, "Kaldırmak için dokun", onClick = { vm.editPhone { it.copy(blocked = it.blocked - n) } })
            }
        }
        Text("Engelleme için \"Arama engelleme\" rolü verilmiş olmalı.", Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
    }
    if (add) InputDialog("Numara engelle", hint = "+90…", onDone = { n -> if (n.isNotBlank()) vm.editPhone { it.copy(blocked = it.blocked + n) } }) { add = false }
}

@Composable
private fun SpeedDialPage(vm: SettingsViewModel, back: () -> Unit) {
    val p by vm.phone.collectAsStateWithLifecycle()
    var edit by remember { mutableStateOf<String?>(null) }
    Page("Hızlı arama", back) {
        SettingsGroup {
            ('2'..'9').forEach { d ->
                val k = d.toString()
                SettingsRow("$k tuşu", p.speedDial[k] ?: "Atanmamış", onClick = { edit = k })
            }
        }
    }
    edit?.let { k ->
        InputDialog("$k tuşuna numara ata", p.speedDial[k].orEmpty(), "Boş bırakırsan silinir",
            onDone = { n -> vm.editPhone { it.copy(speedDial = if (n.isBlank()) it.speedDial - k else it.speedDial + (k to n)) } }) { edit = null }
    }
}

@Composable
private fun KeyboardPage(host: SettingsHost, vm: SettingsViewModel, back: () -> Unit) {
    val p by vm.keyboard.collectAsStateWithLifecycle()
    val t = host.tick
    val enabled = remember(t) { host.imeEnabled() }
    val selected = remember(t) { host.imeSelected() }
    Page("Kanka Klavye", back) {
        SettingsGroup("Kurulum") {
            SettingsRow("1. Klavyeyi etkinleştir", if (enabled) "Etkin ✓" else "Sistem klavye ayarlarını aç", onClick = host::openImeSettings)
            SettingsRow("2. Klavyeyi seç", if (selected) "Kanka Klavye seçili ✓" else "Klavye seçiciyi aç", onClick = host::openImePicker)
        }
        SettingsGroup("Düzen") {
            SettingsChoice("Dil / düzen", listOf("Türkçe Q", "Türkçe F", "English"), p.layout.ordinal) { i -> vm.editKeyboard { it.copy(layout = KbLayout.values()[i]) } }
            SettingsSwitch("Sayı satırı", null, p.numberRow) { v -> vm.editKeyboard { it.copy(numberRow = v) } }
            SettingsStepper("Tuş yüksekliği", p.heightPct, 80, 130, 5, "%") { v -> vm.editKeyboard { it.copy(heightPct = v) } }
            SettingsChoice("Tek el modu", listOf("Kapalı", "Sol", "Sağ"), p.oneHanded.ordinal) { i -> vm.editKeyboard { it.copy(oneHanded = OneHanded.values()[i]) } }
        }
        SettingsGroup("Geri bildirim") {
            SettingsSwitch("Titreşim", null, p.haptics) { v -> vm.editKeyboard { it.copy(haptics = v) } }
            SettingsSwitch("Tuş sesi", null, p.sound) { v -> vm.editKeyboard { it.copy(sound = v) } }
        }
        SettingsGroup("Akıllı özellikler") {
            SettingsSwitch("Kelime önerileri", "Parola alanlarında hiçbir zaman çalışmaz", p.suggestions) { v -> vm.editKeyboard { it.copy(suggestions = v) } }
            SettingsSwitch("Pano geçmişi", "Yalnızca bellekte tutulur, hassas içerik kaydedilmez", p.clipboard) { v -> vm.editKeyboard { it.copy(clipboard = v) } }
            SettingsRow("Öğrenilen kelimeleri sil", onClick = { vm.clearLearned(); host.toast("Silindi") })
        }
    }
}

@Composable
private fun MessagesPage(host: SettingsHost, back: () -> Unit) {
    Page("Kanka Mesajlar", back) {
        SettingsGroup {
            RoleRow(host, "Varsayılan SMS uygulaması", Roles.SMS)
            SettingsRow("SMS izinleri", onClick = host::requestPerms)
        }
        Text("Varsayılan SMS uygulaması olmadan mesajlar okunur ve gönderilir, ancak gönderilen mesajlar sistem veritabanına yazılmaz.",
            Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun BridgesPage(host: SettingsHost, back: () -> Unit) {
    Page("Sistem köprüleri", back) {
        SettingsGroup("Android ayarları") {
            listOf(
                "Varsayılan uygulamalar" to Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
                "Ana ekran uygulaması" to Settings.ACTION_HOME_SETTINGS,
                "Bildirim erişimi (rozetler)" to Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                "Pil optimizasyonu" to Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                "Ekran" to Settings.ACTION_DISPLAY_SETTINGS,
                "Ses" to Settings.ACTION_SOUND_SETTINGS,
                "Erişilebilirlik" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
                "Uygulamalar" to Settings.ACTION_APPLICATION_SETTINGS,
                "Tüm sistem ayarları" to Settings.ACTION_SETTINGS,
            ).forEach { (t, a) -> SettingsRow(t, onClick = { host.open(a) }) }
        }
        KankaCard(Modifier.padding(16.dp).fillMaxWidth()) {
            Text("Hareket ve gezinme", style = MaterialTheme.typography.titleMedium)
            Text("• Ana ekranda yukarı kaydır: uygulama çekmecesi\n• Ana ekranda boşluğa uzun bas: widget, sayfa, duvar kağıdı\n" +
                "• Uygulamaya uzun bas: kısayollar ve eylemler (varsayılan ana ekran olunca)\n" +
                "• Durum çubuğu, kilit ekranı ve sistem hareketleri Android'e aittir; bir uygulama olarak değiştirilemez.",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
        }
        SettingsGroup("Stok uygulamaya dönüş") {
            SettingsRow("Varsayılan telefon/SMS/ana ekranı değiştir", "Sistem ekranında stok uygulamayı seç", onClick = { host.open(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) })
        }
    }
}

@Composable
private fun BackupPage(host: SettingsHost, back: () -> Unit) {
    Page("Yedekle / geri yükle", back) {
        SettingsGroup {
            SettingsRow("Yedek al", "Ana ekran düzeni, tüm ayarlar ve notlar tek JSON dosyası", onClick = host::exportBackup)
            SettingsRow("Yedekten geri yükle", "Mevcut notların yerine yedektekiler gelir", onClick = host::importBackup)
        }
        Text("Geri yüklemeden sonra launcher'ı yeniden açmak gerekebilir. Widget'lar cihaza özeldir ve geri yüklenmez.",
            Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun OnboardingPage(host: SettingsHost, back: () -> Unit) {
    val t = host.tick
    val imeEnabled = remember(t) { host.imeEnabled() }
    val imeSelected = remember(t) { host.imeSelected() }
    Page("Kurulum", back) {
        SettingsGroup("1 · İzinler") {
            SettingsRow("Tüm izinleri iste", "Telefon, kişiler, SMS, bildirim", onClick = host::requestPerms)
        }
        SettingsGroup("2 · Roller") {
            RoleRow(host, "Ana ekran", Roles.HOME)
            RoleRow(host, "Telefon", Roles.DIALER)
            RoleRow(host, "Arama engelleme", Roles.CALL_SCREENING)
            RoleRow(host, "SMS (isteğe bağlı)", Roles.SMS)
        }
        SettingsGroup("3 · Klavye") {
            SettingsRow("Etkinleştir", if (imeEnabled) "Tamam ✓" else "Sistem klavye ayarları", onClick = host::openImeSettings)
            SettingsRow("Seç", if (imeSelected) "Tamam ✓" else "Klavye seçici", onClick = host::openImePicker)
        }
        SettingsGroup("Root kısayolu (Magisk)") {
            SettingsRow("Rolleri ve klavyeyi root ile ata", "Onay ekranlarını atlar. Magisk izin penceresi çıkar", onClick = {
                host.rootDo("Root kurulumu") {
                    listOf(Roles.HOME, Roles.DIALER, Roles.CALL_SCREENING, Roles.SMS).joinToString("\n") { RootTools.grantRole(it) } +
                        "\n" + RootTools.enableIme()
                }
            })
        }
        Text("Geri dönüş yolu: Sistem > Varsayılan uygulamalar'dan stok Telefon/Mesajlar/Ana ekran'ı geri seçebilirsin.",
            Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall)
    }
}
