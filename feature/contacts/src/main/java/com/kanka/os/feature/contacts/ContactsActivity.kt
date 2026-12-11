package com.kanka.os.feature.contacts

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.common.*
import com.kanka.os.core.data.ContactsRepository
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.*
import com.kanka.os.core.model.ContactUi
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ContactsViewModel @Inject constructor(private val repo: ContactsRepository) : ViewModel() {
    val query = MutableStateFlow("")
    private val all = repo.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val list = combine(all, query) { l, q ->
        if (q.isBlank()) l else l.filter { it.name.contains(q, true) || it.number.orEmpty().contains(q) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(id: Long?, name: String, number: String) = viewModelScope.launch {
        runCatching { if (id == null) repo.create(name, number) else repo.update(id, name, number) }
    }
    fun delete(c: ContactUi) = viewModelScope.launch { runCatching { repo.delete(c.lookupKey) } }
    fun star(c: ContactUi) = viewModelScope.launch { runCatching { repo.setStarred(c.id, !c.starred) } }
}

private sealed interface Screen {
    data object List : Screen
    data class Detail(val c: ContactUi) : Screen
    data class Edit(val c: ContactUi?) : Screen
}

@AndroidEntryPoint
class ContactsActivity : ComponentActivity() {
    private val vm: ContactsViewModel by viewModels()
    @Inject lateinit var settings: SettingsRepository
    private val perm = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!Perms.all(this, Perms.contacts)) perm.launch(Perms.contacts)
        setContent {
            val dyn by settings.launcher.map { it.dynamicColor }.collectAsState(initial = true)
            KankaTheme(dynamic = dyn) { ContactsApp(vm, onCall = { CallPlacer.place(this, it) }, onSms = { startSafely(Nav.messages(it)) }) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContactsApp(vm: ContactsViewModel, onCall: (String) -> Unit, onSms: (String) -> Unit) {
    var screen by remember { mutableStateOf<Screen>(Screen.List) }
    val list by vm.list.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    BackHandler(screen != Screen.List) { screen = Screen.List }

    when (val s = screen) {
        Screen.List -> KankaScaffold("Kişiler", floating = {
            FloatingActionButton(onClick = { screen = Screen.Edit(null) }) { Icon(Icons.Default.Add, "Ekle") }
        }) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize()) {
                item {
                    TextField(q, { v: String -> vm.query.value = v }, singleLine = true, placeholder = { Text("Kişi ara") },
                        shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(16.dp, 4.dp),
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
                }
                val groups = list.groupBy { it.name.firstOrNull()?.uppercaseChar()?.toString() ?: "#" }
                groups.forEach { (h, cs) ->
                    stickyHeader {
                        Text(h, Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(24.dp, 6.dp),
                            color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    items(cs, key = { it.id }) { c ->
                        Row(Modifier.fillMaxWidth().kankaClick { screen = Screen.Detail(c) }.padding(20.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(c.name, 40)
                            Text(c.name, Modifier.padding(start = 16.dp).weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (c.starred) Text("★", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
        is Screen.Detail -> {
            val c = list.firstOrNull { it.id == s.c.id } ?: s.c
            var confirm by remember { mutableStateOf(false) }
            KankaScaffold(c.name, onBack = { screen = Screen.List }) { pad ->
                Column(Modifier.padding(pad).fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Avatar(c.name, 96)
                    Text(c.number ?: "Numara yok", Modifier.padding(top = 16.dp), fontSize = 20.sp)
                    Row(Modifier.padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        c.number?.let { n ->
                            Button(onClick = { onCall(n) }) { Text("Ara") }
                            FilledTonalButton(onClick = { onSms(n) }) { Text("Mesaj") }
                        }
                        FilledTonalButton(onClick = { screen = Screen.Edit(c) }) { Text("Düzenle") }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.star(c) }) { Text(if (c.starred) "★ Favoriden çıkar" else "☆ Favori yap") }
                        OutlinedButton(onClick = { confirm = true }) { Text("Sil") }
                    }
                }
            }
            if (confirm) AlertDialog(
                onDismissRequest = { confirm = false },
                title = { Text("${c.name} silinsin mi?") },
                confirmButton = { TextButton(onClick = { vm.delete(c); confirm = false; screen = Screen.List }) { Text("Sil") } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Vazgeç") } },
            )
        }
        is Screen.Edit -> {
            var name by remember { mutableStateOf(s.c?.name.orEmpty()) }
            var num by remember { mutableStateOf(s.c?.number.orEmpty()) }
            KankaScaffold(if (s.c == null) "Yeni kişi" else "Kişiyi düzenle", onBack = { screen = Screen.List }) { pad ->
                Column(Modifier.padding(pad).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Ad soyad") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(num, { num = it }, label = { Text("Telefon") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    KankaButton("Kaydet", Modifier.fillMaxWidth()) {
                        if (name.isNotBlank()) { vm.save(s.c?.id, name.trim(), num.trim()); screen = Screen.List }
                    }
                }
            }
        }
    }
}

@Composable
private fun Avatar(name: String, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase().ifBlank { "?" }, fontSize = (size / 2.4f).sp, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}
