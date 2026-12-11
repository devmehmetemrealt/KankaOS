package com.kanka.os.feature.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kanka.os.core.model.AppEntry
import com.kanka.os.core.model.IconShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.kanka.os.core.designsystem.kankaClick
import androidx.compose.foundation.Image
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView

fun shapeOf(s: IconShape) = when (s) {
    IconShape.CIRCLE -> CircleShape
    IconShape.SQUIRCLE -> RoundedCornerShape(percent = 32)
    IconShape.ROUNDED -> RoundedCornerShape(percent = 20)
    IconShape.SQUARE -> RoundedCornerShape(6.dp)
}

@Composable
fun AppIcon(e: AppEntry, size: Dp, shape: IconShape, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bmp = produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, e.key, px) {
        value = withContext(Dispatchers.IO) { IconLoader.load(ctx, e, px) }
    }
    Box(modifier.size(size).clip(shapeOf(shape))) {
        bmp.value?.let { Image(it, contentDescription = e.label, modifier = Modifier.fillMaxSize()) }
    }
}

/** Uzun basınca: uygulama kısayolları + eylemler açılan One UI tarzı popup menü. */
@Composable
fun AppCell(
    e: AppEntry,
    shape: IconShape,
    iconSize: Dp,
    badge: Int,
    loadShortcuts: suspend () -> List<ShortcutRow>,
    actions: List<Pair<String, () -> Unit>>,
    showLabel: Boolean = true,
    labelColor: Color = Color.White,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var bounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var open by remember { mutableStateOf(false) }
    var sc by remember { mutableStateOf(emptyList<ShortcutRow>()) }
    LaunchedEffect(open) { if (open) sc = loadShortcuts() }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }
                .clip(RoundedCornerShape(16.dp))
                .kankaClick(onLong = { open = true }, onClick = { bounds?.let { LaunchAnim.set(view, it) }; onClick() })
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box {
                AppIcon(e, iconSize, shape)
                if (badge > 0) Box(
                    Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape).background(Color(0xFFFF3B30)),
                )
            }
            if (showLabel) Text(
                e.label, maxLines = 1, overflow = TextOverflow.Ellipsis, color = labelColor,
                // Beyaz etiket (ana ekran) parlak duvar kağıdında da okunsun diye gölge alır.
                style = MaterialTheme.typography.labelSmall.copy(
                    shadow = if (labelColor == Color.White) Shadow(Color(0xCC000000), Offset(0f, 1.5f), 8f) else null,
                ),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            sc.forEach { s -> DropdownMenuItem(text = { Text(s.label) }, onClick = { open = false; s.run() }) }
            if (sc.isNotEmpty()) HorizontalDivider()
            actions.forEach { (t, f) -> DropdownMenuItem(text = { Text(t) }, onClick = { open = false; f() }) }
            DropdownMenuItem(text = { Text("Uygulama bilgisi") }, onClick = {
                open = false
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${e.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            })
            DropdownMenuItem(text = { Text("Kaldır") }, onClick = {
                open = false
                runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${e.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            })
        }
    }
}

@Composable
fun WidgetCell(id: Int, host: WidgetHost, onRemove: () -> Unit, onUp: () -> Unit, onDown: () -> Unit) {
    val ctx = LocalContext.current
    val info = remember(id) { host.mgr.getAppWidgetInfo(id) } ?: return
    val h = maxOf(info.minHeight, 110).dp
    var menu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().height(h).padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(24.dp))) {
        AndroidView(factory = { host.host.createView(ctx, id, info) }, modifier = Modifier.fillMaxSize())
        Box(Modifier.align(Alignment.TopEnd)) {
            Text("⋮", color = Color.White, modifier = Modifier.clip(CircleShape).background(Color(0x66000000))
                .kankaClick { menu = true }.padding(horizontal = 10.dp, vertical = 2.dp))
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Yukarı al") }, onClick = { menu = false; onUp() })
                DropdownMenuItem(text = { Text("Aşağı al") }, onClick = { menu = false; onDown() })
                DropdownMenuItem(text = { Text("Widget'ı kaldır") }, onClick = { menu = false; onRemove() })
            }
        }
    }
}

@Composable
fun WidgetPickerDialog(host: WidgetHost, onPick: (AppWidgetProviderInfo) -> Unit, onDismiss: () -> Unit) {
    val pm = LocalContext.current.packageManager
    val list = remember { host.mgr.installedProviders.sortedBy { it.loadLabel(pm).lowercase() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Widget seç") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(list) { p ->
                    Text(p.loadLabel(pm), Modifier.fillMaxWidth().kankaClick { onPick(p) }.padding(vertical = 12.dp))
                }
            }
        },
    )
}
