package com.splayer.android.playback

import android.content.Context
import android.os.Handler
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import java.util.ArrayList

/**
 * 在 Media3 1.4.1 中，ExoPlayer.Builder 不支持直接设置 AudioProcessorChain，
 * 需通过 RenderersFactory 注入带自定义链的 DefaultAudioSink。
 */
@UnstableApi
class AudioRenderersFactory(
    context: Context,
    private val processors: () -> Array< androidx.media3.common.audio.AudioProcessor >
) : DefaultRenderersFactory(context) {

    private val appContext = context.applicationContext

    override fun buildAudioRenderers(
        context: Context,
        extensionRendererMode: Int,
        mediaCodecSelector: MediaCodecSelector,
        enableDecoderFallback: Boolean,
        audioSink: AudioSink,
        eventHandler: Handler,
        eventListener: AudioRendererEventListener,
        out: ArrayList<Renderer>
    ) {
        val customSink = DefaultAudioSink.Builder(appContext)
            .setAudioProcessorChain(
                DefaultAudioSink.DefaultAudioProcessorChain(*processors())
            )
            .build()
        out.add(
            MediaCodecAudioRenderer(
                context,
                codecAdapterFactory,
                mediaCodecSelector,
                enableDecoderFallback,
                eventHandler,
                eventListener,
                customSink
            )
        )
    }
}
