package com.example.ui.media

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.sin

/**
 * Real-time dynamic visualizer rendering dancing waveform spectrum bars
 * that pulse organically with music playback. Animations stop completely when paused.
 */
@Composable
fun DancingWaveformVisualizer(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 28
) {
    val phase = if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "waveform")
        val animatedPhase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        animatedPhase
    } else {
        0f
    }

    Canvas(modifier = modifier.fillMaxWidth().height(36.dp)) {
        val width = size.width
        val height = size.height
        val totalSpacing = (barCount - 1) * 3.dp.toPx()
        val barWidth = ((width - totalSpacing) / barCount).coerceAtLeast(2.dp.toPx())

        for (i in 0 until barCount) {
            val progress = i.toFloat() / barCount.toFloat()
            val wave = if (isPlaying) {
                val s1 = sin(phase + progress * 5.0).toFloat()
                val s2 = sin(phase * 1.8 + progress * 8.0).toFloat()
                val s3 = sin(phase * 0.7 + progress * 3.0).toFloat()
                ((s1 * 0.45f + s2 * 0.35f + s3 * 0.2f) + 1f) / 2f
            } else {
                0.12f
            }

            val barHeight = (height * wave.coerceIn(0.12f, 0.98f)).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + 3.dp.toPx())
            val y = (height - barHeight) / 2f

            val brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.95f),
                    accentColor.copy(alpha = 0.45f)
                ),
                startY = y,
                endY = y + barHeight
            )

            drawRoundRect(
                brush = brush,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Vinyl turntable album disc with realistic grooves, center label art,
 * continuous GPU-accelerated rotation on playback, and ambient aura glow.
 */
@Composable
fun VinylTurntableDisc(
    isPlaying: Boolean,
    artworkBitmap: ImageBitmap?,
    accentColor: Color,
    discSize: Dp = 220.dp,
    modifier: Modifier = Modifier
) {
    val rotation: Float
    val auraPulse: Float
    if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "vinyl_spin")
        val animatedRotation by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotation"
        )
        val animatedAura by infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aura"
        )
        rotation = animatedRotation
        auraPulse = animatedAura
    } else {
        rotation = 0f
        auraPulse = 0.22f
    }

    Box(
        modifier = modifier.size(discSize),
        contentAlignment = Alignment.Center
    ) {
        // Ambient background aura glow
        Box(
            modifier = Modifier
                .size(discSize + 28.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isPlaying) auraPulse * 0.45f else 0.10f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        // Vinyl Record Base
        Box(
            modifier = Modifier
                .size(discSize)
                .graphicsLayer { rotationZ = rotation }
                .shadow(16.dp, CircleShape)
                .background(Color(0xFF111111), CircleShape)
                .border(2.dp, Color(0xFF282828), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Vinyl grooves canvas
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2f
                val grooveColor = Color.White.copy(alpha = 0.04f)
                val stroke = Stroke(width = 1.2f)
                val center = Offset(size.width / 2f, size.height / 2f)

                // Concentric record grooves
                var r = radius * 0.45f
                while (r < radius * 0.94f) {
                    drawCircle(color = grooveColor, radius = r, center = center, style = stroke)
                    r += 7.dp.toPx()
                }

                // Vinyl shine highlight
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent,
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    radius = radius * 0.95f,
                    center = center
                )
            }

            // Center Album Art Badge
            Box(
                modifier = Modifier
                    .size(discSize * 0.42f)
                    .clip(CircleShape)
                    .border(2.dp, accentColor.copy(alpha = 0.6f), CircleShape)
            ) {
                if (artworkBitmap != null) {
                    Image(
                        bitmap = artworkBitmap,
                        contentDescription = "Album Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.audio_cover_default_1798106329335),
                        contentDescription = "Default Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Center spindle hole
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .align(Alignment.Center)
                        .background(Color(0xFF181818), CircleShape)
                        .border(1.5.dp, Color(0xFF666666), CircleShape)
                )
            }
        }
    }
}
