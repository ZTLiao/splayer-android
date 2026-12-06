package com.splayer.android.playback

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.splayer.android.data.api.NeteaseApi
import com.splayer.android.data.api.scrobble
import com.splayer.android.data.lastfm.LastFmApi
import com.splayer.android.data.listenbrainz.ListenBrainzApi
import com.splayer.android.data.local.PlaylistStore
import com.splayer.android.data.model.Quality
import com.splayer.android.data.model.Song
import com.splayer.android.data.subsonic.SubsonicApi
import com.splayer.android.data.prefs.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min

data class PlayerSnapshot(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val position: Long = 0,
    val duration: Long = 0,
    val buffered: Long = 0,
    val playbackState: Int = Player.STATE_IDLE,
    val currentIndex: Int = 0,
    val song: Song? = null,
    val error: String? = null
)

class PlayerManager(
    private val context: Context,
    private val api: NeteaseApi,
    private val settings: SettingsStore,
    private val playlists: PlaylistStore,
    private val lastFm: LastFmApi,
    private val subsonic: SubsonicApi,
    private val dataSourceFactory: PlayerDataSourceFactory? = null,
    private val listenBrainz: ListenBrainzApi? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var fadeJob: Job? = null
    private var sleepJob: Job? = null
    private var tickerJob: Job? = null
    private var lastScrobbleKey: String = ""
    private var lastNowPlayingKey: String = ""
    private var historySavedKey: String = ""
    private var currentSongKey: String = ""
    private var lastNeteaseScrobbleKey: String = ""
    private var lastBroadcastPlaying: Boolean? = null

    private val _snapshot = MutableStateFlow(PlayerSnapshot())
    val snapshot: StateFlow<PlayerSnapshot> = _snapshot.asStateFlow()

    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _abA = MutableStateFlow<Long?>(null)
    val abA: StateFlow<Long?> = _abA.asStateFlow()

    private val _abB = MutableStateFlow<Long?>(null)
    val abB: StateFlow<Long?> = _abB.asStateFlow()

    private val _sleepRemainingMs = MutableStateFlow<Long?>(null)
    val sleepRemainingMs: StateFlow<Long?> = _sleepRemainingMs.asStateFlow()

    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    /** 半音，支持 0.1 半音（10 音分）精度。 */
    private val _pitch = MutableStateFlow(0f)
    val pitch: StateFlow<Float> = _pitch.asStateFlow()

    private var retryCount = 0

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateSnapshot(player)
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                handleTransition(player)
            }
            if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) && player.playbackState == Player.STATE_IDLE) {
                player.playerError?.let { error ->
                    _snapshot.value = _snapshot.value.copy(error = friendlyError(error))
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // 网络类错误自动重试一次（ExoPlayer 对 IO 错误会自行重连，
            // 这里仅对可恢复错误做有限重试，避免无限循环）。
            val recoverable = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
            if (recoverable && retryCount < 1 && controller?.hasNextMediaItem() == true) {
                retryCount++
                controller?.prepare()
                controller?.play()
                return
            }
            _snapshot.value = _snapshot.value.copy(error = friendlyError(error))
        }
    }

    init {
        _pitch.value = (settings.settings.value.pitchSemitones + settings.settings.value.pitchFine)
            .coerceIn(-12f, 12f)
        _speed.value = settings.settings.value.playbackSpeed.coerceIn(0.5f, 2f)
        connect()
        startTicker()
    }

    /** 小数半音 -> Media3 pitch 倍率：2^(n/12)，0 半音为 1.0。 */
    private fun pitchRatio(): Float {
        val semis = _pitch.value
        return if (semis == 0f) 1f else Math.pow(2.0, semis.toDouble() / 12.0).toFloat()
    }

    /** 统一通过 ExoPlayer 原生 PlaybackParameters 应用倍速与变调。 */
    private fun applyPlaybackParameters() {
        controller?.setPlaybackParameters(PlaybackParameters(_speed.value, pitchRatio()))
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { c ->
                controller = c
                c.addListener(playerListener)
                _snapshot.value = _snapshot.value.copy(connected = true)
                applyPlaybackParameters()
                restoreQueue(c)
                updateSnapshot(c)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /** 应用重启后恢复上次播放队列与位置，不自动开始播放。 */
    private fun restoreQueue(c: MediaController) {
        val saved = settings.settings.value
        if (saved.savedQueue.isEmpty() || c.mediaItemCount > 0) return
        val index = saved.savedQueueIndex.coerceIn(0, saved.savedQueue.lastIndex)
        runCatching {
            c.setMediaItems(
                saved.savedQueue.map { buildMediaItem(it, saved.quality) },
                index,
                0L
            )
            c.prepare()
            _queue.value = saved.savedQueue
        }
    }

    private fun persistQueue(index: Int = _snapshot.value.currentIndex) {
        settings.update { s ->
            s.copy(savedQueue = _queue.value, savedQueueIndex = index.coerceAtLeast(0))
        }
    }

    private suspend fun awaitController(timeoutMs: Long = 10_000): MediaController? {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            controller?.let { return it }
            delay(60)
        }
        return controller
    }

    private fun friendlyError(error: PlaybackException): String {
        val msg = error.errorCodeName
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "网络连接失败，请检查网络或 API 地址"
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "音频请求失败，可能没有版权或需要登录"
            PlaybackException.ERROR_CODE_DECODING_FAILED -> "音频解码失败，请尝试切换音质"
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW -> "播放位置已过期"
            else -> error.message ?: "播放失败 ($msg)"
        }
    }

    private fun buildMediaItem(song: Song, quality: Quality): MediaItem {
        val uri: Uri = when {
            song.isLocal && song.localPath != null -> Uri.fromFile(File(song.localPath))
            song.isLocal && !song.localUri.isNullOrBlank() -> Uri.parse(song.localUri)
            (song.isSubsonic || song.source == "jellyfin" || song.source == "emby") &&
                !song.streamUrl.isNullOrBlank() -> Uri.parse(song.streamUrl)
            song.source == "qqmusic" || song.source == "kugou" ->
                Uri.Builder().scheme("splayer").authority("song")
                    .appendPath(song.id.toString())
                    .appendQueryParameter("level", quality.apiValue)
                    .appendQueryParameter("source", song.source)
                    .appendQueryParameter("payload", song.toJson())
                    .build()
            else -> Uri.parse("splayer://song/${song.id}?level=${quality.apiValue}")
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(song.displayName)
            .setArtist(song.artistText)
            .setAlbumTitle(song.album.name)
            .setArtworkUri(song.cover?.let(Uri::parse))
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setExtras(Bundle().apply { putString("song", song.toJson()) })
            .build()
        return MediaItem.Builder()
            .setMediaId("${song.source}:${song.id}")
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun playSongs(songs: List<Song>, startIndex: Int = 0, autoPlay: Boolean = true) {
        if (songs.isEmpty()) return
        val playable = if (settings.settings.value.localOnly) songs.filter { it.isLocal } else songs
        if (playable.isEmpty()) return
        val index = startIndex.coerceIn(0, playable.lastIndex)
        _queue.value = playable
        persistQueue(index)
        scope.launch {
            val c = awaitController() ?: return@launch
            val quality = settings.settings.value.quality
            val items = playable.map { buildMediaItem(it, quality) }
            c.setMediaItems(items, index, 0L)
            c.prepare()
            if (autoPlay) {
                c.play()
                fadeIn(c)
            }
            _snapshot.value = _snapshot.value.copy(error = null)
        }
    }

    fun playSong(song: Song, queue: List<Song> = listOf(song)) {
        val index = queue.indexOfFirst { it.id == song.id && it.source == song.source }.coerceAtLeast(0)
        playSongs(queue, index)
    }

    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) pauseWithFade() else {
            c.play()
            fadeIn(c)
        }
    }

    fun play() {
        val c = controller ?: return
        c.play()
        fadeIn(c)
    }

    fun pause() {
        val c = controller ?: return
        if (settings.settings.value.fade && c.isPlaying) {
            fadeOutThen(c) { it.pause() }
        } else c.pause()
    }

    fun pauseWithFade() = pause()

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0))
    }

    fun seekToIndex(index: Int) {
        val c = controller ?: return
        c.seekTo(index.coerceIn(0, (c.mediaItemCount - 1).coerceAtLeast(0)), 0L)
    }

    fun setShuffle(enabled: Boolean) {
        _shuffle.value = enabled
        controller?.shuffleModeEnabled = enabled
    }

    fun toggleShuffle() = setShuffle(!_shuffle.value)

    fun cycleRepeatMode() {
        val next = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        _repeatMode.value = next
        controller?.repeatMode = next
    }

    fun setSpeed(value: Float) {
        val v = value.coerceIn(0.5f, 2f)
        _speed.value = v
        applyPlaybackParameters()
        settings.update { it.copy(playbackSpeed = v) }
    }

    /** 变调：整半音快捷入口。 */
    fun setPitch(semitones: Int) = setPitchFine(semitones.toFloat())

    /**
     * 精细变调：0.1 半音（10 音分）步进，±12 半音。
     * 使用 ExoPlayer 原生 pitch（Sonic），保持输出缓冲连续，不引入 JNI underrun。
     */
    fun setPitchFine(semitones: Float) {
        val v = ((semitones * 10).toInt().toFloat() / 10f).coerceIn(-12f, 12f)
        _pitch.value = v
        applyPlaybackParameters()
        settings.update {
            it.copy(
                pitchSemitones = v.toInt(),
                pitchFine = (v - v.toInt()).coerceIn(-0.9f, 0.9f)
            )
        }
    }

    fun addToQueue(song: Song, next: Boolean = false) {
        val c = controller ?: return
        val index = if (next) c.currentMediaItemIndex + 1 else c.mediaItemCount
        c.addMediaItem(index, buildMediaItem(song, settings.settings.value.quality))
        _queue.value = _queue.value.toMutableList().apply {
            add(index.coerceIn(0, size), song)
        }
        persistQueue()
    }

    fun addAllToQueue(songs: List<Song>, next: Boolean = false) {
        if (songs.isEmpty()) return
        val c = controller ?: return
        val index = if (next) c.currentMediaItemIndex + 1 else c.mediaItemCount
        val quality = settings.settings.value.quality
        c.addMediaItems(index, songs.map { buildMediaItem(it, quality) })
        _queue.value = _queue.value.toMutableList().apply {
            addAll(index.coerceIn(0, size), songs)
        }
        persistQueue()
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.removeMediaItem(index)
            _queue.value = _queue.value.toMutableList().apply {
                if (index in indices) removeAt(index)
            }
            persistQueue()
        }
    }

    /** 队列拖拽排序：同步更新 Media3 播放列表与本地队列。 */
    fun moveQueueItem(from: Int, to: Int) {
        val list = _queue.value
        if (from !in list.indices || to !in list.indices || from == to) return
        val reordered = list.toMutableList().apply { add(to, removeAt(from)) }
        _queue.value = reordered
        controller?.moveMediaItem(from, to)
        persistQueue(_snapshot.value.currentIndex.let { index ->
            when {
                index == from -> to
                from < to && index in (from + 1)..to -> index - 1
                from > to && index in to until from -> index + 1
                else -> index
            }
        })
    }

    fun clearQueue() {
        controller?.clearMediaItems()
        _queue.value = emptyList()
        persistQueue(0)
    }

    fun switchQuality(quality: Quality) {
        settings.update { it.copy(quality = quality) }
        val c = controller ?: return
        val song = _snapshot.value.song ?: return
        if (song.isLocal || song.isSubsonic) return
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val wasPlaying = c.isPlaying
        c.replaceMediaItem(index, buildMediaItem(song, quality))
        c.prepare()
        c.seekTo(index, position)
        if (wasPlaying) c.play()
    }

    fun retry() {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        val position = c.currentPosition
        val wasPlaying = c.isPlaying
        c.prepare()
        c.seekTo(index, position)
        if (wasPlaying) c.play()
    }

    fun setAbA() {
        _abA.value = _snapshot.value.position
        if (_abB.value != null && _abB.value!! <= _snapshot.value.position) _abB.value = null
    }

    fun setAbB() {
        val b = _snapshot.value.position
        if (_abA.value != null && b > _abA.value!!) _abB.value = b
    }

    fun clearAb() {
        _abA.value = null
        _abB.value = null
    }

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _sleepRemainingMs.value = null
            return
        }
        val total = minutes * 60_000L
        _sleepRemainingMs.value = total
        sleepJob = scope.launch {
            var remaining = total
            while (remaining > 0 && isActive) {
                delay(1000)
                remaining -= 1000
                _sleepRemainingMs.value = remaining.coerceAtLeast(0)
            }
            if (remaining <= 0) {
                fadeOutThen(controller) { it.pause() }
                _sleepRemainingMs.value = null
            }
        }
    }

    fun cancelSleepTimer() = setSleepTimer(0)

    private fun fadeIn(c: MediaController) {
        if (!settings.settings.value.fade) {
            c.volume = 1f
            return
        }
        fadeJob?.cancel()
        val duration = settings.settings.value.fadeSeconds.coerceIn(0, 5) * 1000L
        if (duration == 0L) {
            c.volume = 1f
            return
        }
        fadeJob = scope.launch {
            val steps = 16
            for (i in 1..steps) {
                c.volume = i.toFloat() / steps
                delay(duration / steps)
            }
        }
    }

    private fun fadeOutThen(
        c: MediaController?,
        resetVolumeAfter: Boolean = true,
        action: (MediaController) -> Unit
    ) {
        if (c == null) return
        fadeJob?.cancel()
        val duration = settings.settings.value.fadeSeconds.coerceIn(0, 5) * 1000L
        fadeJob = scope.launch {
            if (duration > 0) {
                val steps = 16
                val start = c.volume
                for (i in steps downTo 1) {
                    c.volume = start * i / steps
                    delay(duration / steps)
                }
            }
            action(c)
            if (resetVolumeAfter) c.volume = 1f
        }
    }

    /** 自动混音：当前曲目末尾淡出并切到下一首，随后淡入，实现交叉淡入淡出。 */
    private var crossfadeTriggeredFor: String = ""

    private fun checkCrossfade(c: MediaController) {
        val s = settings.settings.value
        if (!s.automix || !s.fade || s.fadeSeconds <= 0 || !c.isPlaying || !c.hasNextMediaItem()) return
        val remaining = c.duration - c.currentPosition
        val window = s.fadeSeconds * 1000L
        if (remaining <= 0 || remaining > window) {
            if (remaining > window) crossfadeTriggeredFor = ""
            return
        }
        val marker = "${c.currentMediaItemIndex}:${c.currentMediaItem?.mediaId.orEmpty()}"
        if (crossfadeTriggeredFor == marker) return
        crossfadeTriggeredFor = marker
        fadeOutThen(c, resetVolumeAfter = false) { player ->
            player.seekToNextMediaItem()
            player.play()
            fadeIn(player)
        }
    }

    /** 自动混音：队列末尾按当前歌曲拉取相似歌曲续播。 */
    private var automixAppendedFor: String = ""

    private fun checkAutomixContinuation(c: MediaController) {
        val s = settings.settings.value
        if (!s.automix || c.hasNextMediaItem()) return
        val current = _snapshot.value.song ?: return
        val remaining = c.duration - c.currentPosition
        if (remaining <= 0 || remaining > 15_000) return
        val marker = "${current.source}:${current.id}"
        if (automixAppendedFor == marker) return
        automixAppendedFor = marker
        scope.launch {
            runCatching { api.simiSongs(current.id) }.getOrNull()
                ?.filter { it.available && it.id != current.id }
                ?.take(10)
                ?.takeIf { it.isNotEmpty() }
                ?.let { addAllToQueue(it) }
        }
    }

    /** 播放中提前解析下一首直链，降低切歌等待。 */
    private var preloadedKey: String = ""

    private fun preloadNext(c: MediaController) {
        val factory = dataSourceFactory ?: return
        val song = _queue.value.getOrNull(c.currentMediaItemIndex + 1) ?: return
        val quality = settings.settings.value.quality
        val key = "${song.source}:${song.id}:${quality.apiValue}"
        if (key == preloadedKey) return
        preloadedKey = key
        scope.launch { factory.preload(song, quality) }
    }

    private fun startTicker() {
        tickerJob = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null) {
                    updateSnapshot(c)
                    checkAbLoop(c)
                    checkCrossfade(c)
                    checkAutomixContinuation(c)
                    preloadNext(c)
                    trackPlayback(c)
                    if (lastBroadcastPlaying != c.isPlaying) {
                        lastBroadcastPlaying = c.isPlaying
                        broadcastNowPlaying()
                    }
                }
                delay(if (c?.isPlaying == true) 100 else 500)
            }
        }
    }

    private fun songOf(item: MediaItem?): Song? =
        item?.mediaMetadata?.extras?.getString("song")?.let(Song::fromJson)

    private fun updateSnapshot(c: Player) {
        val song = if (c.mediaItemCount == 0) null else songOf(c.currentMediaItem) ?: _snapshot.value.song
        _snapshot.value = _snapshot.value.copy(
            connected = true,
            isPlaying = c.isPlaying,
            position = c.currentPosition.coerceAtLeast(0),
            duration = c.duration.takeIf { it > 0 } ?: song?.duration ?: 0,
            buffered = c.bufferedPosition,
            playbackState = c.playbackState,
            currentIndex = c.currentMediaItemIndex,
            song = song
        )
    }

    private var lastSkippedKey: String = ""

    /** 跳过关键词 / 显式内容过滤，命中时自动切下一首。 */
    private fun shouldSkip(song: Song): Boolean {
        val s = settings.settings.value
        if (s.skipExplicit && song.explicit) return true
        val keywords = s.skipKeywords.split(",", "，", "\n")
            .map { it.trim() }.filter { it.isNotBlank() }
        if (keywords.isEmpty()) return false
        val target = "${song.name} ${song.artistText}"
        return keywords.any { target.contains(it, ignoreCase = true) }
    }

    private fun handleTransition(player: Player) {
        val song = songOf(player.currentMediaItem)
        _snapshot.value = _snapshot.value.copy(song = song, error = null)
        if (song != null && shouldSkip(song)) {
            val key = "${song.source}:${song.id}"
            if (lastSkippedKey != key && player.hasNextMediaItem()) {
                lastSkippedKey = key
                player.seekToNextMediaItem()
            }
        }
        if (song != null) {
            val songKey = "${song.source}:${song.id}"
            if (songKey != currentSongKey) {
                currentSongKey = songKey
                retryCount = 0
                lastScrobbleKey = ""
                historySavedKey = ""
                lastNowPlayingKey = ""
                lastNeteaseScrobbleKey = ""
            }
            if (settings.settings.value.scrobbleEnabled) {
                scope.launch { lastFm.updateNowPlaying(song) }
                listenBrainz?.let { api -> scope.launch { api.updateNowPlaying(song) } }
            }
            broadcastNowPlaying(song, player.isPlaying)
        }
    }

    /** 对外广播正在播放状态，Tasker / 自动化工具可通过 Broadcast Intent 接收。 */
    fun broadcastNowPlaying(song: Song? = _snapshot.value.song, playing: Boolean = _snapshot.value.isPlaying) {
        val intent = Intent(ACTION_NOW_PLAYING).setPackage(context.packageName).apply {
            putExtra("title", song?.name.orEmpty())
            putExtra("artist", song?.artistText.orEmpty())
            putExtra("album", song?.album?.name.orEmpty())
            putExtra("playing", playing)
            putExtra("position", _snapshot.value.position)
            putExtra("duration", _snapshot.value.duration)
        }
        runCatching { context.sendBroadcast(intent) }
    }

    private fun checkAbLoop(c: Player) {
        val b = _abB.value ?: return
        val a = _abA.value ?: return
        if (c.isPlaying && c.currentPosition >= b) {
            c.seekTo(a)
        }
    }

    private fun trackPlayback(c: Player) {
        val song = _snapshot.value.song ?: return
        if (!c.isPlaying) return
        val pos = c.currentPosition
        val duration = if (c.duration > 0) c.duration else song.duration
        val key = "${song.source}:${song.id}"
        if (pos in 5_000..7_000 && historySavedKey != key) {
            historySavedKey = key
            playlists.addHistory(song)
        }
        if (settings.settings.value.scrobbleEnabled && lastScrobbleKey != key &&
            (pos >= min(duration / 2, 240_000) || pos >= 240_000)) {
            lastScrobbleKey = key
            scope.launch { lastFm.scrobble(song) }
            listenBrainz?.let { api -> scope.launch { api.scrobble(song) } }
            if (song.source == "netease" && lastNeteaseScrobbleKey != key) {
                lastNeteaseScrobbleKey = key
                scope.launch { runCatching { api.scrobble(song.id, 0, duration / 1000) } }
            }
            if (song.isSubsonic && song.subsonicServerId != null) {
                scope.launch { subsonicScrobble(song) }
            }
        }
    }

    private suspend fun subsonicScrobble(song: Song) {
        val id = song.subsonicSongId ?: return
        runCatching { subsonic.scrobble(song.subsonicServerId, id, true) }
    }

    companion object {
        const val ACTION_NOW_PLAYING = "com.splayer.android.NOW_PLAYING"
    }

    fun release() {
        tickerJob?.cancel()
        fadeJob?.cancel()
        sleepJob?.cancel()
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
    }
}