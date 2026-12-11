package com.kanka.os.feature.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.ui.platform.LocalContext
import com.kanka.os.core.common.Nav
import com.kanka.os.core.common.startSafely
import com.kanka.os.core.designsystem.kankaClick
import com.kanka.os.core.model.AppEntry
import com.kanka.os.core.model.HomeItem
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClockHeader() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    val tr = Locale("tr")
    Column(Modifier.padding(horizontal = 28.dp, vertical = 12.dp)) {
        Text(SimpleDateFormat("HH:mm", tr).format(Date(now)), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
        Text(SimpleDateFormat("d MMMM EEEE", tr).format(Date(now)), color = Color(0xCCFFFFFF), fontSize = 16.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: LauncherViewModel,
    ui: LauncherUi,
    showSetDefault: Boolean,
    onSetDefault: () -> Unit,
    onPickWidget: (AppWidgetProviderInfo) -> Unit,
) {
    val ctx = LocalContext.current
    val prefs = ui.prefs
    val pages = ui.layout.pages
    val pager = rememberPagerState { pages.size }
    var homeMenu by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var folderId by remember { mutableStateOf<String?>(null) }
    val iconSize = (52 * prefs.iconScalePct / 100f).dp

    Column(
        Modifier.fillMaxSize().background(Color(0x40000000)).statusBarsPadding()
            .pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(
                    onDragStart = { dy = 0f },
                    onDragEnd = { if (dy < -140f) vm.setDrawer(true) },
                    onVerticalDrag = { _, d -> dy += d },
                )
            },
    ) {
        ClockHeader()
        if (showSetDefault) Surface(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().kankaClick(onClick = onSetDefault),
            shape = MaterialTheme.shapes.large, color = Color(0x99000000),
        ) { Text("Kanka OS'u varsayılan ana ekran yap  ›", color = Color.White, modifier = Modifier.padding(16.dp)) }

        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            BoxWithConstraints(Modifier.fillMaxSize().kankaClick(onLong = { homeMenu = true }) {}) {
                val rowH = maxHeight / prefs.rows
                val items = pages[page]
                // Widget tek başına bir satır kaplar; uygulamalar cols kadar gruplanır.
                val rows = ArrayList<List<Pair<Int, HomeItem>>>()
                var cur = ArrayList<Pair<Int, HomeItem>>()
                items.forEachIndexed { idx, it ->
                    if (it is HomeItem.Widget) {
                        if (cur.isNotEmpty()) { rows.add(cur); cur = ArrayList() }
                        rows.add(listOf(idx to it))
                    } else {
                        cur.add(idx to it)
                        if (cur.size == prefs.cols) { rows.add(cur); cur = ArrayList() }
                    }
                }
                if (cur.isNotEmpty()) rows.add(cur)
                Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
                    rows.forEach { r ->
                        val first = r.first().second
                        if (first is HomeItem.Widget) {
                            WidgetCell(first.id, vm.widgetHost,
                                onRemove = { vm.removeFromHome(page, r.first().first) },
                                onUp = { vm.move(page, r.first().first, -1) },
                                onDown = { vm.move(page, r.first().first, 1) })
                        } else Row(Modifier.fillMaxWidth().height(rowH)) {
                            r.forEach { (idx, item) ->
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    when (item) {
                                        is HomeItem.App -> ui.byKey[item.key]?.let { e ->
                                            AppCell(e, prefs.iconShape, iconSize, ui.badges[e.pkg] ?: 0,
                                                { vm.shortcutRows(e) },
                                                listOf(
                                                    "Ana ekrandan kaldır" to { vm.removeFromHome(page, idx) },
                                                    "Geri al ‹" to { vm.move(page, idx, -1) },
                                                    "İleri al ›" to { vm.move(page, idx, 1) },
                                                    "Klasör oluştur" to { vm.newFolder(e) },
                                                ),
                                            ) { vm.launch(e) }
                                        }
                                        is HomeItem.Folder -> FolderCell(item, ui, iconSize,
                                            onOpen = { folderId = item.id },
                                            onRemove = { vm.removeFromHome(page, idx) })
                                        is HomeItem.Widget -> {}
                                    }
                                }
                            }
                            repeat(prefs.cols - r.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
            repeat(pages.size) { i ->
                Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 8.dp else 6.dp).clip(CircleShape)
                    .background(if (i == pager.currentPage) Color.White else Color(0x88FFFFFF)))
            }
        }

        // Dock
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth()
                .clip(RoundedCornerShape(32.dp)).background(Color(0x33FFFFFF)).padding(vertical = 6.dp),
        ) {
            val dock = ui.prefs.dock.mapNotNull { ui.byKey[it] }.take(prefs.cols)
            dock.forEach { e ->
                Box(Modifier.weight(1f)) {
                    AppCell(e, prefs.iconShape, iconSize, ui.badges[e.pkg] ?: 0, { vm.shortcutRows(e) },
                        listOf("Dock'tan çıkar" to { vm.toggleDock(e) }), showLabel = false) { vm.launch(e) }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().kankaClick { vm.setDrawer(true) }.padding(top = 2.dp, bottom = 4.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) { Text("⌃", color = Color(0xCCFFFFFF), fontSize = 20.sp) }
    }

    if (homeMenu) AlertDialog(
        onDismissRequest = { homeMenu = false },
        confirmButton = { TextButton(onClick = { homeMenu = false }) { Text("Kapat") } },
        title = { Text("Ana ekran") },
        text = {
            Column {
                listOf<Pair<String, () -> Unit>>(
                    "Widget ekle" to { picker = true },
                    "Yeni sayfa ekle" to { vm.addPage() },
                    "Ana ekran ayarları" to { ctx.startSafely(Nav.settings("launcher")) },
                    "Duvar kağıdı" to {
                        ctx.startSafely(android.content.Intent.createChooser(
                            android.content.Intent(android.content.Intent.ACTION_SET_WALLPAPER), "Duvar kağıdı"))
                    },
                ).forEach { (t, f) ->
                    Text(t, Modifier.fillMaxWidth().kankaClick { homeMenu = false; f() }.padding(vertical = 14.dp))
                }
            }
        },
    )
    if (picker) WidgetPickerDialog(vm.widgetHost, { picker = false; onPickWidget(it) }) { picker = false }

    val folder = pages.flatten().filterIsInstance<HomeItem.Folder>().firstOrNull { it.id == folderId }
    if (folder != null) FolderDialog(folder, ui, vm) { folderId = null }
}

@Composable
fun FolderCell(f: HomeItem.Folder, ui: LauncherUi, size: androidx.compose.ui.unit.Dp, onOpen: () -> Unit, onRemove: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).kankaClick(onLong = { menu = true }, onClick = onOpen).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(size).clip(RoundedCornerShape(percent = 28)).background(Color(0x55FFFFFF)).padding(5.dp)) {
                val apps = f.apps.mapNotNull { ui.byKey[it] }.take(4)
                Column {
                    apps.chunked(2).forEach { row ->
                        Row { row.forEach { AppIcon(it, size / 2.3f, ui.prefs.iconShape, Modifier.padding(1.dp)) } }
                    }
                }
            }
            Text(f.name, color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                modifier = Modifier.padding(top = 4.dp))
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Klasörü kaldır") }, onClick = { menu = false; onRemove() })
        }
    }
}

@Composable
fun FolderDialog(f: HomeItem.Folder, ui: LauncherUi, vm: LauncherViewModel, onDismiss: () -> Unit) {
    var name by remember(f.id) { mutableStateOf(f.name) }
    AlertDialog(
        onDismissRequest = { vm.renameFolder(f.id, name); onDismiss() },
        confirmButton = { TextButton(onClick = { vm.renameFolder(f.id, name); onDismiss() }) { Text("Tamam") } },
        title = {
            TextField(name, { name = it }, singleLine = true,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent))
        },
        text = {
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.heightIn(max = 360.dp)) {
                items(f.apps.mapNotNull { ui.byKey[it] }) { e ->
                    Column(Modifier.kankaClick(onLong = { vm.removeFromFolder(f.id, e.key) }) { vm.launch(e); onDismiss() }.padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        AppIcon(e, 44.dp, ui.prefs.iconShape)
                        Text(e.label, maxLines = 1, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
        dismissButton = { Text("Uzun bas: klasörden çıkar", style = MaterialTheme.typography.labelSmall) },
    )
}
