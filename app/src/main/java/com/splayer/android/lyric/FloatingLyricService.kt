package com.splayer.android.lyric

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.View
import com.splayer.android.SPlayerApplication
import com.splayer.android.data.model.LyricLine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class FloatingLyricService : Service() {
    private var windowManager: WindowManager? = null
    private var view: FloatingLyricView? = null
    private var params: WindowManager.LayoutParams? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var currentLine: LyricLine? = null
    private var nextText: String = ""
    private var position: Long = 0
    private var offset: Long = 0
    private var fontScale: Float = 1f
    private var showTranslation: Boolean = true
    private var locked: Boolean = false
    private var hasSong: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val container = (application as SPlayerApplication).container
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val v = FloatingLyricView(this)
        val widthPx = (resources.displayMetrics.widthPixels - 32 * resources.displayMetrics.density).toInt()
        val prefs = getSharedPreferences("floating_lyric", Context.MODE_PRIVATE)
        val p = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("x", 16)
            y = prefs.getInt("y", 220)
        }
        v.onDrag = { dx, dy ->
            val lp = params
            if (lp != null) {
                lp.x = (lp.x + dx.toInt()).coerceIn(0, resources.displayMetrics.widthPixels - widthPx)
                lp.y = (lp.y + dy.toInt()).coerceIn(0, resources.displayMetrics.heightPixels - 200)
                windowManager?.updateViewLayout(v, lp)
                prefs.edit().putInt("x", lp.x).putInt("y", lp.y).apply()
            }
        }
        v.onClose = {
            container.settings.update { it.copy(floatingLyric = false) }
            stopSelf()
        }
        v.onToggle = { container.player.toggle() }
        v.onNext = { container.player.next() }
        v.onPrevious = { container.player.previous() }
        windowManager?.addView(v, p)
        view = v
        params = p

        scope.launch {
            container.settings.settings.collectLatest { s ->
                fontScale = s.floatingFontScale
                showTranslation = s.lyricTranslation
                locked = s.floatingLocked
                if (!s.floatingLyric) {
                    stopSelf()
                    return@collectLatest
                }
                render()
            }
        }
        scope.launch {
            container.player.snapshot.collectLatest { snap ->
                position = snap.position
                hasSong = snap.song != null
                render()
            }
        }
        scope.launch {
            container.lyrics.currentLine.collectLatest { line ->
                currentLine = line
                val doc = container.lyrics.doc.value
                val idx = container.lyrics.currentIndex.value
                nextText = doc.lines.getOrNull(idx + 1)?.text.orEmpty()
                render()
            }
        }
        scope.launch {
            container.lyrics.offsetMs.collectLatest {
                offset = it
                render()
            }
        }
    }

    private fun render() {
        val v = view ?: return
        v.visibility = if (hasSong && currentLine != null) View.VISIBLE else View.GONE
        v.update(currentLine, nextText, position, offset, fontScale, showTranslation, locked)
    }

    override fun onDestroy() {
        scope.cancel()
        view?.let { runCatching { windowManager?.removeView(it) } }
        view = null
        super.onDestroy()
    }

    companion object {
        fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun start(context: Context) {
            if (canDraw(context)) {
                context.startService(Intent(context, FloatingLyricService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingLyricService::class.java))
        }
    }
}