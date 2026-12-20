package com.example.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ArcCyan
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OfflineEmerald
import com.example.ui.theme.TungstenAmber
import com.example.viewmodel.ReactorMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ArcReactorCore(
    mode: ReactorMode,
    rmsLevel: Float,
    isOfflineOnly: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetColor = when (mode) {
        ReactorMode.IDLE -> if (isOfflineOnly) OfflineEmerald else ArcCyan
        ReactorMode.LISTENING -> ArcCyan
        ReactorMode.THINKING, ReactorMode.EXECUTING -> TungstenAmber
        ReactorMode.SPEAKING -> OfflineEmerald
        ReactorMode.CONFIRMING -> TungstenAmber
        ReactorMode.ERROR -> AlertCoral
    }
    val accentColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(320),
        label = "coreColor"
    )

    val transition = rememberInfiniteTransition(label = "arcTransition")
    val outerAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mode == ReactorMode.THINKING || mode == ReactorMode.EXECUTING) 3600 else 16000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "outerAngle"
    )
    val innerAngle by transition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mode == ReactorMode.LISTENING) 2800 else 11000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "innerAngle"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )

    val smoothedRms by animateFloatAsState(
        targetValue = if (mode == ReactorMode.LISTENING) rmsLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "rms"
    )

    val cdLabel = when (mode) {
        ReactorMode.LISTENING -> "Stop Jarvis listening"
        else -> "Activate Jarvis voice command"
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(216.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .semantics { contentDescription = cdLabel }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = accentColor),
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(216.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f
            val pulseBoost = if (mode == ReactorMode.LISTENING) smoothedRms * 14f else 0f

            // Ambient radial glow backdrop
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.28f + smoothedRms * 0.16f),
                        accentColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxRadius
                ),
                radius = maxRadius,
                center = center
            )

            // Outer tick ring (24 precision ticks)
            val tickOuter = maxRadius * 0.90f
            val tickInnerBase = maxRadius * 0.83f
            rotate(degrees = outerAngle * 0.35f, pivot = center) {
                for (i in 0 until 24) {
                    val angleRad = (i * 15.0) * PI / 180.0
                    val isMajor = i % 3 == 0
                    val inner = if (isMajor) tickInnerBase - 4f else tickInnerBase
                    val dynamicOuter = tickOuter + if (mode == ReactorMode.LISTENING) {
                        ((i % 2) * 0.5f + 0.5f) * pulseBoost
                    } else 0f
                    drawLine(
                        color = accentColor.copy(alpha = if (isMajor) 0.72f else 0.28f),
                        start = Offset(
                            center.x + (inner * cos(angleRad)).toFloat(),
                            center.y + (inner * sin(angleRad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (dynamicOuter * cos(angleRad)).toFloat(),
                            center.y + (dynamicOuter * sin(angleRad)).toFloat()
                        ),
                        strokeWidth = if (isMajor) 2.5.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Outer segmented energy arc
            val arcRadius = maxRadius * 0.74f
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2f, arcRadius * 2f)
            rotate(degrees = outerAngle, pivot = center) {
                val sweeps = listOf(0f to 62f, 92f to 42f, 178f to 74f, 286f to 46f)
                sweeps.forEach { (start, sweep) ->
                    drawArc(
                        color = accentColor.copy(alpha = 0.88f),
                        startAngle = start,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Inner counter-rotating gold/accent filament
            val innerArcRadius = maxRadius * 0.58f
            val innerTopLeft = Offset(center.x - innerArcRadius, center.y - innerArcRadius)
            val innerArcSize = Size(innerArcRadius * 2f, innerArcRadius * 2f)
            val secondaryArcColor = if (mode == ReactorMode.IDLE) TungstenAmber else accentColor
            rotate(degrees = innerAngle, pivot = center) {
                for (seg in 0 until 3) {
                    drawArc(
                        color = secondaryArcColor.copy(alpha = 0.65f),
                        startAngle = seg * 120f + 12f,
                        sweepAngle = 76f,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerArcSize,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Solid core glass disc
            val coreRadius = maxRadius * 0.42f * breathe + pulseBoost * 0.4f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.38f),
                        Color(0xFF0A192A)
                    ),
                    center = center,
                    radius = coreRadius
                ),
                radius = coreRadius,
                center = center
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.9f),
                radius = coreRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // Center Icon
        val icon = when (mode) {
            ReactorMode.LISTENING -> Icons.Rounded.Stop
            ReactorMode.THINKING -> Icons.Rounded.Psychology
            ReactorMode.EXECUTING, ReactorMode.SPEAKING -> Icons.Rounded.GraphicEq
            ReactorMode.CONFIRMING -> Icons.Rounded.Shield
            ReactorMode.IDLE, ReactorMode.ERROR -> Icons.Rounded.Mic
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = IceWhite,
            modifier = Modifier.size(34.dp)
        )
    }
}
