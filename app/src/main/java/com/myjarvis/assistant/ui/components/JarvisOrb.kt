package com.myjarvis.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myjarvis.assistant.data.JarvisState
import com.myjarvis.assistant.ui.theme.JarvisColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

fun stateAccentColor(state: JarvisState): Color = when (state) {
    JarvisState.IDLE -> JarvisColors.Cyan
    JarvisState.LISTENING -> Color(0xFF18FFFF)
    JarvisState.THINKING -> JarvisColors.Violet
    JarvisState.SPEAKING -> JarvisColors.Emerald
    JarvisState.ACTION -> JarvisColors.Amber
    JarvisState.ERROR -> JarvisColors.Coral
}

@Composable
fun JarvisOrb(
    state: JarvisState,
    rmsLevel: Float,
    size: Dp = 230.dp,
    onClick: () -> Unit
) {
    val accent = stateAccentColor(state)
    val transition = rememberInfiniteTransition(label = "jarvis_orb")

    val speedFactor = when (state) {
        JarvisState.IDLE -> 1f
        JarvisState.LISTENING -> 2.1f
        JarvisState.THINKING -> 3.4f
        JarvisState.SPEAKING -> 1.9f
        JarvisState.ACTION -> 2.6f
        JarvisState.ERROR -> 0.8f
    }

    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween((12000 / speedFactor).toInt(), easing = LinearEasing)
        ),
        label = "outer_angle"
    )

    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween((8500 / speedFactor).toInt(), easing = LinearEasing)
        ),
        label = "inner_angle"
    )

    val pulse by transition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (state == JarvisState.IDLE) 1800 else 720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    val dynamicBoost = if (state == JarvisState.LISTENING) rmsLevel * 0.22f else 0f
    val effectivePulse = pulse + dynamicBoost

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(size)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val baseR = this.size.minDimension / 2f

                // Outer radial halo
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.34f * effectivePulse.coerceAtMost(1.2f)),
                            accent.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = baseR * 0.98f
                    ),
                    radius = baseR * 0.98f,
                    center = center
                )

                // Telemetry tick ring
                rotate(outerAngle * 0.35f, pivot = center) {
                    val tickOuter = baseR * 0.88f
                    val tickInner = baseR * 0.83f
                    for (i in 0 until 48) {
                        val deg = i * 7.5
                        val rad = deg * PI / 180.0
                        val isMajor = i % 6 == 0
                        val startR = if (isMajor) tickInner - 5f else tickInner
                        drawLine(
                            color = accent.copy(alpha = if (isMajor) 0.75f else 0.24f),
                            start = Offset(
                                center.x + (cos(rad) * startR).toFloat(),
                                center.y + (sin(rad) * startR).toFloat()
                            ),
                            end = Offset(
                                center.x + (cos(rad) * tickOuter).toFloat(),
                                center.y + (sin(rad) * tickOuter).toFloat()
                            ),
                            strokeWidth = if (isMajor) 3.2f else 1.6f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Rotating outer segmented arcs
                rotate(outerAngle, pivot = center) {
                    val arcR = baseR * 0.74f
                    val topLeft = Offset(center.x - arcR, center.y - arcR)
                    val arcSize = Size(arcR * 2, arcR * 2)
                    val starts = listOf(0f, 95f, 190f, 275f)
                    val sweeps = listOf(62f, 52f, 68f, 44f)
                    starts.zip(sweeps).forEach { (s, sw) ->
                        drawArc(
                            color = accent.copy(alpha = 0.90f),
                            startAngle = s,
                            sweepAngle = sw,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = 6.5f, cap = StrokeCap.Round)
                        )
                    }
                }

                // Counter-rotating inner thin arcs
                rotate(innerAngle, pivot = center) {
                    val innerR = baseR * 0.58f
                    val topLeft = Offset(center.x - innerR, center.y - innerR)
                    val arcSize = Size(innerR * 2, innerR * 2)
                    drawArc(
                        color = accent.copy(alpha = 0.55f),
                        startAngle = 20f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = accent.copy(alpha = 0.55f),
                        startAngle = 200f,
                        sweepAngle = 110f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )
                }

                // Core glowing sphere
                val coreR = baseR * 0.42f * effectivePulse.coerceIn(0.9f, 1.15f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.92f),
                            accent.copy(alpha = 0.65f),
                            accent.copy(alpha = 0.16f)
                        ),
                        center = center,
                        radius = coreR
                    ),
                    radius = coreR,
                    center = center
                )
                drawCircle(
                    color = accent.copy(alpha = 0.85f),
                    radius = coreR,
                    center = center,
                    style = Stroke(width = 2.6f)
                )

                // Classic Jarvis inner triangular prism
                val triR = coreR * 0.62f
                val triPath = Path().apply {
                    moveTo(center.x, center.y - triR * 0.92f)
                    lineTo(center.x + triR * 0.88f, center.y + triR * 0.64f)
                    lineTo(center.x - triR * 0.88f, center.y + triR * 0.64f)
                    close()
                }
                drawPath(triPath, color = accent.copy(alpha = 0.25f))
                drawPath(triPath, color = Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.2f))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Live waveform visualizer bars
        WaveformBars(
            state = state,
            accent = accent,
            rmsLevel = rmsLevel
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Status pill
        Surface(
            shape = RoundedCornerShape(50),
            color = accent.copy(alpha = 0.14f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Spacer(modifier = Modifier.width(6.dp))
                Canvas(modifier = Modifier.size(8.dp)) {
                    drawCircle(color = accent)
                }
                Text(
                    text = state.label,
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.2.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
        }
    }
}

@Composable
private fun WaveformBars(
    state: JarvisState,
    accent: Color,
    rmsLevel: Float
) {
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(animation = tween(1100, easing = LinearEasing)),
        label = "wave_phase"
    )
    val barCount = 19
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(26.dp)
    ) {
        for (i in 0 until barCount) {
            val centerFactor = 1f - kotlin.math.abs(i - (barCount - 1) / 2f) / ((barCount - 1) / 2f)
            val amp = when (state) {
                JarvisState.LISTENING -> (0.28f + rmsLevel * 0.85f) * (0.4f + 0.6f * kotlin.math.abs(sin(phase + i * 0.55f)))
                JarvisState.SPEAKING -> 0.35f + 0.65f * kotlin.math.abs(sin(phase * 1.4f + i * 0.6f))
                JarvisState.THINKING -> 0.25f + 0.45f * kotlin.math.abs(sin(phase + i * 0.35f))
                JarvisState.ACTION -> 0.42f + 0.35f * kotlin.math.abs(cos(phase * 1.2f + i * 0.45f))
                else -> 0.14f + 0.12f * kotlin.math.abs(sin(phase * 0.5f + i * 0.35f))
            }
            val barH = (4f + 20f * amp * (0.45f + 0.55f * centerFactor)).dp
            Canvas(
                modifier = Modifier
                    .width(3.dp)
                    .height(barH)
            ) {
                drawRoundRect(
                    color = accent.copy(alpha = 0.35f + 0.6f * centerFactor),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                )
            }
        }
    }
}
