package com.kanka.os.feature.notes

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.kanka.os.core.common.Nav
import com.kanka.os.core.data.NoteDao
import com.kanka.os.core.data.NoteEntity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class NoteWidgetProvider : AppWidgetProvider() {
    @Inject lateinit var dao: NoteDao

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val n = dao.latest()
                ids.forEach { mgr.updateAppWidget(it, views(context, n)) }
            } finally { pending.finish() }
        }
    }

    private fun views(ctx: Context, n: NoteEntity?): RemoteViews {
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return RemoteViews(ctx.packageName, R.layout.widget_note).apply {
            setTextViewText(R.id.title, n?.title?.ifBlank { "Not" } ?: "Henüz not yok")
            setTextViewText(R.id.body, n?.body ?: "Yeni not eklemek için dokun.")
            setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(ctx, 10, Nav.notes(), flags))
            setOnClickPendingIntent(R.id.add, PendingIntent.getActivity(ctx, 11, Nav.notes(true), flags))
        }
    }

    companion object {
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, NoteWidgetProvider::class.java))
            if (ids.isNotEmpty()) ctx.sendBroadcast(
                Intent(ctx, NoteWidgetProvider::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            )
        }
    }
}
