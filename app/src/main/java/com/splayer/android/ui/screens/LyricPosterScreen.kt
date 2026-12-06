package com.splayer.android.ui.screens

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import com.splayer.android.ui.theme.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import com.splayer.android.SPlayerApplication
import com.splayer.android.data.model.LyricLine
import com.splayer.android.data.model.Song
import com.splayer.android.di.AppContainer
import com.splayer.android.ui.components.BackButton
import com.splayer.android.ui.components.Cover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 歌词海报：把当前歌词、封面和歌曲信息合成为 9:16 图片保存到相册。 */
@Composable
fun LyricPosterScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snapshot by container.player.snapshot.collectAsState()
    val doc by container.lyrics.doc.collectAsState()
    val currentIndex by container.lyrics.currentIndex.collectAsState()
    val song = snapshot.song
    val line = doc.lines.getOrNull(currentIndex)
    var coverBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(song?.cover) {
        val url = song?.cover ?: return@LaunchedEffect
        coverBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val app = context.applicationContext as SPlayerApplication
                val request = ImageRequest.Builder(context).data(url).build()
                val loaded = app.newImageLoader().execute(request).drawable?.toBitmap() ?: return@withContext null
                // Coil 可能返回硬件位图，软件 Canvas 无法直接绘制，统一转成 ARGB_8888
                if (loaded.config == Bitmap.Config.HARDWARE) {
                    loaded.copy(Bitmap.Config.ARGB_8888, false)
                } else loaded
            }.getOrNull()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().padding(4.dp)) {
            BackButton(onBack)
            IconButton(
                onClick = {
                    if (song == null) return@IconButton
                    scope.launch {
                        val result = savePoster(context, song, line, coverBitmap)
                        Toast.makeText(
                            context,
                            if (result) "海报已保存到相册" else "保存失败，请检查存储权限",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                modifier = Modifier.align(Alignment.CenterEnd)
            ) { Icon(Icons.Filled.Share, "保存海报") }
        }

        Box(
            Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary,
                            MaterialTheme.colorScheme.background
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Cover(
                    song?.cover,
                    Modifier.size(180.dp).clip(RoundedCornerShape(16.dp)),
                    16.dp
                )
                Spacer(Modifier.height(32.dp))
                if (line != null) {
                    Text(
                        line.text,
                        color = androidx.compose.ui.graphics.Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    line.translation?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            it,
                            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Text("播放歌曲后生成歌词海报", color = androidx.compose.ui.graphics.Color.White)
                }
                Spacer(Modifier.height(40.dp))
                Text(
                    "—— ${song?.displayName.orEmpty()} · ${song?.artistText.orEmpty()}",
                    color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                if (song == null) return@Button
                scope.launch {
                    val result = savePoster(context, song, line, coverBitmap)
                    Toast.makeText(
                        context,
                        if (result) "海报已保存到相册" else "保存失败，请检查存储权限",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        ) { Text("保存歌词海报") }
    }
}

private suspend fun savePoster(
    context: android.content.Context,
    song: Song,
    line: LyricLine?,
    cover: Bitmap?
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, 0f, 1920f,
            intArrayOf(0xFF4527A0.toInt(), 0xFF7C4DFF.toInt(), 0xFF121212.toInt()),
            null, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, 1080f, 1920f, paint)
        paint.shader = null
        cover?.let {
            runCatching {
                val size = 460f
                val left = (1080f - size) / 2
                val safe = if (it.config == Bitmap.Config.HARDWARE || it.isRecycled) {
                    it.copy(Bitmap.Config.ARGB_8888, false)
                } else it
                canvas.drawBitmap(safe, null, android.graphics.RectF(left, 320f, left + size, 320f + size), paint)
            }
        }
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 78f
        canvas.drawText(line?.text?.take(22) ?: song.displayName, 540f, 1080f, paint)
        paint.textSize = 44f
        paint.color = 0xDDFFFFFF.toInt()
        line?.translation?.takeIf { it.isNotBlank() }?.let {
            canvas.drawText(it.take(26), 540f, 1180f, paint)
        }
        paint.textSize = 42f
        canvas.drawText("—— ${song.displayName.take(24)}", 540f, 1380f, paint)
        paint.textSize = 34f
        canvas.drawText(song.artistText.take(30), 540f, 1450f, paint)
        paint.textSize = 30f
        paint.color = 0x99FFFFFF.toInt()
        canvas.drawText("SPlayer for Android", 540f, 1820f, paint)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "SPlayer-Lyric-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SPlayer")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: run {
                Log.w("LyricPoster", "MediaStore 插入失败")
                return@withContext false
            }
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        } ?: run {
            Log.w("LyricPoster", "无法打开输出流: $uri")
            return@withContext false
        }
        Log.d("LyricPoster", "海报已保存: $uri")
        true
    }.onFailure { Log.w("LyricPoster", "海报保存失败", it) }.getOrDefault(false)
}
