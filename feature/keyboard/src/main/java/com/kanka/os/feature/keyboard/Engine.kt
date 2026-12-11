package com.kanka.os.feature.keyboard

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import com.kanka.os.core.model.KbLayout
import com.kanka.os.core.model.KeyboardPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

enum class Layer { ALPHA, SYM1, SYM2, EMOJI, CLIP, NUMERIC }
enum class Shift { OFF, ONCE, LOCK }
enum class FieldKind { TEXT, EMAIL, URL, NUMBER, PHONE, PASSWORD }

data class KbState(
    val layer: Layer = Layer.ALPHA,
    val shift: Shift = Shift.OFF,
    val field: FieldKind = FieldKind.TEXT,
    val actionLabel: String = "↵",
    val suggestions: List<String> = emptyList(),
) { val sensitive: Boolean get() = this.field == FieldKind.PASSWORD }

/** IME'nin metin mantığı: composing, shift, otomatik büyük harf, öneriler, enter/action. UI'dan bağımsızdır. */
class KeyboardEngine(
    private val ic: () -> InputConnection?,
    private val sendKey: (Int) -> Unit,
    private val onLearn: (String) -> Unit,
) {
    private val _s = MutableStateFlow(KbState())
    val state: StateFlow<KbState> = _s.asStateFlow()
    private val composing = StringBuilder()
    private var info: EditorInfo? = null
    private var actionId = EditorInfo.IME_ACTION_NONE
    private var lastShiftTap = 0L

    var learned: Set<String> = emptySet()
    var suggestionsOn = true
    var locale: Locale = Locale("tr")

    fun applyPrefs(p: KeyboardPrefs) {
        suggestionsOn = p.suggestions
        locale = if (p.layout == KbLayout.EN) Locale.ENGLISH else Locale("tr")
    }

    fun start(i: EditorInfo) {
        info = i
        composing.setLength(0)
        val t = i.inputType
        val v = t and InputType.TYPE_MASK_VARIATION
        val field = when (t and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER ->
                if (v == InputType.TYPE_NUMBER_VARIATION_PASSWORD) FieldKind.PASSWORD else FieldKind.NUMBER
            InputType.TYPE_CLASS_PHONE -> FieldKind.PHONE
            InputType.TYPE_CLASS_DATETIME -> FieldKind.NUMBER
            InputType.TYPE_CLASS_TEXT -> when (v) {
                InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> FieldKind.PASSWORD
                InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldKind.EMAIL
                InputType.TYPE_TEXT_VARIATION_URI -> FieldKind.URL
                else -> FieldKind.TEXT
            }
            else -> FieldKind.TEXT
        }
        val multiline = t and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0
        val noEnter = i.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0
        val a = i.imeOptions and EditorInfo.IME_MASK_ACTION
        actionId = if (multiline || noEnter) EditorInfo.IME_ACTION_NONE else a
        val label = when (actionId) {
            EditorInfo.IME_ACTION_GO -> "Git"
            EditorInfo.IME_ACTION_SEARCH -> "Ara"
            EditorInfo.IME_ACTION_SEND -> "Gönder"
            EditorInfo.IME_ACTION_NEXT -> "İleri"
            EditorInfo.IME_ACTION_DONE -> "Bitti"
            EditorInfo.IME_ACTION_PREVIOUS -> "Geri"
            else -> "↵"
        }
        val layer = if (field == FieldKind.NUMBER || field == FieldKind.PHONE ||
            (field == FieldKind.PASSWORD && (t and InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER)) Layer.NUMERIC else Layer.ALPHA
        _s.value = KbState(layer = layer, field = field, actionLabel = label)
        autoCap()
    }

    fun finish() {
        ic()?.finishComposingText()
        composing.setLength(0)
        _s.update { it.copy(suggestions = emptyList()) }
    }

    private fun canCompose(s: KbState, text: String) =
        suggestionsOn && s.field == FieldKind.TEXT && text.length == 1 && text[0].isLetter()

    private fun flush(c: InputConnection) {
        if (composing.isNotEmpty()) {
            val w = composing.toString()
            c.finishComposingText()
            if (_s.value.field == FieldKind.TEXT) onLearn(w.lowercase(locale))
            composing.setLength(0)
        }
    }

    fun type(raw: String) {
        val c = ic() ?: return
        val s = _s.value
        val text = if (s.shift != Shift.OFF && s.layer == Layer.ALPHA) raw.uppercase(locale) else raw
        if (canCompose(s, text)) {
            composing.append(text)
            c.setComposingText(composing, 1)
            refresh()
        } else {
            flush(c)
            c.commitText(text, 1)
            _s.update { it.copy(suggestions = emptyList()) }
        }
        if (s.shift == Shift.ONCE) _s.update { it.copy(shift = Shift.OFF) }
        if (text == "." || text == "!" || text == "?") autoCap()
    }

    fun commit(text: String) {
        val c = ic() ?: return
        flush(c); c.commitText(text, 1)
        _s.update { it.copy(suggestions = emptyList()) }
    }

    fun space() {
        val c = ic() ?: return
        flush(c); c.commitText(" ", 1)
        _s.update { it.copy(suggestions = emptyList()) }
        autoCap()
    }

    fun backspace() {
        val c = ic() ?: return
        if (composing.isNotEmpty()) {
            composing.setLength(composing.length - 1)
            c.setComposingText(composing, 1)
            if (composing.isEmpty()) _s.update { it.copy(suggestions = emptyList()) } else refresh()
            return
        }
        if (!c.getSelectedText(0).isNullOrEmpty()) { c.commitText("", 1); return }
        sendKey(KeyEvent.KEYCODE_DEL)
    }

    fun enter() {
        val c = ic() ?: return
        flush(c)
        if (actionId == EditorInfo.IME_ACTION_NONE || actionId == EditorInfo.IME_ACTION_UNSPECIFIED) sendKey(KeyEvent.KEYCODE_ENTER)
        else c.performEditorAction(actionId)
        autoCap()
    }

    fun moveCursor(dir: Int) {
        ic()?.let { flush(it) }
        sendKey(if (dir < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    fun pick(word: String) {
        val c = ic() ?: return
        c.commitText("$word ", 1)
        composing.setLength(0)
        onLearn(word.lowercase(locale))
        _s.update { it.copy(suggestions = emptyList()) }
        autoCap()
    }

    fun onSelection(selStart: Int, selEnd: Int, candStart: Int, candEnd: Int) {
        if (composing.isNotEmpty() && (candEnd == -1 || selStart != candEnd || selEnd != candEnd)) {
            composing.setLength(0)
            ic()?.finishComposingText()
            _s.update { it.copy(suggestions = emptyList()) }
        }
    }

    fun toggleShift() {
        val now = System.currentTimeMillis()
        _s.update {
            when {
                it.shift == Shift.ONCE && now - lastShiftTap < 350 -> it.copy(shift = Shift.LOCK)
                it.shift == Shift.OFF -> it.copy(shift = Shift.ONCE)
                else -> it.copy(shift = Shift.OFF)
            }
        }
        lastShiftTap = now
    }

    fun setLayer(l: Layer) { ic()?.let { flush(it) }; _s.update { it.copy(layer = l) } }

    private fun autoCap() {
        val c = ic() ?: return
        val inf = info ?: return
        val s = _s.value
        if (s.layer != Layer.ALPHA || s.field != FieldKind.TEXT || s.shift == Shift.LOCK) return
        val caps = c.getCursorCapsMode(inf.inputType)
        _s.update { it.copy(shift = if (caps != 0) Shift.ONCE else if (it.shift == Shift.ONCE) Shift.OFF else it.shift) }
    }

    private fun refresh() {
        val p = composing.toString().lowercase(locale)
        _s.update { it.copy(suggestions = if (p.isEmpty()) emptyList() else listOf(composing.toString()) + Words.suggest(p, locale, learned)) }
    }
}
