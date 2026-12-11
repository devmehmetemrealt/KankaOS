package com.kanka.os.feature.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import com.kanka.os.core.designsystem.kankaClick
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kanka.os.core.model.AppEntry
import com.kanka.os.core.model.DrawerMode

/** One UI tarzı: büyük üst başlık, başparmak bölgesinde (altta) arama alanı. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DrawerScreen(vm: LauncherViewModel, ui: LauncherUi) {
    val prefs = ui.prefs
    val focus = remember { FocusRequester() }
    val iconSize = (52 * prefs.iconScalePct / 100f).dp
    val folders = ui.layout.pages.flatten().filterIsInstance<com.kanka.os.core.model.HomeItem.Folder>()

    LaunchedEffect(Unit) { if (prefs.autoFocusSearch) runCatching { focus.requestFocus() } }

    @Composable
    fun Cell(e: AppEntry) {
        val acts = buildList<Pair<String, () -> Unit>> {
            add("Ana ekrana ekle" to { vm.addToHome(e) })
            add((if (e.key in prefs.dock) "Dock'tan çıkar" else "Dock'a ekle") to { vm.toggleDock(e) })
            add("Yeni klasöre ekle" to { vm.newFolder(e) })
            folders.forEach { f -> add("Klasör: ${f.name}" to { vm.addToFolder(f.id, e) }) }
            add("Gizle" to { vm.hide(e) })
        }
        AppCell(e, prefs.iconShape, iconSize, ui.badges[e.pkg] ?: 0, { vm.shortcutRows(e) }, acts,
            labelColor = MaterialTheme.colorScheme.onBackground) { vm.launch(e) }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f)).statusBarsPadding()) {
        // Başlık satırı: "Kapat" düğmesi + bu satırdan aşağı kaydırınca çekmece kapanır.
        Row(
            Modifier.fillMaxWidth().pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f },
                    onDragEnd = { if (dy > 100f) vm.setDrawer(false) },
                    onVerticalDrag = { _, d -> dy += d },
                )
            }.padding(start = 24.dp, top = 20.dp, end = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Uygulamalar", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            Text("⌄ Kapat", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(androidx.compose.foundation.shape.CircleShape)
                    .kankaClick { vm.setDrawer(false) }.padding(horizontal = 16.dp, vertical = 12.dp))
        }
        Box(Modifier.weight(1f)) {
            if (prefs.drawerMode == DrawerMode.VERTICAL) {
                LazyVerticalGrid(GridCells.Fixed(prefs.cols), Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    items(ui.drawer, key = { it.key }) { Cell(it) }
                }
            } else {
                val per = prefs.cols * prefs.rows
                val chunks = ui.drawer.chunked(per).ifEmpty { listOf(emptyList()) }
                val st = rememberPagerState { chunks.size }
                HorizontalPager(st, Modifier.fillMaxSize()) { p ->
                    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                        chunks[p].chunked(prefs.cols).forEach { row ->
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                row.forEach { Box(Modifier.weight(1f)) { Cell(it) } }
                                repeat(prefs.cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Spacer(Modifier.weight((prefs.rows - chunks[p].chunked(prefs.cols).size).coerceAtLeast(0).toFloat().coerceAtLeast(0.01f)))
                    }
                }
            }
        }
        TextField(
            value = ui.query, onValueChange = vm::setQuery, singleLine = true,
            placeholder = { Text("Uygulama ara") }, shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { ui.drawer.firstOrNull()?.let { vm.launch(it) } }),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().imePadding().focusRequester(focus),
        )
    }
}
