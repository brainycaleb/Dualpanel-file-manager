package com.example.ui.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset

/**
 * Centralized serene motion language for PaneVault.
 * Uses critically-damped springs and GPU-only [graphicsLayer] transforms so
 * interactions feel sublime, tactile, and calm while staying locked at high FPS.
 */
object PaneVaultMotion {

    val SublimeSpring = spring<Float>(
        dampingRatio = 0.82f,
        stiffness = 380f
    )

    val SnappySpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 520f
    )

    val IntOffsetSpring = spring<IntOffset>(
        dampingRatio = 0.86f,
        stiffness = 360f
    )

    fun softFadeTween(durationMs: Int = 210) = tween<Float>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )

    fun colorTween(durationMs: Int = 180) = tween<Color>(
        durationMillis = durationMs,
        easing = FastOutSlowInEasing
    )

    fun viewModeTransform(): ContentTransform {
        return (fadeIn(softFadeTween(180)) + scaleIn(initialScale = 0.985f, animationSpec = SublimeSpring))
            .togetherWith(fadeOut(softFadeTween(120)) + scaleOut(targetScale = 0.985f, animationSpec = softFadeTween(120)))
    }

    fun horizontalStepTransform(forward: Boolean): ContentTransform {
        val dir = if (forward) 1 else -1
        return (fadeIn(softFadeTween(220)) + slideInHorizontally(IntOffsetSpring) { it / 8 * dir })
            .togetherWith(fadeOut(softFadeTween(150)) + slideOutHorizontally(IntOffsetSpring) { -it / 10 * dir })
    }

    fun gentleVerticalEnter() = fadeIn(softFadeTween(200)) + slideInVertically(IntOffsetSpring) { it / 14 }
    fun gentleVerticalExit() = fadeOut(softFadeTween(140)) + slideOutVertically(IntOffsetSpring) { it / 18 }
}

/**
 * Subtle GPU-only tactile press scale that provides crisp physical feedback
 * without triggering layout passes or recomposition of sibling items.
 */
@Composable
fun Modifier.sublimePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.982f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = if (pressed) PaneVaultMotion.SnappySpring else PaneVaultMotion.SublimeSpring,
        label = "sublime_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
