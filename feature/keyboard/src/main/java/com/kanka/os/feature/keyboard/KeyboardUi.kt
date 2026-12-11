package com.kanka.os.feature.keyboard

import android.view.SoundEffectConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanka.os.core.common.keyTap
import com.kanka.os.core.designsystem.kankaClick
import com.kanka.os.core.model.KeyboardPrefs
import com.kanka.os.core.model.OneHanded
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class KbActions(
    val onGlobe: () -> Unit,
    val onGlobeLong: () -> Unit,
    val onOneHanded: (OneHanded) -> Unit,
)

@Composable
fun RowScope.KeyBox(
    label: String,
    height: Dp,
    weight: Float = 1f,
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: Color = MaterialTheme.colorScheme.onSurface,
    fontSize: TextUnit = 20.sp,
    repeat: Boolean = false,
    onLong: (() -> Unit)? = null,
    feedback: () -> Unit,
    onTap: () -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    val fb by rememberUpdatedState(feedback)
    Box(
        Modifier.weight(weight).padding(2.5.dp).height(height).clip(RoundedCornerShape(10.dp))
            .background(if (pressed) content.copy(alpha = 0.25f).compositeOver(container) else container)
            .pointerInput(repeat) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        fb()
                        if (repeat) {
                            tap()
                            coroutineScope {
                                val j = launch { delay(380); while (true) { tap(); delay(45) } }
                                tryAwaitRelease()
                                j.cancel()
                            }
                        } else tryAwaitRelease()
                        pressed = false
                    },
                    onTap = if (repeat) null else ({ _: Offset -> tap() }),
                    onLongPress = { long?.invoke() },
                )
            },
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = fontSize, color = content, maxLines = 1, overflow = TextOverflow.Clip) }
}

@Composable
fun KeyboardRoot(engine: KeyboardEngine, prefs: KeyboardPrefs, clip: ClipboardStore, actions: KbActions) {
    val st by engine.state.collectAsState()
    val view = LocalView.current
    val feedback: () -> Unit = {
        if (prefs.haptics) view.keyTap()
        if (prefs.sound) view.playSoundEffect(SoundEffectConstants.CLICK)
    }
    val h = (46 * prefs.heightPct / 100f).dp

    val body: @Composable () -> Unit = {
        Column {
            Strip(st, engine, prefs, actions)
            when (st.layer) {
                Layer.ALPHA -> AlphaKeys(st, engine, prefs, h, feedback, actions)
                Layer.SYM1, Layer.SYM2 -> SymbolKeys(st, engine, h, feedback)
                Layer.NUMERIC -> NumericKeys(st, engine, h, feedback)
                Layer.EMOJI -> EmojiPanel(engine, h, feedback)
                Layer.CLIP -> ClipPanel(engine, clip, prefs, h)
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        when (prefs.oneHanded) {
            OneHanded.OFF -> Box(Modifier.padding(4.dp)) { body() }
            else -> {
                val left = prefs.oneHanded == OneHanded.LEFT
                Row(Modifier.padding(4.dp)) {
                    if (!left) SideBar(prefs, actions)
                    Box(Modifier.weight(0.84f)) { body() }
                    if (left) SideBar(prefs, actions)
                }
            }
        }
    }
}

@Composable
private fun RowScope.SideBar(prefs: KeyboardPrefs, actions: KbActions) {
    Column(Modifier.weight(0.16f).fillMaxHeight(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("⇆", fontSize = 22.sp, modifier = Modifier.kankaClick {
            actions.onOneHanded(if (prefs.oneHanded == OneHanded.LEFT) OneHanded.RIGHT else OneHanded.LEFT)
        }.padding(12.dp))
        Text("⤢", fontSize = 22.sp, modifier = Modifier.kankaClick { actions.onOneHanded(OneHanded.OFF) }.padding(12.dp))
    }
}

@Composable
private fun Strip(st: KbState, engine: KeyboardEngine, prefs: KeyboardPrefs, actions: KbActions) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("📋", Modifier.kankaClick { engine.setLayer(if (st.layer == Layer.CLIP) Layer.ALPHA else Layer.CLIP) }.padding(horizontal = 12.dp, vertical = 6.dp))
        Text("😊", Modifier.kankaClick { engine.setLayer(if (st.layer == Layer.EMOJI) Layer.ALPHA else Layer.EMOJI) }.padding(horizontal = 8.dp, vertical = 6.dp))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (st.sensitive) Text("🔒 Gizli alan: öneri ve geçmiş kapalı", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else st.suggestions.forEach { w ->
                Text(w, maxLines = 1, modifier = Modifier.kankaClick { engine.pick(w) }.padding(horizontal = 8.dp, vertical = 8.dp))
            }
        }
        Text("◧", Modifier.kankaClick {
            actions.onOneHanded(if (prefs.oneHanded == OneHanded.OFF) OneHanded.RIGHT else OneHanded.OFF)
        }.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun AlphaKeys(st: KbState, engine: KeyboardEngine, prefs: KeyboardPrefs, h: Dp, fb: () -> Unit, actions: KbActions) {
    val rows = Layouts.alpha(prefs.layout)
    val primary = MaterialTheme.colorScheme.primary
    fun disp(c: String) = if (st.shift != Shift.OFF) c.uppercase(engine.locale) else c
    Column {
        if (prefs.numberRow) Row(Modifier.fillMaxWidth()) {
            "1234567890".forEach { d -> KeyBox(d.toString(), h * 0.85f, fontSize = 17.sp, feedback = fb) { engine.type(d.toString()) } }
        }
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth()) {
                val pad = ((10 - r.length) / 2f).coerceAtLeast(0f)
                if (i == 2) KeyBox(when (st.shift) { Shift.OFF -> "⇧"; Shift.ONCE -> "⬆"; Shift.LOCK -> "⇪" }, h, 1.5f,
                    container = if (st.shift != Shift.OFF) primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    feedback = fb) { engine.toggleShift() }
                else if (pad > 0f) Spacer(Modifier.weight(pad))
                r.forEachIndexed { j, ch ->
                    val c = ch.toString()
                    val alt = if (!prefs.numberRow && i == 0 && j < 10) "1234567890"[j].toString() else Layouts.alts[c]
                    KeyBox(disp(c), h, onLong = alt?.let { a -> { engine.type(if (st.shift != Shift.OFF) a.uppercase(engine.locale) else a) } }, feedback = fb) { engine.type(c) }
                }
                if (i == 2) KeyBox("⌫", h, 1.5f, container = MaterialTheme.colorScheme.surfaceContainerHighest, repeat = true, feedback = fb) { engine.backspace() }
                else if (pad > 0f) Spacer(Modifier.weight(pad))
            }
        }
        BottomRow(st, engine, h, fb, actions, "?123") { engine.setLayer(Layer.SYM1) }
    }
}

@Composable
private fun BottomRow(st: KbState, engine: KeyboardEngine, h: Dp, fb: () -> Unit, actions: KbActions?, toggleLabel: String, onToggle: () -> Unit) {
    val hi = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(Modifier.fillMaxWidth()) {
        KeyBox(toggleLabel, h, 1.3f, container = hi, fontSize = 16.sp, feedback = fb, onTap = onToggle)
        if (actions != null) KeyBox("🌐", h, 1f, container = hi, onLong = actions.onGlobeLong, feedback = fb) { actions.onGlobe() }
        when (st.field) {
            FieldKind.EMAIL -> KeyBox("@", h, feedback = fb) { engine.type("@") }
            FieldKind.URL -> KeyBox("/", h, feedback = fb) { engine.type("/") }
            else -> KeyBox(",", h, feedback = fb) { engine.type(",") }
        }
        SpaceKey(h, engine, fb)
        KeyBox(".", h, feedback = fb) { engine.type(".") }
        if (st.field == FieldKind.EMAIL || st.field == FieldKind.URL) KeyBox(".com", h, 1.2f, fontSize = 14.sp, feedback = fb) { engine.type(".com") }
        KeyBox(st.actionLabel, h, 1.5f, container = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary,
            fontSize = 16.sp, feedback = fb) { engine.enter() }
    }
}

/** Boşluk tuşu: dokun = boşluk, yatay sürükle = imleç hareketi. */
@Composable
private fun RowScope.SpaceKey(h: Dp, engine: KeyboardEngine, fb: () -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val base = MaterialTheme.colorScheme.surfaceContainer
    Box(
        Modifier.weight(4f).padding(2.5.dp).height(h).clip(RoundedCornerShape(10.dp))
            .background(if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f).compositeOver(base) else base)
            .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; fb(); tryAwaitRelease(); pressed = false }, onTap = { engine.space() }) }
            .pointerInput(Unit) {
                var acc = 0f
                detectHorizontalDragGestures(onDragStart = { acc = 0f }) { _, d ->
                    acc += d
                    val step = 28f
                    while (acc > step) { engine.moveCursor(1); acc -= step }
                    while (acc < -step) { engine.moveCursor(-1); acc += step }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Text("Kanka", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun SymbolKeys(st: KbState, engine: KeyboardEngine, h: Dp, fb: () -> Unit) {
    val rows = if (st.layer == Layer.SYM1) Layouts.sym1 else Layouts.sym2
    val hi = MaterialTheme.colorScheme.surfaceContainerHighest
    Column {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth()) {
                if (i == 2) KeyBox(if (st.layer == Layer.SYM1) "=\\<" else "1/2", h, 1.5f, container = hi, fontSize = 15.sp, feedback = fb) {
                    engine.setLayer(if (st.layer == Layer.SYM1) Layer.SYM2 else Layer.SYM1)
                }
                r.forEach { ch -> KeyBox(ch.toString(), h, feedback = fb) { engine.type(ch.toString()) } }
                if (i == 2) KeyBox("⌫", h, 1.5f, container = hi, repeat = true, feedback = fb) { engine.backspace() }
            }
        }
        BottomRow(st, engine, h, fb, null, "ABC") { engine.setLayer(Layer.ALPHA) }
    }
}

@Composable
private fun NumericKeys(st: KbState, engine: KeyboardEngine, h: Dp, fb: () -> Unit) {
    val hi = MaterialTheme.colorScheme.surfaceContainerHighest
    val rows = listOf("123", "456", "789", if (st.field == FieldKind.PHONE) "*0#" else ",0.")
    val right = listOf("⌫", if (st.field == FieldKind.PHONE) "+" else "-", "␣", st.actionLabel)
    Column {
        rows.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth()) {
                r.forEach { ch ->
                    KeyBox(ch.toString(), h * 1.1f, fontSize = 24.sp,
                        onLong = if (ch == '0' && st.field == FieldKind.PHONE) ({ engine.type("+") }) else null, feedback = fb) { engine.type(ch.toString()) }
                }
                val k = right[i]
                KeyBox(k, h * 1.1f, container = if (i == 3) MaterialTheme.colorScheme.primary else hi,
                    content = if (i == 3) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    repeat = i == 0, fontSize = 18.sp, feedback = fb) {
                    when (i) { 0 -> engine.backspace(); 2 -> engine.space(); 3 -> engine.enter(); else -> engine.type(k) }
                }
            }
        }
    }
}

@Composable
private fun EmojiPanel(engine: KeyboardEngine, h: Dp, fb: () -> Unit) {
    var cat by remember { mutableIntStateOf(0) }
    val hi = MaterialTheme.colorScheme.surfaceContainerHighest
    Column {
        LazyVerticalGrid(GridCells.Fixed(8), Modifier.fillMaxWidth().height(h * 3.2f)) {
            items(Emoji.cats[cat].second) { e -> Text(e, fontSize = 24.sp, modifier = Modifier.kankaClick { fb(); engine.commit(e) }.padding(6.dp)) }
        }
        Row(Modifier.fillMaxWidth()) {
            KeyBox("ABC", h, 1.3f, container = hi, fontSize = 15.sp, feedback = fb) { engine.setLayer(Layer.ALPHA) }
            Emoji.cats.forEachIndexed { i, (icon, _) ->
                KeyBox(icon, h, container = if (i == cat) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
                    fontSize = 18.sp, feedback = fb) { cat = i }
            }
            KeyBox("⌫", h, 1.3f, container = hi, repeat = true, feedback = fb) { engine.backspace() }
        }
    }
}

@Composable
private fun ClipPanel(engine: KeyboardEngine, clip: ClipboardStore, prefs: KeyboardPrefs, h: Dp) {
    val items by clip.items.collectAsState()
    Column(Modifier.fillMaxWidth().height(h * 5f)) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ABC", Modifier.kankaClick { engine.setLayer(Layer.ALPHA) }.padding(8.dp))
            Spacer(Modifier.weight(1f))
            Text("Panoyu temizle", Modifier.kankaClick { clip.clear() }.padding(8.dp), color = MaterialTheme.colorScheme.primary)
        }
        if (!prefs.clipboard) Text("Pano geçmişi ayarlardan kapalı.", Modifier.padding(16.dp))
        else if (items.isEmpty()) Text("Henüz kopyalanan bir şey yok. Hassas içerikler asla kaydedilmez.", Modifier.padding(16.dp))
        else LazyColumn {
            items(items) { t ->
                Text(t, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                    .kankaClick(onLong = { clip.remove(t) }) { engine.commit(t) }.padding(12.dp))
            }
        }
    }
}
