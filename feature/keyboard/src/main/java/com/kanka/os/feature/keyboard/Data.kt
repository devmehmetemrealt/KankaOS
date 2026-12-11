package com.kanka.os.feature.keyboard

import android.content.ClipboardManager
import android.content.Context
import com.kanka.os.core.model.KbLayout
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

object Words {
    private val tr = ("ve bir bu da de için ile ama çok daha en gibi ben sen biz siz var yok evet hayır merhaba selam nasılsın " +
        "teşekkürler teşekkür tamam lütfen şimdi sonra bugün yarın dün nerede neden nasıl kim ne zaman gün akşam sabah hafta " +
        "ay yıl iş okul ev araba para insan hayat dünya güzel iyi kötü büyük küçük yeni eski bana sana ona bize size onlar " +
        "olarak olan oldu olur olmak yapmak gelmek gitmek görmek bilmek istemek almak vermek arıyorum geliyorum görüşürüz " +
        "günaydın iyiyim naber hadi tabii belki çünkü ancak fakat veya ya hem her bazı hiç kadar sonra önce üzerinde").split(" ")
    private val en = ("the be to of and a in that have it for not on with he as you do at this but his by from they we say her " +
        "she or an will my one all would there their what so up out if about who get which go me when make can like time " +
        "no just him know take people into year your good some could them see other than then now look only come its over " +
        "think also back after use two how our work first well way even new want because any these give day most us hello " +
        "thanks please sorry okay yes").split(" ")

    fun suggest(prefix: String, locale: Locale, learned: Set<String>): List<String> {
        val base = if (locale.language == "tr") tr else en
        return (learned.asSequence() + base.asSequence())
            .filter { it.startsWith(prefix) && it != prefix }.distinct().take(2).toList()
    }
}

object Layouts {
    fun alpha(l: KbLayout): List<String> = when (l) {
        KbLayout.TR_Q -> listOf("qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç")
        KbLayout.TR_F -> listOf("fgğıodrnhpqwx", "uiealütkmlyş", "jövcçzsb")
        KbLayout.EN -> listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
    }
    val sym1 = listOf("1234567890", "@#₺_&-+()/", "*\"':;!?")
    val sym2 = listOf("~`|•√π÷×¶∆", "£€¥^°={}\\%", "©®™✓[]<>")
    val alts = mapOf("a" to "â", "c" to "ç", "e" to "é", "g" to "ğ", "i" to "ı", "o" to "ö", "s" to "ş", "u" to "ü")
}

object Emoji {
    private fun l(s: String) = s.split(" ")
    val cats: List<Pair<String, List<String>>> = listOf(
        "😀" to l("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😜 🤪 😎 🤩 🥳 😏 😒 😞 😔 😟 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤯 😳 🥵 🥶 😱 😨 😰 😓 🤗 🤔 🤭 🤫 😶 😐 😑 😬 🙄 😯 😴 🤤 😷 🤒 🤢 🤮 🥴 😵"),
        "👍" to l("👍 👎 👌 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 🖖 👋 🤝 🙏 💪 👏 🙌 👐 🤲 ✍️ 💅 🤳"),
        "🐶" to l("🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐔 🐧 🐦 🦆 🦅 🦉 🐺 🐴 🦄 🐝 🦋 🐌 🐞 🐢 🐍 🐙 🐬 🐳 🐟 🌸 🌹 🌻 🌲 🌴 🍀"),
        "🍔" to l("🍎 🍌 🍇 🍓 🍉 🍑 🍒 🍍 🥑 🍅 🥕 🌽 🍞 🧀 🍳 🥓 🍔 🍟 🍕 🌭 🌮 🥙 🍣 🍜 🍝 🍩 🍪 🎂 🍰 🍫 🍿 ☕ 🍵 🥤 🍺 🍷"),
        "⚽" to l("⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🥊 🎯 🎮 🎲 🎸 🎹 🎧 🎬 🎤 🏆 🥇 🚗 🚕 🚌 ✈️ 🚀 🚲 🏠 🌍 ⏰ 💡 📱 💻"),
        "❤️" to l("❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 ❣️ 💕 💞 💓 💗 💖 💘 💯 ✨ 🔥 ⭐ 🌟 🎉 🎊 ✅ ❌ ❓ ❗ ⚠️ 💤"),
    )
}

@Singleton
class ClipboardStore @Inject constructor(@ApplicationContext ctx: Context) {
    private val cm = ctx.getSystemService(ClipboardManager::class.java)
    private val _items = MutableStateFlow<List<String>>(emptyList())
    val items: StateFlow<List<String>> = _items.asStateFlow()
    private var started = false

    fun start() {
        if (started) return
        started = true
        cm.addPrimaryClipChangedListener { capture() }
        capture()
    }

    private fun capture() {
        val clip = try { cm.primaryClip } catch (_: Exception) { null } ?: return
        // Hassas işaretli (parola yöneticisi vb.) içerik asla geçmişe alınmaz.
        if (clip.description.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return
        val t = clip.getItemAt(0)?.text?.toString()?.trim()
        if (t.isNullOrBlank() || t.length > 2000) return
        _items.update { (listOf(t) + it.filter { x -> x != t }).take(20) }
    }

    fun remove(t: String) = _items.update { it - t }
    fun clear() { _items.value = emptyList() }
}
