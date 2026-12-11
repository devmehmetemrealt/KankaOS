package com.kanka.os.feature.dialer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.common.*
import com.kanka.os.core.data.ContactsRepository
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.*
import com.kanka.os.core.model.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DialerViewModel @Inject constructor(
    contacts: ContactsRepository,
    private val log: CallLogRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val input = MutableStateFlow("")
    val filter = MutableStateFlow(CallFilter.ALL)
    private val all = contacts.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val suggestions = combine(input, all) { n, l -> if (n.isEmpty()) emptyList() else l.filter { T9.matches(it, n) }.take(10) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val favorites = all.map { l -> l.filter { it.starred } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recents = filter.flatMapLatest { log.observe(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val phone = settings.phone.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PhonePrefs())

    fun key(k: String) { input.value += k }
    fun back() { input.value = input.value.dropLast(1) }
    fun set(s: String) { input.value = s }
    fun deleteLog(id: Long) = log.delete(id)
    fun block(number: String) = viewModelScope.launch { settings.updatePhone { it.copy(blocked = it.blocked + number) } }
}

@AndroidEntryPoint
class DialerActivity : ComponentActivity() {
    private val vm: DialerViewModel by viewModels()
    @Inject lateinit var roles: RoleHelper
    @Inject lateinit var settings: SettingsRepository
    private var roleHeld by mutableStateOf(false)
    private var permsOk by mutableStateOf(false)

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permsOk = Perms.all(this, Perms.phone)
    }
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        roleHeld = roles.held(Roles.DIALER)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent)
        permsOk = Perms.all(this, Perms.phone)
        if (!permsOk) permLauncher.launch(Perms.phone + Perms.notifications())
        setContent {
            val dyn by settings.launcher.map { it.dynamicColor }.collectAsState(initial = true)
            KankaTheme(dynamic = dyn) {
                DialerScreen(vm, roleHeld, permsOk,
                    onRequestRole = { roles.requestIntent(Roles.DIALER)?.let { roleLauncher.launch(it) } },
                    onRequestPerms = {
                        if (shouldShowRequestPermissionRationale(Perms.phone[1])) permLauncher.launch(Perms.phone + Perms.notifications())
                        else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    },
                    onCall = { CallPlacer.place(this, it) },
                    onSettings = { startSafely(Nav.settings("phone")) },
                    onMessage = { startSafely(Nav.messages(it)) })
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    override fun onResume() { super.onResume(); roleHeld = roles.held(Roles.DIALER); permsOk = Perms.all(this, Perms.phone) }

    private fun handle(i: Intent?) {
        val n = i?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
        if (!n.isNullOrBlank()) vm.set(n)
    }
}

private val SUB = mapOf("2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO", "7" to "PQRS", "8" to "TUV", "9" to "WXYZ", "1" to "", "0" to "+", "*" to "", "#" to "")

@Composable
fun DialerScreen(
    vm: DialerViewModel, roleHeld: Boolean, permsOk: Boolean,
    onRequestRole: () -> Unit, onRequestPerms: () -> Unit,
    onCall: (String) -> Unit, onSettings: () -> Unit, onMessage: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val input by vm.input.collectAsStateWithLifecycle()
    val sugg by vm.suggestions.collectAsStateWithLifecycle()
    val recents by vm.recents.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val favs by vm.favorites.collectAsStateWithLifecycle()
    val phone by vm.phone.collectAsStateWithLifecycle()

    KankaScaffold(
        title = "Telefon",
        actions = { IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Ayarlar") } },
        bottomBar = {
            NavigationBar {
                listOf("Tuş takımı" to Icons.Default.Phone, "Son aramalar" to Icons.Default.List, "Favoriler" to Icons.Default.Star)
                    .forEachIndexed { i, (t, ic) ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, t) }, label = { Text(t) })
                    }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (!permsOk) KankaCard(Modifier.padding(16.dp).fillMaxWidth()) {
                Text("Arama yapmak ve geçmişi görmek için telefon, kişiler ve arama kaydı izinleri gerekli.")
                TextButton(onClick = onRequestPerms) { Text("İzin ver") }
            }
            if (!roleHeld) KankaCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
                Text("Kanka Telefon henüz varsayılan arama uygulaması değil. Gelen aramalar stok arayüzle açılır.")
                TextButton(onClick = onRequestRole) { Text("Varsayılan yap") }
            }
            when (tab) {
                0 -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    LazyRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(sugg) { c ->
                            AssistChip(onClick = { onCall(c.number ?: return@AssistChip) }, label = { Text(c.name) })
                        }
                    }
                    Text(input.ifEmpty { " " }, fontSize = 36.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Keypad(onKey = vm::key, onLong = { k ->
                        val n = phone.speedDial[k]
                        if (!n.isNullOrBlank() && input.isEmpty()) onCall(n) else if (k == "0") vm.key("+")
                    })
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(56.dp))
                        FloatingActionButton(onClick = { if (input.isNotEmpty()) onCall(input) }, containerColor = Color(0xFF1E8E3E), contentColor = Color.White) {
                            Icon(Icons.Default.Call, "Ara")
                        }
                        TextButton(onClick = vm::back, modifier = Modifier.size(56.dp)) { Text("⌫", fontSize = 24.sp) }
                    }
                }
                1 -> Column(Modifier.fillMaxSize()) {
                    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(CallFilter.ALL to "Tümü", CallFilter.MISSED to "Cevapsız", CallFilter.OUTGOING to "Giden", CallFilter.INCOMING to "Gelen").forEach { (f, t) ->
                            FilterChip(selected = filter == f, onClick = { vm.filter.value = f }, label = { Text(t) })
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(recents, key = { it.id }) { e -> LogRow(e, onCall, onMessage, vm::deleteLog, vm::block) }
                    }
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    item { Text("Favoriler", Modifier.padding(20.dp, 12.dp), style = MaterialTheme.typography.titleMedium) }
                    items(favs, key = { it.id }) { c ->
                        SettingsRow(c.name, c.number, onClick = { c.number?.let(onCall) })
                    }
                    item { Text("Hızlı arama (2-9)", Modifier.padding(20.dp, 16.dp), style = MaterialTheme.typography.titleMedium) }
                    items(phone.speedDial.entries.sortedBy { it.key }.toList()) { (k, v) -> SettingsRow("$k  →  $v", onClick = { onCall(v) }) }
                    item { Text("Hızlı arama numaralarını Ayarlar > Telefon bölümünden düzenleyebilirsin.", Modifier.padding(20.dp), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
private fun Keypad(onKey: (String) -> Unit, onLong: (String) -> Unit) {
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#")).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            row.forEach { k ->
                Column(
                    Modifier.weight(1f).height(66.dp).kankaClick(onLong = { onLong(k) }) { onKey(k) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(k, fontSize = 28.sp)
                    Text(SUB[k].orEmpty(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun LogRow(e: CallLogEntry, onCall: (String) -> Unit, onMessage: (String) -> Unit, onDelete: (Long) -> Unit, onBlock: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val sym = when (e.type) { 3 -> "↙✕"; 2 -> "↗"; else -> "↙" }
    val color = if (e.type == 3) Color(0xFFD93025) else MaterialTheme.colorScheme.onSurfaceVariant
    Box {
        Row(Modifier.fillMaxWidth().kankaClick(onLong = { menu = true }) { onCall(e.number) }.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.name ?: e.number.ifBlank { "Bilinmeyen" }, style = MaterialTheme.typography.bodyLarge, color = if (e.type == 3) color else Color.Unspecified)
                Text("$sym  ${DateUtils.getRelativeTimeSpanString(e.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}",
                    style = MaterialTheme.typography.bodySmall, color = color)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Mesaj gönder") }, onClick = { menu = false; onMessage(e.number) })
            DropdownMenuItem(text = { Text("Numarayı engelle") }, onClick = { menu = false; onBlock(e.number) })
            DropdownMenuItem(text = { Text("Kaydı sil") }, onClick = { menu = false; onDelete(e.id) })
        }
    }
}
