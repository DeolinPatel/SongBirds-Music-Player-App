package com.example.musicplayerapp

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs

class GlassCoverFlowTransformer : ViewPager2.PageTransformer {

    override fun transformPage(page: View, position: Float) {
        val absPos = abs(position)

        // Set high camera distance to avoid 3D distortion
        val density = page.context.resources.displayMetrics.density
        page.cameraDistance = density * 12000f

        when {
            position < -2f -> {
                page.alpha = 0f
                page.translationZ = -100f
            }
            position > 2f -> {
                page.alpha = 0f
                page.translationZ = -100f
            }
            else -> {
                // 3D rotation around Y axis
                // Left cards (position < 0) rotate positive Y
                // Right cards (position > 0) rotate negative Y
                val rotationY = -position * 32f
                page.rotationY = rotationY.coerceIn(-45f, 45f)

                // Scale down adjacent cards
                val scale = 1f - (absPos * 0.15f)
                val clampedScale = scale.coerceIn(0.7f, 1f)
                page.scaleX = clampedScale
                page.scaleY = clampedScale

                // Translation X to create overlapping / stack effect
                val translationX = -position * page.width * 0.28f
                page.translationX = translationX

                // Alpha gradient for depth
                page.alpha = (1f - (absPos * 0.25f)).coerceIn(0.5f, 1f)

                // Elevation / Z-index so center card is always on top
                page.translationZ = (1f - absPos) * 20f
            }
        }
    }
}
