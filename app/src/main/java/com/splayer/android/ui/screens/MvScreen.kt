package com.splayer.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.splayer.android.data.model.Mv
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Loading

@OptIn(UnstableApi::class)
@Composable
fun MvScreen(container: AppContainer, id: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    var mv by remember { mutableStateOf<Mv?>(null) }
    var url by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = ExoPlayer.REPEAT_MODE_OFF
        }
    }
    LaunchedEffect(id) {
        runCatching {
            val detail = container.api.mvDetail(id)
            val stream = container.api.mvUrl(id)
            detail to stream
        }.onSuccess { (d, u) ->
            mv = d
            url = u
            if (u != null) {
                player.setMediaItem(MediaItem.fromUri(u))
                player.prepare()
                player.playWhenReady = true
            } else error = "无法获取 MV 地址"
        }.onFailure { error = it.message }
    }
    DisposableEffect(Unit) {
        onDispose { player.release() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    useController = true
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Column {
                    Text(mv?.name ?: "MV", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text(mv?.artistName.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                }
            }
            error?.let { Text(it, color = Color(0xFFFF6B6B), modifier = Modifier.padding(16.dp)) }
            if (url == null && error == null) Loading()
        }
    }
}