package com.kanka.os.feature.dialer

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.common.Nav
import com.kanka.os.core.designsystem.KankaTheme
import com.kanka.os.core.designsystem.kankaClick
import com.kanka.os.core.model.*
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class InCallViewModel @Inject constructor(private val repo: CallRepository) : ViewModel() {
    val calls = repo.callsFlow
    val audio = repo.audio
    fun answer(id: String) = repo.answer(id)
    fun decline(id: String, sms: String? = null) = repo.decline(id, sms)
    fun end(id: String) = repo.end(id)
    fun hold(id: String, on: Boolean) = repo.hold(id, on)
    fun merge(id: String) = repo.merge(id)
    fun mute(on: Boolean) = repo.mute(on)
    fun route(r: AudioRouteUi) = repo.route(r)
    fun dtmf(id: String, c: Char) = viewModelScope.launch { repo.dtmfStart(id, c); delay(140); repo.dtmfStop(id) }
}

@AndroidEntryPoint
class InCallActivity : ComponentActivity() {
    private val vm: InCallViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        handleAnswer(intent)
        setContent {
            val calls by vm.calls.collectAsStateWithLifecycle()
            val audio by vm.audio.collectAsStateWithLifecycle()
            var seen by remember { mutableStateOf(false) }
            if (calls.isNotEmpty()) seen = true
            LaunchedEffect(calls.isEmpty(), seen) { if (seen && calls.isEmpty()) { delay(1200); finish() } }
            KankaTheme(dark = true) {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF0B0D12)) {
                    if (calls.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Arama sonlandı", color = Color.White, fontSize = 20.sp)
                    } else InCallContent(calls, audio, vm,
                        onAnswered = { (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null) },
                        onAddCall = { startActivity(Nav.dialer()) })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAnswer(intent)
    }

    private fun handleAnswer(i: Intent?) {
        i?.getStringExtra("answer")?.let {
            vm.answer(it)
            (getSystemService(KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)
        }
    }
}

private fun fmt(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

@Composable
private fun InCallContent(calls: List<CallUi>, audio: AudioUi, vm: InCallViewModel, onAnswered: () -> Unit, onAddCall: () -> Unit) {
    val ringing = calls.firstOrNull { it.state == CallStateUi.RINGING }
    val primary = ringing ?: calls.firstOrNull { it.state == CallStateUi.ACTIVE || it.state == CallStateUi.DIALING || it.state == CallStateUi.CONNECTING } ?: calls.first()
    val others = calls.filter { it.id != primary.id }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    var keypad by remember { mutableStateOf(false) }
    var routeDialog by remember { mutableStateOf(false) }
    var smsDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        others.forEach { o ->
            Surface(Modifier.fillMaxWidth().padding(bottom = 8.dp).kankaClick { if (o.state == CallStateUi.HOLDING) { vm.hold(o.id, false) } },
                shape = MaterialTheme.shapes.large, color = Color(0xFF1A1E27)) {
                Text("${o.name ?: o.number} · ${if (o.state == CallStateUi.HOLDING) "Beklemede, dokun: geri al" else o.state.name}",
                    color = Color.White, modifier = Modifier.padding(14.dp))
            }
        }
        Spacer(Modifier.height(32.dp))
        Box(Modifier.size(104.dp).clip(CircleShape).background(Color(0xFF2A3F9E)), contentAlignment = Alignment.Center) {
            Text((primary.name ?: primary.number).take(1).uppercase().ifBlank { "?" }, color = Color.White, fontSize = 44.sp)
        }
        Text(primary.name ?: primary.number.ifBlank { "Bilinmeyen numara" }, color = Color.White, fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 20.dp))
        if (primary.name != null) Text(primary.number, color = Color(0xFF9AA3B2), fontSize = 16.sp)
        Text(
            when (primary.state) {
                CallStateUi.RINGING -> "Gelen arama"
                CallStateUi.DIALING, CallStateUi.CONNECTING -> "Aranıyor…"
                CallStateUi.ACTIVE -> fmt(now - primary.connectTimeMs)
                CallStateUi.HOLDING -> "Beklemede"
                CallStateUi.DISCONNECTING, CallStateUi.DISCONNECTED -> "Arama sonlandı"
                else -> ""
            },
            color = Color(0xFF9AA3B2), fontSize = 18.sp, modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.weight(1f))

        if (primary.state == CallStateUi.RINGING) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundBtn("✕", "Reddet", Color(0xFFD93025)) { vm.decline(primary.id) }
                RoundBtn("✆", "Yanıtla", Color(0xFF1E8E3E)) { vm.answer(primary.id); onAnswered() }
            }
            TextButton(onClick = { smsDialog = true }) { Text("SMS ile reddet", color = Color.White) }
        } else {
            if (keypad) {
                listOf("123", "456", "789", "*0#").forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        r.forEach { ch -> TextButton(onClick = { vm.dtmf(primary.id, ch) }) { Text(ch.toString(), color = Color.White, fontSize = 26.sp) } }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle(if (audio.muted) "🔇" else "🎤", "Sessiz", audio.muted) { vm.mute(!audio.muted) }
                    Toggle("🔊", when (audio.route) { AudioRouteUi.SPEAKER -> "Hoparlör"; AudioRouteUi.BLUETOOTH -> "Bluetooth"; AudioRouteUi.WIRED -> "Kulaklık"; else -> "Ahize" },
                        audio.route != AudioRouteUi.EARPIECE) { routeDialog = true }
                    Toggle("⏸", "Beklet", primary.state == CallStateUi.HOLDING) { if (primary.canHold) vm.hold(primary.id, primary.state != CallStateUi.HOLDING) }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle("＋", "Arama ekle", false, onAddCall)
                    Toggle("⇄", "Birleştir", false) { if (primary.canMerge) vm.merge(primary.id) }
                    Toggle("⌗", "Tuş takımı", false) { keypad = true }
                }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (keypad) TextButton(onClick = { keypad = false }) { Text("Gizle", color = Color.White) }
                RoundBtn("✕", "Bitir", Color(0xFFD93025)) { vm.end(primary.id) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (routeDialog) AlertDialog(
        onDismissRequest = { routeDialog = false },
        confirmButton = {},
        title = { Text("Ses çıkışı") },
        text = {
            Column {
                buildList {
                    add(AudioRouteUi.EARPIECE to "Ahize"); add(AudioRouteUi.SPEAKER to "Hoparlör")
                    if (audio.hasBluetooth) add(AudioRouteUi.BLUETOOTH to "Bluetooth")
                    if (audio.hasWired) add(AudioRouteUi.WIRED to "Kulaklık")
                }.forEach { (r, t) ->
                    Text((if (audio.route == r) "● " else "○ ") + t, Modifier.fillMaxWidth().kankaClick { vm.route(r); routeDialog = false }.padding(14.dp))
                }
            }
        },
    )
    if (smsDialog) AlertDialog(
        onDismissRequest = { smsDialog = false },
        confirmButton = {},
        title = { Text("SMS ile reddet") },
        text = {
            Column {
                listOf("Şu an konuşamam, sonra arayacağım.", "Toplantıdayım, daha sonra arayabilir misin?", "Yoldayım, birazdan dönerim.").forEach { m ->
                    Text(m, Modifier.fillMaxWidth().kankaClick { vm.decline(primary.id, m); smsDialog = false }.padding(14.dp))
                }
            }
        },
    )
}

@Composable
private fun RoundBtn(icon: String, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(color).kankaClick(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(icon, color = Color.White, fontSize = 28.sp)
        }
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Toggle(icon: String, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(if (active) Color.White else Color(0xFF222733)).kankaClick(onClick = onClick),
            contentAlignment = Alignment.Center) {
            Text(icon, color = if (active) Color.Black else Color.White, fontSize = 24.sp)
        }
        Text(label, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
