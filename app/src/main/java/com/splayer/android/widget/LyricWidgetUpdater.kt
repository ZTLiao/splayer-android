package com.splayer.android.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.widget.RemoteViews
import coil.request.ImageRequest
import coil.executeBlocking
import com.splayer.android.R
import com.splayer.android.SPlayerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 把 PlayerManager + LyricEngine 的状态推送到桌面小组件。
 * 只有正在播放且有歌词时才刷新，避免频繁 Binder 事务。
 */
object LyricWidgetUpdater {
    private var scope: CoroutineScope? = null

    fun start(context: Context) {
        if (scope != null) return
        val app = context.applicationContext as? SPlayerApplication ?: return
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).apply {
            launch {
                combine(app.container.player.snapshot, app.container.lyrics.currentLine) { snap, line ->
                    Triple(snap.song?.id, snap.isPlaying, line?.text.orEmpty())
                }.distinctUntilChanged().collect {
                    push(context)
                }
            }
        }
        push(context)
    }

    fun stop() {
        scope?.cancel()
        scope = null
    }

    fun push(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        push(context, manager, LyricWidgetProvider.ids(context))
    }

    fun push(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val app = context.applicationContext as? SPlayerApplication ?: return
        if (!app.container.settings.settings.value.widgetLyric) {
            val empty = RemoteViews(context.packageName, R.layout.lyric_widget)
            empty.setTextViewText(R.id.widget_title, "SPlayer")
            empty.setTextViewText(R.id.widget_artist, "桌面歌词已在设置中关闭")
            empty.setTextViewText(R.id.widget_lyric, "")
            empty.setTextViewText(R.id.widget_lyric_next, "")
            runCatching { manager.updateAppWidget(ids, empty) }
            return
        }
        val snap = app.container.player.snapshot.value
        val line = app.container.lyrics.currentLine.value
        val next = app.container.lyrics.nextLineText()
        val views = RemoteViews(context.packageName, R.layout.lyric_widget)

        views.setTextViewText(R.id.widget_title, snap.song?.displayName ?: "SPlayer")
        views.setTextViewText(R.id.widget_artist, snap.song?.artistText ?: "暂无播放")
        views.setTextViewText(R.id.widget_lyric, line?.text?.takeIf { it.isNotBlank() } ?: "♪ 正在聆听 ♪")
        views.setTextViewText(R.id.widget_lyric_next, next.takeIf { it.isNotBlank() } ?: "")

        views.setImageViewResource(
            R.id.widget_toggle,
            if (snap.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        )
        views.setOnClickPendingIntent(R.id.widget_toggle, pending(context, LyricWidgetProvider.ACTION_TOGGLE, 1))
        views.setOnClickPendingIntent(R.id.widget_next, pending(context, LyricWidgetProvider.ACTION_NEXT, 2))
        views.setOnClickPendingIntent(R.id.widget_prev, pending(context, LyricWidgetProvider.ACTION_PREV, 3))
        views.setOnClickPendingIntent(R.id.widget_root, pending(context, LyricWidgetProvider.ACTION_OPEN, 4))

        val cover = snap.song?.cover?.takeIf { it.isNotBlank() }
        if (cover != null) {
            val loader = app.newImageLoader()
            val request = ImageRequest.Builder(context).data(cover).build()
            val bitmap = runCatching {
                val drawable = loader.executeBlocking(request).drawable
                toSmallBitmap(drawable)
            }.getOrNull()
            if (bitmap != null) views.setImageViewBitmap(R.id.widget_cover, bitmap)
            else views.setImageViewResource(R.id.widget_cover, R.drawable.ic_stat_note)
        } else {
            views.setImageViewResource(R.id.widget_cover, R.drawable.ic_stat_note)
        }

        runCatching { manager.updateAppWidget(ids, views) }
    }

    private fun pending(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, LyricWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun toSmallBitmap(drawable: android.graphics.drawable.Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap.config != Bitmap.Config.HARDWARE) {
            return Bitmap.createScaledBitmap(drawable.bitmap, 96, 96, true)
        }
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, 96, 96)
        drawable.draw(canvas)
        return bitmap
    }
}
