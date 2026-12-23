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
import kotlin.math.sin
import kotlin.math.roundToInt

/** Compact animated typing bubble used by the existing chat indicator. */
class GideonTypingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val palette = GideonTheme.palette(ThemeManager(context).isDark())
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.bubbleGideonSurface
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.bubbleGideonBorder
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.accentMuted
        style = Paint.Style.FILL
    }
    private val bubbleRect = RectF()
    private var phase = 0f
    private var animator: ValueAnimator? = null

    init {
        contentDescription = "Gideon is typing"
        isFocusable = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (80f * density).roundToInt()
        val desiredHeight = (44f * density).roundToInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec)
        )
    }

    fun start() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, (2f * PI).toFloat()).apply {
            duration = 900L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun stop() {
        animator?.cancel()
        animator = null
        phase = 0f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        bubbleRect.set(0.5f * density, 0.5f * density, width - 0.5f * density, height - 0.5f * density)
        val radius = 14f * density
        canvas.drawRoundRect(bubbleRect, radius, radius, fillPaint)
        canvas.drawRoundRect(bubbleRect, radius, radius, borderPaint)

        val centerX = width / 2f
        val centerY = height / 2f
        val spacing = 13f * density
        val dotRadius = 3f * density
        for (index in 0..2) {
            val pulse = (0.5f + 0.5f * sin(phase + index * 0.9f)).toFloat()
            dotPaint.alpha = (100 + 155 * pulse).roundToInt().coerceIn(0, 255)
            canvas.drawCircle(centerX + (index - 1) * spacing, centerY, dotRadius, dotPaint)
        }
        dotPaint.alpha = 255
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }
}
