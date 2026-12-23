package com.gideon.bridge

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.roundToInt

/** Small animated waveform used by SplashActivity's existing reveal sequence. */
class GideonWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val palette = GideonTheme.palette(ThemeManager(context).isDark())
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.accentMuted
        style = Paint.Style.FILL
    }
    private val barRect = RectF()
    private var phase = 0f
    private var speaking = false
    private var animator: ValueAnimator? = null

    init {
        contentDescription = "Gideon voice waveform"
        isFocusable = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (84f * density).roundToInt()
        val desiredHeight = (32f * density).roundToInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    fun startSpeaking() {
        speaking = true
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 720L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        invalidate()
    }

    fun stopSpeaking() {
        speaking = false
        animator?.cancel()
        animator = null
        phase = 0f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = 9
        val barWidth = 3f * density
        val gap = 5f * density
        val totalWidth = count * barWidth + (count - 1) * gap
        val startX = (width - totalWidth) / 2f
        val midY = height / 2f
        val maxHalfHeight = height * 0.42f

        for (index in 0 until count) {
            val wave = abs(sin(phase + index * 0.62f)).toFloat()
            val amount = if (speaking) 0.18f + 0.82f * wave else 0.12f + 0.12f * wave
            val halfHeight = (maxHalfHeight * amount).coerceAtLeast(2f * density)
            val left = startX + index * (barWidth + gap)
            barRect.set(left, midY - halfHeight, left + barWidth, midY + halfHeight)
            val radius = barWidth / 2f
            canvas.drawRoundRect(barRect, radius, radius, paint)
        }
    }

    override fun onDetachedFromWindow() {
        stopSpeaking()
        super.onDetachedFromWindow()
    }
}
