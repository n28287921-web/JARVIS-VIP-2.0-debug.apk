package com.example.ui.components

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun JarvisOrb(
    isListening: Boolean,
    isSpeaking: Boolean,
    isThinking: Boolean,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    val transition = rememberInfiniteTransition(label = "jarvis_orb_transition")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isThinking || isListening) 2600 else 9000,
                easing = LinearEasing
            )
        ),
        label = "orb_rotation"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_pulse"
    )

    val cdText = stringResource(R.string.cd_jarvis_orb)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .testTag("jarvis_voice_orb")
            .semantics { contentDescription = cdText }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h / 2f)
            val baseRadius = (minOf(w, h) / 2f) * 0.84f
            val dynamicBoost = if (isListening) audioLevel * 0.14f else 0f
            val activeColor = when {
                isListening -> tertiaryColor
                isSpeaking -> secondaryColor
                else -> primaryColor
            }

            // Outer ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activeColor.copy(alpha = 0.30f),
                        activeColor.copy(alpha = 0.06f),
                        activeColor.copy(alpha = 0f)
                    ),
                    center = center,
                    radius = baseRadius * (1.18f * pulse + dynamicBoost)
                ),
                radius = baseRadius * (1.18f * pulse + dynamicBoost),
                center = center
            )

            // Outer rotating segmented arc
            val arcInset = w * 0.08f
            val arcSize = Size(w - arcInset * 2f, h - arcInset * 2f)
            drawArc(
                color = activeColor.copy(alpha = 0.85f),
                startAngle = rotation,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(arcInset, arcInset),
                size = arcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = secondaryColor.copy(alpha = 0.65f),
                startAngle = rotation + 180f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(arcInset, arcInset),
                size = arcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Inner counter-rotating ring
            val innerInset = w * 0.18f
            val innerSize = Size(w - innerInset * 2f, h - innerInset * 2f)
            drawArc(
                color = activeColor.copy(alpha = 0.55f),
                startAngle = -rotation * 1.4f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerSize,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Core glass sphere
            drawCircle(
                color = activeColor.copy(alpha = if (isListening || isSpeaking) 0.25f else 0.14f),
                radius = baseRadius * 0.56f * (1f + dynamicBoost * 0.5f),
                center = center
            )
        }

        Icon(
            imageVector = when {
                isListening -> Icons.Default.GraphicEq
                isSpeaking -> Icons.Default.VolumeUp
                else -> Icons.Default.Mic
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(28.dp)
        )
    }
}
