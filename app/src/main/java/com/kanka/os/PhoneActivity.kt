package com.kanka.os

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Contact(val name: String, val number: String)

data class Row(
    val title: String,
    val sub: String,
    val color: Int,
    val letter: String,
    val iconRes: Int = 0,
    val click: () -> Unit,
    val long: (() -> Unit)? = null
)

fun digitsOf(s: String): String = s.filter { it.isDigit() }

fun avatarColor(seed: String): Int {
    val cols = intArrayOf(
        Color.parseColor("#5B7CFF"), Color.parseColor("#8B5CF6"), Color.parseColor("#EC4899"),
        Color.parseColor("#F97316"), Color.parseColor("#10B981"), Color.parseColor("#06B6D4"),
        Color.parseColor("#EAB308")
    )
    return cols[(seed.hashCode() and 0x7fffffff) % cols.size]
}

/** Kendi tuş takımı, son aramalar ve rehberi olan telefon uygulaması. */
class PhoneActivity : BaseActivity() {

    private var contacts = listOf<Contact>()
    private var number = StringBuilder()
    private lateinit var numberTv: TextView
    private lateinit var suggestTv: TextView
    private lateinit var host: FrameLayout
    private val pages = ArrayList<View>()
    private val tabIcons = ArrayList<ImageView>()
    private val tabLabels = ArrayList<TextView>()
    private var tab = 0

    private val recentAdapter = RowAdapter()
    private val contactAdapter = RowAdapter()
    private lateinit var recentList: ListView
    private lateinit var contactList: ListView
    private lateinit var recentEmpty: TextView
    private var contactFilter = ""
    private var pendingCall: String? = null

    inner class RowAdapter : BaseAdapter() {
        var rows = listOf<Row>()
        override fun getCount() = rows.size
        override fun getItem(position: Int) = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val r = rows[position]
            val line = LinearLayout(this@PhoneActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setOnClickListener { r.click() }
                if (r.long != null) setOnLongClickListener { r.long.invoke(); true }
                pressable(0.98f)
            }
            val av = FrameLayout(this@PhoneActivity).apply { background = circleBg(r.color) }
            if (r.iconRes != 0) {
                av.addView(icon(r.iconRes), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
            } else {
                av.addView(tv(r.letter, 18f, Color.WHITE, true).apply { gravity = Gravity.CENTER },
                    FrameLayout.LayoutParams(MATCH, MATCH))
            }
            line.addView(av, lp(dp(46), dp(46)))
            val tx = LinearLayout(this@PhoneActivity).apply { orientation = LinearLayout.VERTICAL }
            tx.addView(tv(r.title, 16f, Color.WHITE, true).apply { maxLines = 1 })
            if (r.sub.isNotEmpty()) tx.addView(tv(r.sub, 12.5f, C.MUTED).apply { maxLines = 1 })
            line.addView(tx, lp(0, WRAP, 1f).apply { leftMargin = dp(14) })
            return line
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        host = FrameLayout(this)
        pages.add(dialPage())
        pages.add(recentsPage())
        pages.add(contactsPage())
        pages.forEachIndexed { i, p ->
            host.addView(p, FrameLayout.LayoutParams(MATCH, MATCH))
            p.visibility = if (i == 0) View.VISIBLE else View.GONE
        }
        body.addView(host, lp(MATCH, 0, 1f))
        body.addView(tabBar(), lp(MATCH, WRAP))
        screen("Telefon", body)

        val d = intent?.data
        if (d != null && d.scheme == "tel") {
            number = StringBuilder(d.schemeSpecificPart ?: "")
            updateNumber()
        }
        loadAll()
    }

    override fun onResume() {
        super.onResume()
        loadAll()
    }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    // ------------------------------------------------------------ sekmeler

    private fun tabBar(): View {
        val bar = LinearLayout(this).apply {
            background = round(C.CARD, 0)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val names = arrayOf("Tuşlar", "Son aramalar", "Rehber")
        val icons = intArrayOf(R.drawable.ic_keypad, R.drawable.ic_recent, R.drawable.ic_user)
        for (i in 0..2) {
            val t = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(0, dp(6), 0, dp(4))
                setOnClickListener { showTab(i) }
                pressable(0.92f)
            }
            val ic = icon(icons[i], C.MUTED)
            val lb = tv(names[i], 11.5f, C.MUTED)
            t.addView(ic, lp(dp(24), dp(24)))
            t.addView(lb, lp(WRAP, WRAP).apply { topMargin = dp(2) })
            tabIcons.add(ic)
            tabLabels.add(lb)
            bar.addView(t, lp(0, WRAP, 1f))
        }
        paintTabs()
        return bar
    }

    private fun paintTabs() {
        for (i in 0..2) {
            val sel = i == tab
            tabIcons[i].setColorFilter(if (sel) C.ACCENT else C.MUTED)
            tabLabels[i].setTextColor(if (sel) C.ACCENT else C.MUTED)
            tabIcons[i].animate().scaleX(if (sel) 1.18f else 1f).scaleY(if (sel) 1.18f else 1f).setDuration(220).start()
        }
    }

    private fun showTab(i: Int) {
        if (i == tab) return
        val dir = if (i > tab) 1 else -1
        val old = pages[tab]
        val nw = pages[i]
        nw.visibility = View.VISIBLE
        nw.alpha = 0f
        nw.translationX = (dir * dp(40)).toFloat()
        nw.animate().alpha(1f).translationX(0f).setDuration(300).setInterpolator(DecelerateInterpolator(2f)).start()
        old.animate().alpha(0f).translationX((-dir * dp(40)).toFloat()).setDuration(200)
            .withEndAction { old.visibility = View.GONE }.start()
        tab = i
        paintTabs()
    }

    // ------------------------------------------------------------ tuş takımı

    private fun dialPage(): View {
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        numberTv = tv("", 38f, Color.WHITE).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(22, 38, 2, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
        p.addView(numberTv, lp(MATCH, dp(64)))
        suggestTv = tv("", 14f, C.ACCENT).apply { gravity = Gravity.CENTER }
        p.addView(suggestTv, lp(MATCH, dp(24)))

        val keys = arrayOf(
            arrayOf("1" to "", "2" to "ABC", "3" to "DEF"),
            arrayOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
            arrayOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
            arrayOf("*" to "", "0" to "+", "#" to "")
        )
        keys.forEach { rowKeys ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
            rowKeys.forEach { (d, letters) ->
                val k = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = circleBg(C.CARD)
                    setOnClickListener { append(d) }
                    if (d == "0") setOnLongClickListener { append("+"); true }
                    pressable(0.9f)
                }
                k.addView(tv(d, 26f, Color.WHITE).apply { gravity = Gravity.CENTER })
                if (letters.isNotEmpty()) k.addView(tv(letters, 9.5f, C.MUTED).apply { gravity = Gravity.CENTER })
                row.addView(k, lp(0, MATCH, 1f).apply { setMargins(dp(8), dp(5), dp(8), dp(5)) })
            }
            p.addView(row, lp(MATCH, 0, 1f))
        }

        val bottom = LinearLayout(this).apply { gravity = Gravity.CENTER }
        bottom.addView(View(this), lp(0, WRAP, 1f))
        val call = FrameLayout(this).apply {
            background = circleBg(C.GREEN)
            addView(icon(R.drawable.ic_phone), FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER))
            setOnClickListener { placeCall(number.toString()) }
            pressable(0.9f)
        }
        bottom.addView(call, lp(dp(72), dp(72)))
        val del = FrameLayout(this).apply {
            addView(icon(R.drawable.ic_backspace, C.MUTED), FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
            setOnClickListener {
                if (number.isNotEmpty()) number.deleteCharAt(number.length - 1)
                updateNumber()
            }
            setOnLongClickListener {
                number.clear()
                updateNumber()
                true
            }
            pressable(0.85f)
        }
        bottom.addView(del, lp(0, dp(72), 1f))
        p.addView(bottom, lp(MATCH, WRAP).apply { topMargin = dp(6) })
        return p
    }

    private fun append(s: String) {
        if (number.length < 24) number.append(s)
        updateNumber()
        numberTv.scaleX = 1.08f
        numberTv.scaleY = 1.08f
        numberTv.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
    }

    private fun updateNumber() {
        numberTv.text = number.toString()
        val dg = digitsOf(number.toString())
        suggestTv.text = if (dg.length >= 2) {
            contacts.firstOrNull { digitsOf(it.number).contains(dg) }?.name ?: ""
        } else ""
    }

    // ------------------------------------------------------------ son aramalar

    private fun recentsPage(): View {
        val f = FrameLayout(this)
        recentList = ListView(this).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            setPadding(dp(14), dp(4), dp(14), dp(4))
            clipToPadding = false
            adapter = recentAdapter
        }
        f.addView(recentList, FrameLayout.LayoutParams(MATCH, MATCH))
        recentEmpty = tv("", 14f, C.MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(dp(30), 0, dp(30), 0)
        }
        f.addView(recentEmpty, FrameLayout.LayoutParams(MATCH, MATCH))
        return f
    }

    private fun nameFor(num: String, cached: String?): String {
        if (!cached.isNullOrBlank()) return cached
        val dg = digitsOf(num)
        if (dg.length >= 7) {
            val tail = dg.takeLast(9)
            contacts.firstOrNull { digitsOf(it.number).takeLast(9) == tail }?.let { return it.name }
        }
        return if (num.isBlank()) "Bilinmeyen" else num
    }

    private fun loadRecents() {
        if (!has(Manifest.permission.READ_CALL_LOG)) {
            recentAdapter.rows = emptyList()
            recentAdapter.notifyDataSetChanged()
            recentEmpty.text = "Son aramaları görmek için Ayarlar'dan veya kurulumdan Arama geçmişi iznini ver."
            return
        }
        Thread {
            val out = ArrayList<Row>()
            val fmt = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
            try {
                contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME),
                    null, null, CallLog.Calls.DATE + " DESC"
                )?.use { c ->
                    var n = 0
                    while (c.moveToNext() && n < 150) {
                        val num = c.getString(0) ?: ""
                        val type = c.getInt(1)
                        val date = c.getLong(2)
                        val dur = c.getLong(3)
                        val name = nameFor(num, c.getString(4))
                        val (icon, color, label) = when (type) {
                            CallLog.Calls.OUTGOING_TYPE -> Triple(R.drawable.ic_arrow_out, Color.parseColor("#3B82F6"), "Giden")
                            CallLog.Calls.MISSED_TYPE -> Triple(R.drawable.ic_arrow_in, C.RED, "Cevapsız")
                            CallLog.Calls.REJECTED_TYPE -> Triple(R.drawable.ic_call_end, C.RED, "Reddedildi")
                            else -> Triple(R.drawable.ic_arrow_in, C.GREEN, "Gelen")
                        }
                        val durText = if (dur > 0) " • " + (if (dur >= 60) "${dur / 60} dk " else "") + "${dur % 60} sn" else ""
                        out.add(Row(name, "$label • ${fmt.format(Date(date))}$durText", color, "", icon,
                            { placeCall(num) }, { numberOptions(name, num) }))
                        n++
                    }
                }
            } catch (e: Exception) {
                // izin veya sağlayıcı hatası
            }
            runOnUiThread {
                recentAdapter.rows = out
                recentAdapter.notifyDataSetChanged()
                recentEmpty.text = if (out.isEmpty()) "Henüz arama yok" else ""
            }
        }.start()
    }

    // ------------------------------------------------------------ rehber

    private fun contactsPage(): View {
        val p = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(4), dp(14), 0)
        }
        val bar = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = round(C.CARD2, 24)
            setPadding(dp(16), 0, dp(12), 0)
        }
        bar.addView(icon(R.drawable.ic_search, C.MUTED), lp(dp(20), dp(20)))
        bar.addView(EditText(this).apply {
            hint = "Rehberde ara"
            setHintTextColor(C.MUTED)
            setTextColor(Color.WHITE)
            textSize = 15f
            background = null
            isSingleLine = true
            setPadding(dp(10), dp(13), dp(10), dp(13))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) {
                    contactFilter = s?.toString()?.trim()?.lowercase() ?: ""
                    refreshContacts()
                }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }, lp(0, WRAP, 1f))
        p.addView(bar, lp(MATCH, WRAP).apply { bottomMargin = dp(6) })
        contactList = ListView(this).apply {
            divider = null
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            adapter = contactAdapter
        }
        p.addView(contactList, lp(MATCH, 0, 1f))
        return p
    }

    private fun refreshContacts() {
        val q = contactFilter
        val list = contacts.filter { q.isEmpty() || it.name.lowercase().contains(q) || digitsOf(it.number).contains(digitsOf(q).ifEmpty { "§" }) }
        contactAdapter.rows = list.map { c ->
            Row(c.name, c.number, avatarColor(c.name), c.name.take(1).uppercase(), 0,
                { numberOptions(c.name, c.number) }, { placeCall(c.number) })
        }
        contactAdapter.notifyDataSetChanged()
    }

    private fun loadAll() {
        if (has(Manifest.permission.READ_CONTACTS)) {
            Thread {
                val list = ArrayList<Contact>()
                try {
                    contentResolver.query(
                        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                        arrayOf(
                            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                            ContactsContract.CommonDataKinds.Phone.NUMBER
                        ),
                        null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC"
                    )?.use { c ->
                        while (c.moveToNext()) list.add(Contact(c.getString(0) ?: "", c.getString(1) ?: ""))
                    }
                } catch (e: Exception) {
                    // yoksay
                }
                val uniq = list.distinctBy { it.name + digitsOf(it.number) }
                runOnUiThread {
                    contacts = uniq
                    refreshContacts()
                    updateNumber()
                    loadRecents()
                }
            }.start()
        } else {
            loadRecents()
        }
    }

    private fun numberOptions(name: String, num: String) {
        AlertDialog.Builder(this)
            .setTitle(name)
            .setMessage(num)
            .setItems(arrayOf("Ara", "Mesaj gönder", "Tuş takımına yaz")) { _, w ->
                when (w) {
                    0 -> placeCall(num)
                    1 -> try {
                        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num))))
                    } catch (e: Exception) {
                        Toast.makeText(this, "Mesaj uygulaması bulunamadı", Toast.LENGTH_SHORT).show()
                    }
                    2 -> {
                        number = StringBuilder(num)
                        updateNumber()
                        showTab(0)
                    }
                }
            }.show()
    }

    // ------------------------------------------------------------ arama başlatma

    private fun placeCall(num: String) {
        if (num.isBlank()) return
        if (!has(Manifest.permission.CALL_PHONE)) {
            pendingCall = num
            requestPermissions(
                arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG),
                100
            )
            return
        }
        try {
            val tm = getSystemService(Context.TELECOM_SERVICE) as TelecomManager
            tm.placeCall(Uri.fromParts("tel", num, null), Bundle())
        } catch (e: Exception) {
            Toast.makeText(this, "Arama başlatılamadı: " + e.message, Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        loadAll()
        val p = pendingCall
        pendingCall = null
        if (p != null && has(Manifest.permission.CALL_PHONE)) placeCall(p)
    }
}
