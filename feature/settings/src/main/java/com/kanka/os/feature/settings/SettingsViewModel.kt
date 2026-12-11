package com.kanka.os.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.data.BackupManager
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.model.KeyboardPrefs
import com.kanka.os.core.model.LauncherPrefs
import com.kanka.os.core.model.PhonePrefs
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.net.Uri
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repo: SettingsRepository,
    private val backup: BackupManager,
) : ViewModel() {
    val launcher: StateFlow<LauncherPrefs> = repo.launcher.stateIn(viewModelScope, SharingStarted.Eagerly, LauncherPrefs())
    val keyboard: StateFlow<KeyboardPrefs> = repo.keyboard.stateIn(viewModelScope, SharingStarted.Eagerly, KeyboardPrefs())
    val phone: StateFlow<PhonePrefs> = repo.phone.stateIn(viewModelScope, SharingStarted.Eagerly, PhonePrefs())

    fun editLauncher(f: (LauncherPrefs) -> LauncherPrefs) = viewModelScope.launch { repo.updateLauncher(f) }
    fun editKeyboard(f: (KeyboardPrefs) -> KeyboardPrefs) = viewModelScope.launch { repo.updateKeyboard(f) }
    fun editPhone(f: (PhonePrefs) -> PhonePrefs) = viewModelScope.launch { repo.updatePhone(f) }
    fun clearLearned() = viewModelScope.launch { repo.clearLearned() }

    fun export(uri: Uri, done: (Boolean) -> Unit) = viewModelScope.launch {
        done(runCatching { backup.export(uri) }.isSuccess)
    }
    fun restore(uri: Uri, done: (Boolean) -> Unit) = viewModelScope.launch {
        done(runCatching { backup.restore(uri) }.isSuccess)
    }
}
