package com.splayer.android.lyric

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.splayer.android.data.model.LyricLine
import com.splayer.android.data.model.LyricWord

class FloatingLyricView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(190, 20, 20, 24) }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f * density
        typeface = Typeface.DEFAULT_BOLD
    }
    private val highlightPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFD166")
        textSize = 18f * density
        typeface = Typeface.DEFAULT_BOLD
    }
    private val translationPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 255, 255, 255)
        textSize = 12f * density
    }
    private val nextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(120, 255, 255, 255)
        textSize = 12f * density
    }

    private var line: LyricLine? = null
    private var nextText: String = ""
    private var position: Long = 0
    private var offset: Long = 0
    private var fontScale: Float = 1f
    private var showTranslation = true
    private var locked = false
    var onClose: (() -> Unit)? = null
    var onDrag: ((Float, Float) -> Unit)? = null
    var onToggle: (() -> Unit)? = null
    var onNext: (() -> Unit)? = null
    var onPrevious: (() -> Unit)? = null

    private var touchStartX = 0f
    private var touchStartY = 0f
    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var pulseAlpha = 1f
    private val pulseAnimator = ValueAnimator.ofFloat(0.65f, 1f).apply {
        duration = 900
        repeatCount = ValueAnimator.INFINITE
        repeatMode = ValueAnimator.REVERSE
        interpolator = DecelerateInterpolator()
        addUpdateListener { pulseAlpha = it.animatedValue as Float; invalidate() }
    }

    fun update(
        line: LyricLine?,
        next: String,
        position: Long,
        offset: Long,
        fontScale: Float,
        showTranslation: Boolean,
        locked: Boolean
    ) {
        this.line = line
        this.nextText = next
        this.position = position
        this.offset = offset
        this.fontScale = fontScale.coerceIn(0.6f, 2f)
        this.showTranslation = showTranslation
        this.locked = locked
        textPaint.textSize = 18f * density * this.fontScale
        highlightPaint.textSize = textPaint.textSize
        translationPaint.textSize = 12f * density * this.fontScale
        nextPaint.textSize = 12f * density * this.fontScale
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        pulseAnimator.start()
    }

    override fun onDetachedFromWindow() {
        pulseAnimator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val base = 64f * density * fontScale
        val withTranslation = if (showTranslation && !line?.translation.isNullOrBlank()) 18f * density * fontScale else 0f
        setMeasuredDimension(width, (base + withTranslation).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val radius = 16f * density
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, bgPaint)
        val current = line
        if (current == null) {
            textPaint.alpha = (200 * pulseAlpha).toInt()
            canvas.drawText("SPlayer · 桌面歌词", 20f * density, height / 2f + textPaint.textSize / 3f, textPaint)
            textPaint.alpha = 255
            return
        }
        val padding = 20f * density
        val textY = height / 2f - if (showTranslation && !current.translation.isNullOrBlank()) 4f * density else 0f
        val progress = lineProgress(current, position + offset)
        val textWidth = textPaint.measureText(current.text)
        canvas.drawText(current.text, padding, textY, textPaint)
        val clipWidth = padding + textWidth * progress
        canvas.save()
        canvas.clipRect(0f, 0f, clipWidth, height.toFloat())
        canvas.drawText(current.text, padding, textY, highlightPaint)
        canvas.restore()

        if (showTranslation && !current.translation.isNullOrBlank()) {
            canvas.drawText(current.translation.orEmpty(), padding, textY + 18f * density * fontScale, translationPaint)
        } else if (nextText.isNotBlank()) {
            canvas.drawText(nextText, padding, textY + 18f * density * fontScale, nextPaint)
        }

        if (!locked) {
            val closePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 255, 255, 255)
                textSize = 16f * density
            }
            canvas.drawText("×", width - 26f * density, 24f * density, closePaint)
        }
    }

    private fun lineProgress(line: LyricLine, pos: Long): Float {
        if (line.words.isNotEmpty()) {
            var elapsed = 0f
            for (word: LyricWord in line.words) {
                if (pos >= line.time + word.start + word.duration) {
                    elapsed += 1f
                    continue
                }
                if (pos >= line.time + word.start) {
                    elapsed += (pos - line.time - word.start).toFloat() / word.duration.coerceAtLeast(1)
                }
                break
            }
            return (elapsed / line.words.size).coerceIn(0f, 1f)
        }
        val duration = line.endTime - line.time
        if (duration <= 0) return 1f
        return ((pos - line.time).toFloat() / duration).coerceIn(0f, 1f)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (locked) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                touchStartX = event.rawX
                touchStartY = event.rawY
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && (kotlin.math.abs(dx) > 8f * density || kotlin.math.abs(dy) > 8f * density)) {
                    dragging = true
                }
                if (dragging) {
                    onDrag?.invoke(dx, dy)
                    downX = event.rawX
                    downY = event.rawY
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    if (event.x > width - 44f * density && event.y < 44f * density) {
                        onClose?.invoke()
                    } else {
                        // 悬浮球手势：左右滑动切歌，轻点播放/暂停
                        val dx = event.rawX - touchStartX
                        when {
                            dx > 60f * density -> onNext?.invoke()
                            dx < -60f * density -> onPrevious?.invoke()
                            else -> onToggle?.invoke()
                        }
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}