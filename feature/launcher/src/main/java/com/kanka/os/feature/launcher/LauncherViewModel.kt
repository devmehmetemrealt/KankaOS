package com.kanka.os.feature.launcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kanka.os.core.data.SettingsRepository
import com.kanka.os.core.model.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject

data class LauncherUi(
    val apps: List<AppEntry> = emptyList(),
    val prefs: LauncherPrefs = LauncherPrefs(),
    val layout: HomeLayout = HomeLayout(),
    val badges: Map<String, Int> = emptyMap(),
    val drawer: List<AppEntry> = emptyList(),
    val query: String = "",
) {
    val byKey: Map<String, AppEntry> by lazy { apps.associateBy { it.key } }
}

data class ShortcutRow(val label: String, val run: () -> Unit)

private data class Base(
    val apps: List<AppEntry>, val prefs: LauncherPrefs, val layout: HomeLayout,
    val counts: Map<String, Int>, val badges: Map<String, Int>,
)

@HiltViewModel
class LauncherViewModel @Inject constructor(
    private val repo: AppRepository,
    private val settings: SettingsRepository,
    badges: BadgeRepository,
    val widgetHost: WidgetHost,
) : ViewModel() {
    private val query = MutableStateFlow("")
    val drawerOpen = MutableStateFlow(false)

    private val base = combine(
        repo.apps(), settings.launcher, settings.homeLayout, settings.launchCounts, badges.counts,
    ) { a, p, l, c, b -> Base(a, p, l, c, b) }

    val ui: StateFlow<LauncherUi> = base.combine(query) { b, q ->
        val tr = Locale("tr")
        var list = b.apps.filter { it.key !in b.prefs.hidden }
        if (q.isNotBlank()) list = list.filter { it.label.contains(q.trim(), ignoreCase = true) }
        list = if (b.prefs.drawerSort == DrawerSort.USAGE)
            list.sortedWith(compareByDescending<AppEntry> { b.counts[it.key] ?: 0 }.thenBy { it.label.lowercase(tr) })
        else list.sortedBy { it.label.lowercase(tr) }
        LauncherUi(b.apps, b.prefs, b.layout, if (b.prefs.badges) b.badges else emptyMap(), list, q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LauncherUi())

    fun setQuery(q: String) { query.value = q }
    fun setDrawer(open: Boolean) { drawerOpen.value = open; if (!open) query.value = "" }

    fun launch(e: AppEntry) {
        repo.launch(e, LaunchAnim.take())
        setDrawer(false)
        viewModelScope.launch { settings.incrementLaunch(e.key) }
    }

    suspend fun shortcutRows(e: AppEntry): List<ShortcutRow> = withContext(Dispatchers.IO) {
        repo.shortcuts(e.pkg).take(4).map { s ->
            ShortcutRow(s.shortLabel?.toString() ?: s.id) { repo.startShortcut(s); setDrawer(false) }
        }
    }

    // ---- gizle / dock ----
    fun hide(e: AppEntry) { viewModelScope.launch { settings.updateLauncher { it.copy(hidden = it.hidden + e.key) } } }
    fun toggleDock(e: AppEntry) {
        viewModelScope.launch {
            settings.updateLauncher {
                val d = it.dock
                it.copy(dock = if (e.key in d) d - e.key else if (d.size < it.cols) d + e.key else d)
            }
        }
    }

    // ---- ana ekran düzeni ----
    private fun mutate(f: (HomeLayout, LauncherPrefs) -> HomeLayout) {
        viewModelScope.launch {
            val p = ui.value.prefs
            settings.updateHome { f(it, p) }
        }
    }

    private fun place(l: HomeLayout, item: HomeItem, cols: Int, cap: Int): HomeLayout {
        val pages = l.pages.map { it.toMutableList() }.toMutableList()
        fun cost(i: HomeItem): Int = if (i is HomeItem.Widget) cols else 1
        val c = cost(item)
        val idx = pages.indexOfFirst { pg -> pg.sumOf { cost(it) } + c <= cap }
        if (idx >= 0) pages[idx].add(item) else pages.add(mutableListOf(item))
        return HomeLayout(pages)
    }

    fun addToHome(e: AppEntry) = mutate { l, p ->
        val exists = l.pages.any { pg -> pg.any { it is HomeItem.App && it.key == e.key } }
        if (exists) l else place(l, HomeItem.App(e.key), p.cols, p.rows * p.cols)
    }

    fun removeFromHome(page: Int, index: Int) = mutate { l, _ ->
        val item = l.pages.getOrNull(page)?.getOrNull(index)
        if (item is HomeItem.Widget) widgetHost.host.deleteAppWidgetId(item.id)
        HomeLayout(l.pages.mapIndexed { i, pg -> if (i == page) pg.filterIndexed { j, _ -> j != index } else pg })
    }

    fun move(page: Int, index: Int, delta: Int) = mutate { l, _ ->
        HomeLayout(l.pages.mapIndexed { i, pg ->
            if (i != page) pg else {
                val t = index + delta
                if (t !in pg.indices) pg else pg.toMutableList().also { m -> val x = m[index]; m[index] = m[t]; m[t] = x }
            }
        })
    }

    fun addPage() = mutate { l, _ -> HomeLayout(l.pages + listOf(emptyList())) }

    fun addWidget(id: Int) = mutate { l, p -> place(l, HomeItem.Widget(id), p.cols, p.rows * p.cols) }

    fun newFolder(e: AppEntry) = mutate { l, p ->
        val stripped = HomeLayout(l.pages.map { pg -> pg.filterNot { it is HomeItem.App && it.key == e.key } })
        place(stripped, HomeItem.Folder(System.currentTimeMillis().toString(36), "Klasör", listOf(e.key)), p.cols, p.rows * p.cols)
    }

    fun addToFolder(folderId: String, e: AppEntry) = mutate { l, _ ->
        HomeLayout(l.pages.map { pg ->
            pg.filterNot { it is HomeItem.App && it.key == e.key }.map {
                if (it is HomeItem.Folder && it.id == folderId && e.key !in it.apps) it.copy(apps = it.apps + e.key) else it
            }
        })
    }

    fun removeFromFolder(folderId: String, key: String) = mutate { l, _ ->
        HomeLayout(l.pages.map { pg ->
            pg.map { if (it is HomeItem.Folder && it.id == folderId) it.copy(apps = it.apps - key) else it }
                .filterNot { it is HomeItem.Folder && it.apps.isEmpty() }
        })
    }

    fun renameFolder(folderId: String, name: String) = mutate { l, _ ->
        HomeLayout(l.pages.map { pg -> pg.map { if (it is HomeItem.Folder && it.id == folderId) it.copy(name = name) else it } })
    }
}
