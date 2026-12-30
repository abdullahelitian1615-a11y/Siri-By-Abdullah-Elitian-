package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.OrbState
import com.example.ui.theme.LiquidAzure
import com.example.ui.theme.LiquidCoral
import com.example.ui.theme.LiquidCyan
import com.example.ui.theme.LiquidIris
import com.example.ui.theme.LiquidMint
import com.example.ui.theme.LiquidViolet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Siri-inspired Liquid Glass Orb with fluid multi-ribbon waveforms driven by live
 * microphone RMS level and assistant state (Idle, Listening, Thinking, Executing, Error).
 */
@Composable
fun SiriLiquidOrb(
    orbState: OrbState,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp
) {
    val transition = rememberInfiniteTransition(label = "emini_orb")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (orbState) {
                    OrbState.THINKING -> 2100
                    OrbState.LISTENING -> 2600
                    OrbState.EXECUTING -> 2400
                    else -> 5800
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val breath by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )
    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 300f),
        label = "audio_level"
    )

    val cd = stringResource(R.string.cd_emini_orb)
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(size)
            .testTag("emini_voice_orb")
            .semantics { contentDescription = cd }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = size / 2f, color = LiquidCyan),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.minDimension * 0.34f
            val voiceBoost = if (orbState == OrbState.LISTENING) smoothAudio * 0.24f else 0f
            val r = baseRadius * (breath + voiceBoost)

            val (c1, c2, c3) = when (orbState) {
                OrbState.IDLE -> Triple(LiquidCyan, LiquidAzure, LiquidViolet)
                OrbState.LISTENING -> Triple(LiquidCyan, LiquidIris, LiquidAzure)
                OrbState.THINKING -> Triple(LiquidViolet, LiquidIris, LiquidCyan)
                OrbState.EXECUTING -> Triple(LiquidMint, LiquidCyan, LiquidAzure)
                OrbState.ERROR -> Triple(LiquidCoral, LiquidIris, LiquidViolet)
            }

            // Outer ambient caustic bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(c1.copy(alpha = 0.36f + voiceBoost), c2.copy(alpha = 0.14f), Color.Transparent),
                    center = center,
                    radius = r * 1.9f
                ),
                radius = r * 1.9f,
                center = center
            )

            // Translucent outer glass sphere shell
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0A142C).copy(alpha = 0.85f), Color(0xFF040914).copy(alpha = 0.96f)),
                    center = center,
                    radius = r
                ),
                radius = r,
                center = center
            )

            // Swirl liquid aura petals (additive blending like Siri orb)
            for (i in 0 until 3) {
                val angle = phase * (if (i % 2 == 0) 1f else -1f) + (i * 2.094f)
                val offsetMag = r * (0.18f + voiceBoost * 0.55f)
                val blobCenter = Offset(
                    center.x + cos(angle) * offsetMag,
                    center.y + sin(angle) * offsetMag
                )
                val blobColor = when (i) {
                    0 -> c1
                    1 -> c2
                    else -> c3
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(blobColor.copy(alpha = 0.72f), Color.Transparent),
                        center = blobCenter,
                        radius = r * 0.88f
                    ),
                    radius = r * 0.88f,
                    center = blobCenter,
                    blendMode = BlendMode.Screen
                )
            }

            // Reactive Siri wave ribbon inside the orb
            val wavePath = Path()
            val waveWidth = r * 1.65f
            val startX = center.x - waveWidth / 2f
            val amp = r * (0.09f + when (orbState) {
                OrbState.LISTENING -> 0.24f + smoothAudio * 0.35f
                OrbState.THINKING -> 0.18f
                OrbState.EXECUTING -> 0.16f
                else -> 0.08f
            })
            val steps = 40
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val envelope = sin(t * PI).toFloat()
                val x = startX + t * waveWidth
                val y = center.y + sin(t * 9.5f + phase * 2f) * amp * envelope
                if (s == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(
                path = wavePath,
                brush = Brush.horizontalGradient(listOf(c3.copy(alpha = 0.1f), Color.White.copy(alpha = 0.92f), c1.copy(alpha = 0.1f))),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round),
                blendMode = BlendMode.Screen
            )

            // Specular glass rim + top-left crescent reflection
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.78f), c1.copy(alpha = 0.35f), c3.copy(alpha = 0.45f)),
                    start = Offset(center.x - r, center.y - r),
                    end = Offset(center.x + r, center.y + r)
                ),
                radius = r,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )

            // Crisp floating outer halo ring during active states
            if (orbState != OrbState.IDLE) {
                drawCircle(
                    brush = Brush.sweepGradient(listOf(c1, c2, c3, c1)),
                    radius = r * 1.18f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Glass highlight sheen
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(center.x - r * 0.32f, center.y - r * 0.35f),
                    radius = r * 0.45f
                ),
                radius = r * 0.45f,
                center = Offset(center.x - r * 0.32f, center.y - r * 0.35f)
            )
        }
    }
}
