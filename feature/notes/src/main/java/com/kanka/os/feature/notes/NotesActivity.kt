package com.kanka.os.feature.notes

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.data.NoteDao
import com.kanka.os.core.data.NoteEntity
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class NotesViewModel @Inject constructor(private val dao: NoteDao, @ApplicationContext private val ctx: Context) : ViewModel() {
    val query = MutableStateFlow("")
    private val all = dao.observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notes = combine(all, query) { l, q ->
        if (q.isBlank()) l else l.filter { it.title.contains(q, true) || it.body.contains(q, true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(n: NoteEntity) = viewModelScope.launch {
        if (n.title.isBlank() && n.body.isBlank()) { if (n.id != 0L) dao.delete(n) }
        else dao.upsert(n.copy(updatedAt = System.currentTimeMillis()))
        NoteWidgetProvider.refresh(ctx)
    }
    fun delete(n: NoteEntity) = viewModelScope.launch { if (n.id != 0L) dao.delete(n); NoteWidgetProvider.refresh(ctx) }
}

@AndroidEntryPoint
class NotesActivity : ComponentActivity() {
    private val vm: NotesViewModel by viewModels()
    @javax.inject.Inject lateinit var settings: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val startNew = intent.getBooleanExtra("new", false)
        setContent {
            val dyn by settings.launcher.map { it.dynamicColor }.collectAsState(initial = true)
            KankaTheme(dynamic = dyn) { NotesApp(vm, startNew) }
        }
    }
}

@Composable
private fun NotesApp(vm: NotesViewModel, startNew: Boolean) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    val q by vm.query.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<NoteEntity?>(if (startNew) NoteEntity(title = "", body = "", updatedAt = 0) else null) }

    val cur = editing
    if (cur == null) {
        KankaScaffold("Notlar", floating = {
            FloatingActionButton(onClick = { editing = NoteEntity(title = "", body = "", updatedAt = 0) }) { Icon(Icons.Default.Add, "Yeni not") }
        }) { pad ->
            LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TextField(q, { vm.query.value = it }, singleLine = true, placeholder = { Text("Notlarda ara") }, modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent))
                }
                items(notes, key = { it.id }) { n ->
                    KankaCard(Modifier.fillMaxWidth().kankaClick(onLong = { vm.save(n.copy(pinned = !n.pinned)) }) { editing = n }) {
                        Text((if (n.pinned) "📌 " else "") + n.title.ifBlank { "Başlıksız" }, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        if (n.body.isNotBlank()) Text(n.body, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                }
                item { Text("Sabitlemek için nota uzun bas.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
            }
        }
    } else {
        var title by remember(cur.id) { mutableStateOf(cur.title) }
        var body by remember(cur.id) { mutableStateOf(cur.body) }
        val close = { vm.save(cur.copy(title = title, body = body)); editing = null }
        BackHandler { close() }
        KankaScaffold("Not", onBack = { close() }, actions = {
            IconButton(onClick = { vm.delete(cur); editing = null }) { Icon(Icons.Default.Delete, "Sil") }
        }) { pad ->
            Column(Modifier.padding(pad).fillMaxSize().padding(16.dp).imePadding()) {
                TextField(title, { title = it }, placeholder = { Text("Başlık") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent))
                TextField(body, { body = it }, placeholder = { Text("Not yaz…") }, modifier = Modifier.fillMaxWidth().weight(1f),
                    colors = TextFieldDefaults.colors(focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent))
            }
        }
    }
}
