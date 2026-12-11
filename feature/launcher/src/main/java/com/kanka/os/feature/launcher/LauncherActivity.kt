package com.kanka.os.feature.launcher

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanka.os.core.common.CrashReporter
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kanka.os.core.common.RoleHelper
import com.kanka.os.core.common.Roles
import com.kanka.os.core.designsystem.KankaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LauncherActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()
    @Inject lateinit var roles: RoleHelper
    private var homeHeld by mutableStateOf(true)
    private var crash by mutableStateOf<String?>(null)
    private var pendingWidget = -1

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        homeHeld = roles.held(Roles.HOME)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            val ui by vm.ui.collectAsStateWithLifecycle()
            val open by vm.drawerOpen.collectAsStateWithLifecycle()
            BackHandler(open) { vm.setDrawer(false) }
            KankaTheme(dynamic = ui.prefs.dynamicColor) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        vm, ui, showSetDefault = !homeHeld,
                        onSetDefault = { roles.requestIntent(Roles.HOME)?.let { roleLauncher.launch(it) } },
                        onPickWidget = ::requestWidget,
                    )
                    AnimatedVisibility(
                        open,
                        enter = slideInVertically(tween(340)) { it / 2 } + fadeIn(tween(260)) + scaleIn(tween(340), initialScale = 0.94f),
                        exit = slideOutVertically(tween(280)) { it / 2 } + fadeOut(tween(220)) + scaleOut(tween(280), targetScale = 0.94f),
                    ) { DrawerScreen(vm, ui) }
                }
                crash?.let { report ->
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("Önceki çökme / hata raporu") },
                        text = {
                            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                                Text(report.take(4000), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                getSystemService(ClipboardManager::class.java)
                                    .setPrimaryClip(ClipData.newPlainText("Kanka çökme raporu", report))
                                Toast.makeText(this@LauncherActivity, "Kopyalandı. Sohbete yapıştır.", Toast.LENGTH_SHORT).show()
                            }) { Text("Kopyala") }
                        },
                        dismissButton = {
                            TextButton(onClick = { CrashReporter.clear(this@LauncherActivity); crash = null }) { Text("Kapat") }
                        },
                    )
                }
            }
        }
    }

    override fun onStart() { super.onStart(); vm.widgetHost.host.startListening() }
    override fun onStop() { super.onStop(); vm.widgetHost.host.stopListening() }
    override fun onResume() {
        super.onResume()
        homeHeld = roles.held(Roles.HOME)
        crash = CrashReporter.read(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.setDrawer(false) // Home tuşu: çekmeceyi kapat
    }

    // ---- widget bağlama akışı ----
    private fun requestWidget(p: AppWidgetProviderInfo) {
        val h = vm.widgetHost
        val id = h.host.allocateAppWidgetId()
        pendingWidget = id
        if (h.mgr.bindAppWidgetIdIfAllowed(id, p.provider)) afterBind(id) else {
            @Suppress("DEPRECATION")
            startActivityForResult(
                Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, p.provider), REQ_BIND,
            )
        }
    }

    private fun afterBind(id: Int) {
        val info = vm.widgetHost.mgr.getAppWidgetInfo(id)
        if (info?.configure != null) {
            vm.widgetHost.host.startAppWidgetConfigureActivityForResult(this, id, 0, REQ_CONFIG, null)
        } else vm.addWidget(id)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val ok = resultCode == Activity.RESULT_OK
        when (requestCode) {
            REQ_BIND -> if (ok) afterBind(pendingWidget) else vm.widgetHost.host.deleteAppWidgetId(pendingWidget)
            REQ_CONFIG -> if (ok) vm.addWidget(pendingWidget) else vm.widgetHost.host.deleteAppWidgetId(pendingWidget)
        }
    }

    private companion object { const val REQ_BIND = 101; const val REQ_CONFIG = 102 }
}
