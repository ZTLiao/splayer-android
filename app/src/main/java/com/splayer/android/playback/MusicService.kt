package com.splayer.android.playback

import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.splayer.android.SPlayerApplication
import com.splayer.android.dsp.Equalizer
import com.splayer.android.dsp.ProAudioProcessor

class MusicService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val container = (application as SPlayerApplication).container

        // 变调使用 ExoPlayer 原生 PlaybackParameters.pitch（底层 Sonic），
        // 见 PlayerManager.applyPlaybackParameters；自定义链路只做等帧数的
        // EQ / 响度 / 限幅，绝不改变采样帧数，避免再次出现 underrun。
        val proAudio = ProAudioProcessor {
            val s = container.settings.settings.value
            ProAudioProcessor.Config(
                eqEnabled = s.eqEnabled,
                eqGains = Equalizer.decode(s.eqGains),
                normalizeEnabled = s.volumeNormalization,
                targetLufs = s.targetLufs,
                limiterEnabled = s.limiterEnabled
            )
        }
        // 律动采集：从处理后的输出 PCM 取频谱，无需录音权限
        val tee = TeeAudioProcessor(AudioSpectrum.sink)
        val processors = arrayOf<androidx.media3.common.audio.AudioProcessor>(proAudio, tee)
        val renderersFactory = AudioRenderersFactory(this) { processors }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(container.playerDataSourceFactory.factory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) AudioSpectrum.release()
            }
        })
        // 显式授予全部标准会话与播放器指令，确保耳机 / 车机 / 蓝牙媒体键可用。
        session = MediaSession.Builder(this, player)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controllerInfo: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult = MediaSession.ConnectionResult.accept(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS,
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                )
            })
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        AudioSpectrum.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
