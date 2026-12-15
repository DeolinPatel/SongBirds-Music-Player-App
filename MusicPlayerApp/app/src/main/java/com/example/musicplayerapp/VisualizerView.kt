package com.example.musicplayerapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

class VisualizerView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var bytes: ByteArray? = null
    private val paint = Paint().apply {
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
    }
    
    private var colorStart = Color.WHITE
    private var colorEnd = Color.LTGRAY

    fun updateVisualizer(newBytes: ByteArray) {
        bytes = newBytes
        invalidate()
    }
    
    fun setVisualizerColors(start: Int, end: Int) {
        colorStart = start
        colorEnd = end
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = bytes ?: return
        
        val width = width.toFloat()
        val height = height.toFloat()
        val centerY = height / 2
        
        // We only use half the data for a cleaner look
        val barCount = 40 
        val barWidth = width / barCount
        val gap = 4f
        
        paint.strokeWidth = barWidth - gap
        
        // Update gradient based on current colors
        paint.shader = LinearGradient(0f, 0f, 0f, height, colorStart, colorEnd, Shader.TileMode.CLAMP)

        for (i in 0 until barCount) {
            val index = (i * (data.size / barCount)).coerceIn(0, data.size - 1)
            
            // Normalize byte value (-128 to 127) to a positive scale
            val rawValue = (data[index].toInt() + 128).toFloat()
            
            // Calculate height (max 80% of view height)
            var barHeight = (rawValue / 256f) * height * 0.8f
            
            // Ensure minimum visibility
            if (barHeight < 10f) barHeight = 10f

            val startX = i * barWidth + (barWidth / 2)
            
            // Draw mirrored bars from center
            canvas.drawLine(startX, centerY - (barHeight / 2), startX, centerY + (barHeight / 2), paint)
        }
    }
}
