package com.splayer.android.remote

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.splayer.android.R
import com.splayer.android.SPlayerApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** 全局快捷键的 Android 形态：下拉通知栏快捷磁贴，任意界面一键控制播放。 */
class PlaybackTileService : TileService() {
    private var scope: CoroutineScope? = null
    private var job: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val player = (application as? SPlayerApplication)?.container?.player ?: return
        job = scope?.launch {
            player.snapshot.collectLatest { render(it.isPlaying, it.song?.name.orEmpty()) }
        }
    }

    override fun onStopListening() {
        job?.cancel()
        scope?.cancel()
        scope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        (application as? SPlayerApplication)?.container?.player?.toggle()
    }

    private fun render(playing: Boolean, title: String) {
        val tile = qsTile ?: return
        tile.state = if (playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = title.takeIf { it.isNotBlank() } ?: "SPlayer"
        tile.contentDescription = if (playing) "正在播放，点击暂停" else "已暂停，点击播放"
        tile.icon = Icon.createWithResource(
            this,
            if (playing) R.drawable.ic_stat_note else android.R.drawable.ic_media_play
        )
        runCatching { tile.updateTile() }
    }
}
