package com.kanka.os.feature.keyboard

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.designsystem.KankaTheme
import com.kanka.os.core.model.KbLayout
import com.kanka.os.core.model.KeyboardPrefs
import com.kanka.os.core.model.OneHanded
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * InputMethodService bir LifecycleOwner değildir; Compose'un çalışması için
 * Lifecycle / ViewModelStore / SavedState sahiplerini elle sağlıyoruz.
 */
@AndroidEntryPoint
class KankaImeService : InputMethodService(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var clip: ClipboardStore

    private val registry = LifecycleRegistry(this)
    private val vmStore = ViewModelStore()
    private val ssc = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = vmStore
    override val savedStateRegistry: SavedStateRegistry get() = ssc.savedStateRegistry

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs = MutableStateFlow(KeyboardPrefs())
    private lateinit var engine: KeyboardEngine

    override fun onCreate() {
        ssc.performAttach()
        ssc.performRestore(null)
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
        engine = KeyboardEngine(
            ic = { currentInputConnection },
            sendKey = { sendDownUpKeyEvents(it) },
            onLearn = { w -> scope.launch { settings.addLearned(w) } },
        )
        scope.launch {
            settings.keyboard.collect {
                prefs.value = it
                engine.applyPrefs(it)
                if (it.clipboard) clip.start()
            }
        }
        scope.launch { settings.learned.collect { engine.learned = it } }
    }

    override fun onCreateInputView(): View {
        val decor = window.window!!.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        registry.currentState = Lifecycle.State.RESUMED
        val actions = KbActions(
            onGlobe = { scope.launch { settings.updateKeyboard { it.copy(layout = KbLayout.values()[(it.layout.ordinal + 1) % KbLayout.values().size]) } } },
            onGlobeLong = { getSystemService(InputMethodManager::class.java).showInputMethodPicker() },
            onOneHanded = { m: OneHanded -> scope.launch { settings.updateKeyboard { it.copy(oneHanded = m) } } },
        )
        return ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val p = prefs.collectAsState().value
                KankaTheme { KeyboardRoot(engine, p, clip, actions) }
            }
        }
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        engine.start(info)
        registry.currentState = Lifecycle.State.RESUMED
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        engine.finish()
        registry.currentState = Lifecycle.State.STARTED
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        engine.onSelection(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
    }

    override fun onDestroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        vmStore.clear()
        scope.cancel()
        super.onDestroy()
    }
}
