package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OrbState
import com.example.ui.theme.AmberAct
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldTeach
import com.example.ui.theme.IndigoPulse

@Composable
fun VoiceOrb(
    orbState: OrbState,
    rmsLevel: Float,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
) {
    val desc = stringResource(R.string.cd_voice_orb)
    val transition = rememberInfiniteTransition(label = "orb_transition")

    val breath by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orb_breath",
    )

    val ringSpin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orb_spin",
    )

    val primaryTarget = when (orbState) {
        OrbState.IDLE, OrbState.LISTENING -> CyanPulse
        OrbState.THINKING -> IndigoPulse
        OrbState.ACTING -> AmberAct
        OrbState.TEACHING -> EmeraldTeach
        OrbState.SAFETY_PAUSE, OrbState.ERROR -> CrimsonAlert
    }

    val secondaryTarget = when (orbState) {
        OrbState.IDLE, OrbState.LISTENING -> IndigoPulse
        OrbState.THINKING -> CyanPulse
        OrbState.ACTING -> Color(0xFFF97316)
        OrbState.TEACHING -> CyanPulse
        OrbState.SAFETY_PAUSE, OrbState.ERROR -> Color(0xFFF43F5E)
    }

    val primary by animateColorAsState(primaryTarget, tween(320), label = "orb_primary")
    val secondary by animateColorAsState(secondaryTarget, tween(320), label = "orb_secondary")

    val rmsBoost = (rmsLevel.coerceIn(0f, 1f) * 0.22f)
    val activeScale = if (orbState == OrbState.IDLE) breath * 0.96f else (breath + rmsBoost).coerceAtMost(1.22f)

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "$desc: ${orbState.label}" }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val baseRadius = this.size.minDimension / 2f

        // Outer ambient halo glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primary.copy(alpha = 0.42f), Color.Transparent),
                center = center,
                radius = baseRadius * 1.1f * activeScale,
            ),
            radius = baseRadius * 1.05f,
            center = center,
        )

        // Core orb gradient sphere
        val coreRadius = (baseRadius * 0.68f * activeScale).coerceAtMost(baseRadius * 0.88f)
        drawCircle(
            brush = Brush.linearGradient(
                colors = listOf(primary, secondary),
                start = Offset(center.x - coreRadius, center.y - coreRadius),
                end = Offset(center.x + coreRadius, center.y + coreRadius),
            ),
            radius = coreRadius,
            center = center,
        )

        // Specular glass highlight
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.62f), Color.Transparent),
                center = Offset(center.x - coreRadius * 0.30f, center.y - coreRadius * 0.32f),
                radius = coreRadius * 0.58f,
            ),
            radius = coreRadius * 0.52f,
            center = Offset(center.x - coreRadius * 0.25f, center.y - coreRadius * 0.28f),
        )

        // Dynamic orbital ring for active states
        val strokeW = (baseRadius * 0.08f).coerceAtLeast(1.5f)
        rotate(degrees = ringSpin, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.72f),
                        primary.copy(alpha = 0.85f),
                        Color.Transparent,
                    ),
                    center = center,
                ),
                startAngle = 0f,
                sweepAngle = if (orbState == OrbState.THINKING) 260f else 190f,
                useCenter = false,
                topLeft = Offset(center.x - baseRadius * 0.88f, center.y - baseRadius * 0.88f),
                size = androidx.compose.ui.geometry.Size(baseRadius * 1.76f, baseRadius * 1.76f),
                style = Stroke(width = strokeW, cap = StrokeCap.Round),
            )
        }
    }
}
