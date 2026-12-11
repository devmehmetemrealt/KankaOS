package com.kanka.os.feature.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.kanka.os.core.common.*
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.KankaTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.map
import javax.inject.Inject

interface SettingsHost {
    val tick: Int
    fun held(role: String): Boolean
    fun requestRole(role: String)
    fun requestPerms()
    fun imeEnabled(): Boolean
    fun imeSelected(): Boolean
    fun openImeSettings()
    fun openImePicker()
    fun exportBackup()
    fun importBackup()
    fun toast(s: String)
    fun open(action: String)
    fun launch(i: Intent)
    fun rootDo(label: String, block: () -> String)
}

@AndroidEntryPoint
class SettingsActivity : ComponentActivity(), SettingsHost {
    private val vm: SettingsViewModel by viewModels()
    @Inject lateinit var roles: RoleHelper
    @Inject lateinit var settings: SettingsRepository
    private var tickState by mutableIntStateOf(0)
    override val tick: Int get() = tickState

    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { tickState++ }
    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tickState++ }
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        u?.let { vm.export(it) { ok -> toast(if (ok) "Yedek alındı" else "Yedekleme başarısız") } }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        u?.let { vm.restore(it) { ok -> toast(if (ok) "Yedek geri yüklendi" else "Geri yükleme başarısız") } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val start = intent.getStringExtra("page") ?: "home"
        setContent {
            val dyn by settings.launcher.map { it.dynamicColor }.collectAsState(initial = true)
            KankaTheme(dynamic = dyn) { SettingsApp(this, vm, start) { finish() } }
        }
    }

    override fun onResume() { super.onResume(); tickState++ }

    override fun held(role: String) = roles.held(role)
    override fun requestRole(role: String) {
        val i = roles.requestIntent(role)
        if (i != null) roleLauncher.launch(i) else toast("Bu rol zaten sende ya da bu cihazda yok")
    }
    override fun requestPerms() {
        permLauncher.launch((Perms.phone + Perms.sms + Perms.contacts + Perms.notifications()).distinct().toTypedArray())
    }
    override fun imeEnabled(): Boolean =
        getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == packageName }
    override fun imeSelected(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(packageName) == true
    override fun openImeSettings() = open(Settings.ACTION_INPUT_METHOD_SETTINGS)
    override fun openImePicker() { getSystemService(InputMethodManager::class.java).showInputMethodPicker() }
    override fun exportBackup() = exportLauncher.launch("kanka-yedek.json")
    override fun importBackup() = importLauncher.launch(arrayOf("*/*"))
    override fun toast(s: String) { runOnUiThread { Toast.makeText(this, s, Toast.LENGTH_LONG).show() } }
    override fun open(action: String) {
        try { startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { toast("Açılamadı") }
    }
    override fun launch(i: Intent) { startSafely(i) }
    override fun rootDo(label: String, block: () -> String) {
        Thread {
            val out = block().trim()
            toast(if (out.contains("su hatası") || out.contains("denied")) "$label: root yok / reddedildi" else "$label tamam")
            runOnUiThread { tickState++ }
        }.start()
    }
}
