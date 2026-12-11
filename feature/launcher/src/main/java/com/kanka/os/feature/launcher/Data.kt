package com.kanka.os.feature.launcher

import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.os.Bundle
import android.view.View
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Process
import android.os.UserHandle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import android.widget.Toast
import com.kanka.os.core.common.CrashReporter
import com.kanka.os.core.common.Nav
import com.kanka.os.core.model.AppEntry
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepository @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val la: LauncherApps = ctx.getSystemService(LauncherApps::class.java)
    private val me: UserHandle = Process.myUserHandle()

    /** LauncherApps.Callback ile paket kur/kaldır/güncelle olaylarına tepki veren reaktif liste. */
    fun apps(): Flow<List<AppEntry>> = callbackFlow {
        fun load() { launch(Dispatchers.IO) { trySend(query()) } }
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: UserHandle?) = load()
            override fun onPackageAdded(packageName: String?, user: UserHandle?) = load()
            override fun onPackageChanged(packageName: String?, user: UserHandle?) = load()
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = load()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) = load()
        }
        la.registerCallback(cb)
        load()
        awaitClose { la.unregisterCallback(cb) }
    }

    private fun query(): List<AppEntry> = la.getActivityList(null, me)
        .filter { !(it.applicationInfo.packageName == ctx.packageName && it.componentName.className == Nav.LAUNCHER) }
        .map { AppEntry(it.label.toString(), it.applicationInfo.packageName, it.componentName.className) }

    fun launch(e: AppEntry, options: Bundle? = null) {
        val cn = ComponentName(e.pkg, e.cls)
        val intent = if (e.pkg == ctx.packageName) {
            // Kendi uygulamalarımız: LAUNCHER intent'i yerine doğrudan açık intent (ayrı görevde açılır).
            Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        try {
            ctx.startActivity(intent, options)
        } catch (ex: Exception) {
            CrashReporter.record(ctx, ex, "AÇILAMADI ${e.cls}")
            Toast.makeText(ctx, "Açılamadı: ${ex.javaClass.simpleName} ${ex.message.orEmpty().take(80)}", Toast.LENGTH_LONG).show()
        }
    }

    /** Uzun basma kısayolları sadece varsayılan launcher iken döner. */
    fun shortcuts(pkg: String): List<ShortcutInfo> = try {
        val q = LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
        )
        la.getShortcuts(q, me)?.filter { it.isEnabled } ?: emptyList()
    } catch (e: Exception) { emptyList() }

    fun startShortcut(s: ShortcutInfo) { try { la.startShortcut(s, null, null) } catch (_: Exception) {} }
}

@Singleton
class BadgeRepository @Inject constructor() {
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()
    fun set(m: Map<String, Int>) { _counts.value = m }
}

@AndroidEntryPoint
class BadgeService : NotificationListenerService() {
    @Inject lateinit var badges: BadgeRepository
    override fun onListenerConnected() = recompute()
    override fun onNotificationPosted(sbn: StatusBarNotification?) = recompute()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = recompute()
    private fun recompute() {
        val m = try {
            activeNotifications.filter { !it.isOngoing }.groupingBy { it.packageName }.eachCount()
        } catch (e: Exception) { emptyMap() }
        badges.set(m)
    }
}

@Singleton
class WidgetHost @Inject constructor(@ApplicationContext ctx: Context) {
    val host = AppWidgetHost(ctx, 1024)
    val mgr: AppWidgetManager = AppWidgetManager.getInstance(ctx)
}

object IconLoader {
    private val cache = LruCache<String, ImageBitmap>(300)

    fun load(ctx: Context, e: AppEntry, px: Int): ImageBitmap {
        val k = "${e.key}@$px"
        cache.get(k)?.let { return it }
        val d = try { ctx.packageManager.getActivityIcon(ComponentName(e.pkg, e.cls)) }
        catch (_: Exception) { ctx.packageManager.defaultActivityIcon }
        val bmp = render(d, px).asImageBitmap()
        cache.put(k, bmp)
        return bmp
    }

    /** Adaptive ikonların katmanlarını maskesiz çizer; şekli Compose tarafında biz veririz. */
    private fun render(d: Drawable, px: Int): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        if (d is AdaptiveIconDrawable) {
            val lo = (-px * 0.25f).toInt(); val hi = (px * 1.25f).toInt()
            d.background?.apply { setBounds(lo, lo, hi, hi); draw(c) }
            d.foreground?.apply { setBounds(lo, lo, hi, hi); draw(c) }
        } else {
            d.setBounds(0, 0, px, px); d.draw(c)
        }
        return bmp
    }
}

/** Dokunulan ikonun ekran koordinatını saklar; uygulama o ikondan büyüyerek açılır. */
object LaunchAnim {
    private var view: View? = null
    private var rect: androidx.compose.ui.geometry.Rect? = null

    fun set(v: View, r: androidx.compose.ui.geometry.Rect) { view = v; rect = r }

    fun take(): Bundle? {
        val v = view; val r = rect
        view = null; rect = null
        if (v == null || r == null) return null
        return ActivityOptions.makeScaleUpAnimation(
            v, r.left.toInt(), r.top.toInt(), r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1),
        ).toBundle()
    }
}
