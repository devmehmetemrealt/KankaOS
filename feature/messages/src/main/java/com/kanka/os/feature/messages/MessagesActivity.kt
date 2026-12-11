package com.kanka.os.feature.messages

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.common.*
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.*
import com.kanka.os.core.model.SmsMsg
import com.kanka.os.core.model.SmsThread
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MessagesViewModel @Inject constructor(private val repo: SmsRepository) : ViewModel() {
    val threads: StateFlow<List<SmsThread>> = repo.changes().map { repo.threads() }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun messages(threadId: Long): Flow<List<SmsMsg>> = repo.changes().map { repo.messages(threadId) }.flowOn(Dispatchers.IO)
    fun markRead(id: Long) = viewModelScope.launch(Dispatchers.IO) { repo.markRead(id) }
    fun send(to: String, body: String, onError: () -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        runCatching { repo.send(to, body) }.onFailure { onError() }
    }
}

private sealed interface Screen {
    data object List : Screen
    data class Thread(val t: SmsThread) : Screen
    data class New(val to: String, val body: String) : Screen
}

@AndroidEntryPoint
class MessagesActivity : ComponentActivity() {
    private val vm: MessagesViewModel by viewModels()
    @Inject lateinit var roles: RoleHelper
    @Inject lateinit var settings: SettingsRepository
    private var smsHeld by mutableStateOf(false)
    private var start by mutableStateOf<Screen>(Screen.List)

    private val perm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { smsHeld = roles.held(Roles.SMS) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!Perms.all(this, Perms.sms)) perm.launch(Perms.sms + Perms.notifications())
        handle(intent)
        setContent {
            val dyn by settings.launcher.map { it.dynamicColor }.collectAsState(initial = true)
            KankaTheme(dynamic = dyn) {
                MessagesApp(vm, start, smsHeld, onRole = { roles.requestIntent(Roles.SMS)?.let { roleLauncher.launch(it) } },
                    toast = { android.widget.Toast.makeText(this, it, android.widget.Toast.LENGTH_SHORT).show() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }
    override fun onResume() { super.onResume(); smsHeld = roles.held(Roles.SMS) }

    private fun handle(i: Intent?) {
        val to = i?.getStringExtra("address") ?: i?.data?.takeIf { it.scheme in listOf("sms", "smsto", "mms", "mmsto") }?.schemeSpecificPart
        val body = i?.getStringExtra("sms_body") ?: i?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        if (to != null || body.isNotBlank()) start = Screen.New(to.orEmpty(), body)
    }
}

@Composable
private fun MessagesApp(vm: MessagesViewModel, initial: Screen, smsHeld: Boolean, onRole: () -> Unit, toast: (String) -> Unit) {
    var screen by remember(initial) { mutableStateOf(initial) }
    val threads by vm.threads.collectAsStateWithLifecycle()
    BackHandler(screen != Screen.List) { screen = Screen.List }

    when (val s = screen) {
        Screen.List -> KankaScaffold("Mesajlar", floating = {
            FloatingActionButton(onClick = { screen = Screen.New("", "") }) { Icon(Icons.Default.Add, "Yeni mesaj") }
        }) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize()) {
                if (!smsHeld) item {
                    KankaCard(Modifier.padding(16.dp).fillMaxWidth()) {
                        Text("Kanka Mesajlar varsayılan SMS uygulaması değil. Gelen mesajlar stok uygulamaya düşer.")
                        TextButton(onClick = onRole) { Text("Varsayılan yap") }
                    }
                }
                items(threads, key = { it.threadId }) { t ->
                    Row(Modifier.fillMaxWidth().kankaClick { vm.markRead(t.threadId); screen = Screen.Thread(t) }.padding(20.dp, 12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(t.name ?: t.address, fontWeight = if (t.unread > 0) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.bodyLarge)
                            Text(t.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(DateUtils.getRelativeTimeSpanString(t.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(), style = MaterialTheme.typography.labelSmall)
                            if (t.unread > 0) Text("● ${t.unread}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        is Screen.Thread -> {
            val msgs by remember(s.t.threadId) { vm.messages(s.t.threadId) }.collectAsStateWithLifecycle(emptyList())
            var text by remember { mutableStateOf("") }
            KankaScaffold(s.t.name ?: s.t.address, onBack = { screen = Screen.List }) { pad ->
                Column(Modifier.padding(pad).fillMaxSize().imePadding()) {
                    LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(msgs.reversed(), key = { it.id }) { m ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = if (m.outgoing) Alignment.CenterEnd else Alignment.CenterStart) {
                                Text(m.body, Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(20.dp))
                                    .background(if (m.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(12.dp, 8.dp))
                            }
                        }
                    }
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextField(text, { text = it }, Modifier.weight(1f), placeholder = { Text("Mesaj") }, shape = RoundedCornerShape(28.dp),
                            colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
                        IconButton(onClick = {
                            if (text.isNotBlank()) { vm.send(s.t.address, text.trim()) { toast("Gönderilemedi (izin?)") }; text = "" }
                        }) { Icon(Icons.AutoMirrored.Filled.Send, "Gönder") }
                    }
                }
            }
        }
        is Screen.New -> {
            var to by remember(s) { mutableStateOf(s.to) }
            var body by remember(s) { mutableStateOf(s.body) }
            KankaScaffold("Yeni mesaj", onBack = { screen = Screen.List }) { pad ->
                Column(Modifier.padding(pad).padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(to, { to = it }, label = { Text("Kime (numara)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(body, { body = it }, label = { Text("Mesaj") }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
                    KankaButton("Gönder", Modifier.fillMaxWidth()) {
                        if (to.isNotBlank() && body.isNotBlank()) {
                            vm.send(to.trim(), body.trim()) { toast("Gönderilemedi (izin?)") }
                            screen = Screen.List
                        }
                    }
                }
            }
        }
    }
}
