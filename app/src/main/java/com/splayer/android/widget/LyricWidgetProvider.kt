package com.splayer.android.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.splayer.android.SPlayerApplication

/** 桌面歌词小组件：等价于 Windows 任务栏歌词的 Android 常驻形态。 */
class LyricWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        LyricWidgetUpdater.push(context, manager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val player = runCatching { (context.applicationContext as SPlayerApplication).container.player }.getOrNull()
        when (intent.action) {
            ACTION_TOGGLE -> player?.toggle()
            ACTION_NEXT -> player?.next()
            ACTION_PREV -> player?.previous()
            ACTION_OPEN -> {
                val open = Intent(context, Class.forName("com.splayer.android.MainActivity"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                runCatching { context.startActivity(open) }
            }
            else -> super.onReceive(context, intent)
        }
        if (intent.action == ACTION_TOGGLE || intent.action == ACTION_NEXT || intent.action == ACTION_PREV) {
            LyricWidgetUpdater.push(context)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "com.splayer.android.widget.TOGGLE"
        const val ACTION_NEXT = "com.splayer.android.widget.NEXT"
        const val ACTION_PREV = "com.splayer.android.widget.PREV"
        const val ACTION_OPEN = "com.splayer.android.widget.OPEN"

        fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
            .getAppWidgetIds(ComponentName(context, LyricWidgetProvider::class.java))
    }
}
