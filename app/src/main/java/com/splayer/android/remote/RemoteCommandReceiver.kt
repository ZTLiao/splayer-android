package com.splayer.android.remote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.gson.JsonObject
import com.splayer.android.SPlayerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 外部自动化入口：Tasker / ADB / 快捷指令可通过广播控制播放器，
 * 等价于桌面端的全局快捷键 / 插件触发。
 *
 * 用法：am broadcast -a com.splayer.android.REMOTE_COMMAND --es action next
 */
class RemoteCommandReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val app = context.applicationContext as? SPlayerApplication ?: return
        val token = app.container.settings.settings.value.remoteToken.trim()
        if (token.isNotBlank() && intent.getStringExtra("token") != token) return

        val action = intent.getStringExtra("action") ?: intent.getStringExtra("command") ?: return
        val json = JsonObject().apply {
            addProperty("action", action)
            intent.getStringExtra("query")?.let { addProperty("query", it) }
            intent.getStringExtra("token")?.let { addProperty("token", it) }
            intent.getLongExtra("position", -1).takeIf { it >= 0 }?.let { addProperty("position", it) }
            intent.getFloatExtra("semitones", Float.NaN).takeIf { !it.isNaN() }?.let { addProperty("semitones", it.toDouble()) }
        }
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                CommandDispatcher.execute(app, json)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION = "com.splayer.android.REMOTE_COMMAND"
    }
}
