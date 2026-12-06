package com.splayer.android.lyric

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.splayer.android.MainActivity
import com.splayer.android.R
import com.splayer.android.data.prefs.SettingsStore
import com.splayer.android.playback.PlayerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class LyricNotificationManager(
    private val context: Context,
    private val settings: SettingsStore,
    private val player: PlayerManager,
    private val lyrics: LyricEngine
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager = NotificationManagerCompat.from(context)
    private val channelId = "splayer_lyric"

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "状态栏歌词", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        scope.launch {
            player.snapshot.collectLatest {
                render()
            }
        }
        scope.launch {
            lyrics.currentLine.collectLatest { render() }
        }
        scope.launch {
            settings.settings.collectLatest { render() }
        }
    }

    private fun render() {
        val s = settings.settings.value
        val snap = player.snapshot.value
        val line = lyrics.currentLine.value
        val song = snap.song
        if (!s.statusBarLyric || !snap.isPlaying || song == null || line == null || line.text.isBlank()) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        if (!manager.areNotificationsEnabled()) return
        val next = lyrics.nextLineText()
        val views = android.widget.RemoteViews(context.packageName, R.layout.notification_lyric)
        views.setTextViewText(R.id.lyric_current, line.text)
        views.setTextViewText(R.id.lyric_next, if (next.isNotBlank()) next else "${song.name} · ${song.artistText}")
        // 锁屏媒体页使用更大的歌词布局，公共可见无需解锁
        val lockViews = android.widget.RemoteViews(context.packageName, R.layout.notification_lyric_lock)
        lockViews.setTextViewText(R.id.lyric_current, line.text)
        lockViews.setTextViewText(R.id.lyric_next, if (next.isNotBlank()) next else "${song.name} · ${song.artistText}")
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_note)
            .setCustomContentView(views)
            .setCustomBigContentView(lockViews)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(pending)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    companion object {
        const val NOTIFICATION_ID = 2048
    }
}