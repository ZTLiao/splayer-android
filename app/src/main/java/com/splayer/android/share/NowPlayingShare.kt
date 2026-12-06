package com.splayer.android.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import androidx.core.content.FileProvider
import coil.executeBlocking
import coil.request.ImageRequest
import com.splayer.android.SPlayerApplication
import com.splayer.android.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** “正在播放”分享卡片：对应 Discord RPC 的状态展示能力。 */
object NowPlayingShare {

    suspend fun share(context: Context, song: Song, lyric: String?): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext as SPlayerApplication
            val coverUrl = song.cover
            val cover = if (!coverUrl.isNullOrBlank()) {
                runCatching { app.newImageLoader().executeBlocking(ImageRequest.Builder(context).data(coverUrl).build()).drawable }
                    .getOrNull()?.toBitmap()
            } else null

            val bitmap = renderCard(context, song, lyric.orEmpty(), cover)
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "splayer-now-playing.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 92, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "正在播放：${song.name} - ${song.artistText}")
                putExtra(Intent.EXTRA_TEXT, buildText(song, lyric))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(Intent.createChooser(intent, "分享正在播放"))
            }
            true
        }.getOrDefault(false)
    }

    fun buildText(song: Song, lyric: String?): String = buildString {
        append("♪ 正在播放：${song.name} — ${song.artistText}\n")
        append("专辑：${song.album.name}\n")
        if (!lyric.isNullOrBlank()) append("「$lyric」\n")
        append("— SPlayer Android")
    }

    private fun renderCard(context: Context, song: Song, lyric: String, cover: Bitmap?): Bitmap {
        val size = 1080
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(),
                intArrayOf(0xFF101018.toInt(), 0xFF1B1B2A.toInt(), 0xFF0C0C12.toInt()),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bg)

        val coverSize = 760
        val left = (size - coverSize) / 2f
        if (cover != null && !cover.isRecycled) {
            val safe = if (cover.config == Bitmap.Config.HARDWARE) cover.copy(Bitmap.Config.ARGB_8888, false) else cover
            val dst = android.graphics.RectF(left, 90f, left + coverSize, 90f + coverSize)
            val src = android.graphics.Rect(0, 0, safe.width, safe.height)
            runCatching { canvas.drawBitmap(safe, src, dst, paint) }
        } else {
            paint.color = 0xFF2A2A3A.toInt()
            canvas.drawRoundRect(left, 90f, left + coverSize, 850f, 36f, 36f, paint)
            paint.color = Color.WHITE
            paint.textSize = 180f
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("♪", size / 2f, 520f, paint)
        }

        paint.textAlign = Paint.Align.CENTER
        paint.color = Color.WHITE
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = 62f
        canvas.drawText(ellipsize(song.name, 22), size / 2f, 940f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 38f
        paint.color = 0xFFBBBBCC.toInt()
        canvas.drawText(ellipsize(song.artistText, 30), size / 2f, 992f, paint)

        if (lyric.isNotBlank()) {
            paint.textSize = 32f
            paint.color = 0xFF88E0C8.toInt()
            canvas.drawText("「${ellipsize(lyric, 30)}」", size / 2f, 1044f, paint)
        }
        return bitmap
    }

    private fun ellipsize(text: String, max: Int): String =
        if (text.length <= max) text else text.take(max - 1) + "…"

    private fun android.graphics.drawable.Drawable.toBitmap(): Bitmap? = when (this) {
        is BitmapDrawable -> bitmap.let {
            if (it.config == Bitmap.Config.HARDWARE || it.isRecycled) it.copy(Bitmap.Config.ARGB_8888, false) else it
        }
        else -> {
            val result = Bitmap.createBitmap(760, 760, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            setBounds(0, 0, 760, 760)
            draw(canvas)
            result
        }
    }
}
