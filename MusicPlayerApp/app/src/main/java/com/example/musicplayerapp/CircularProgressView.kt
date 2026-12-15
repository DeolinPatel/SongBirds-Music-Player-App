package com.example.musicplayerapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class CircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var progress: Float = 0f // 0.0 to 1.0
    private var currentTimeText: String = "0:00"
    private var totalTimeText: String = "0:00"

    private var onSeekListener: ((Float) -> Unit)? = null

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#4DFFFFFF")
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
        strokeCap = Paint.Cap.ROUND
    }

    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.DEFAULT_BOLD
    }

    private val arcBounds = RectF()
    private val startAngle = 135f
    private val sweepAngle = 270f

    fun setProgress(currentMs: Int, totalMs: Int) {
        val safeTotal = if (totalMs > 0) totalMs else 1
        progress = (currentMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
        currentTimeText = formatTime(currentMs)
        totalTimeText = formatTime(totalMs)
        invalidate()
    }

    fun setOnSeekListener(listener: (Float) -> Unit) {
        onSeekListener = listener
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val density = resources.displayMetrics.density
        val stroke = 3.5f * density
        trackPaint.strokeWidth = stroke
        progressPaint.strokeWidth = stroke
        textPaint.textSize = 13f * density

        val padding = 28f * density
        val width = width.toFloat()
        val height = height.toFloat()

        val size = Math.min(width, height) - (padding * 2)
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        arcBounds.set(left, top, left + size, top + size)

        val centerX = width / 2f
        val centerY = height / 2f
        val radius = size / 2f

        // Draw track arc
        canvas.drawArc(arcBounds, startAngle, sweepAngle, false, trackPaint)

        // Draw progress arc
        val activeSweep = progress * sweepAngle
        canvas.drawArc(arcBounds, startAngle, activeSweep, false, progressPaint)

        // Draw thumb pill / circle
        val thumbAngleRad = Math.toRadians((startAngle + activeSweep).toDouble())
        val thumbX = (centerX + radius * cos(thumbAngleRad)).toFloat()
        val thumbY = (centerY + radius * sin(thumbAngleRad)).toFloat()
        canvas.drawCircle(thumbX, thumbY, 8f * density, thumbPaint)

        // Draw time labels at start (bottom left) and end (bottom right)
        val startAngleRad = Math.toRadians(startAngle.toDouble())
        val startX = (centerX + (radius + 22f * density) * cos(startAngleRad)).toFloat()
        val startY = (centerY + (radius + 22f * density) * sin(startAngleRad)).toFloat()

        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(currentTimeText, startX - (6f * density), startY + (12f * density), textPaint)

        val endAngleRad = Math.toRadians((startAngle + sweepAngle).toDouble())
        val endX = (centerX + (radius + 22f * density) * cos(endAngleRad)).toFloat()
        val endY = (centerY + (radius + 22f * density) * sin(endAngleRad)).toFloat()

        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(totalTimeText, endX + (6f * density), endY + (12f * density), textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val centerX = width / 2f
                val centerY = height / 2f
                var angle = Math.toDegrees(atan2((event.y - centerY).toDouble(), (event.x - centerX).toDouble())).toFloat()
                if (angle < 0) angle += 360f

                if (angle < 45f) angle += 360f

                if (angle in 120f..420f) {
                    val clampedAngle = angle.coerceIn(135f, 405f)
                    val newProgress = (clampedAngle - 135f) / sweepAngle
                    progress = newProgress.coerceIn(0f, 1f)
                    onSeekListener?.invoke(progress)
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    private fun formatTime(millis: Int): String {
        val secondsTotal = millis / 1000
        val minutes = secondsTotal / 60
        val seconds = secondsTotal % 60
        return String.format("%d:%02d", minutes, seconds)
    }
}
