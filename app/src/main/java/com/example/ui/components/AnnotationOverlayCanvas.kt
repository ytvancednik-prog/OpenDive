package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.CursorState
import com.example.model.MarkKind
import com.example.model.OverlayMark
import com.example.model.OverlayPalette
import com.example.ui.theme.AmberAct
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianSolid
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AnnotationOverlayCanvas(
    marks: List<OverlayMark>,
    palette: OverlayPalette,
    cursor: CursorState = CursorState(),
    modifier: Modifier = Modifier,
) {
    if (marks.isEmpty() && !cursor.visible) return

    val defaultAccent = Color(palette.accentHex)
    val noteBg = Color(palette.backgroundHex)
    val noteText = Color(palette.textHex)

    val transition = rememberInfiniteTransition(label = "marks_anim")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse_ring",
    )

    // Smooth gliding AI mouse cursor position (normalized 0..1000)
    val animatedCursorX by animateFloatAsState(
        targetValue = cursor.x.toFloat().coerceIn(0f, 1000f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "cursor_x",
    )
    val animatedCursorY by animateFloatAsState(
        targetValue = cursor.y.toFloat().coerceIn(0f, 1000f),
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "cursor_y",
    )
    val cursorClickScale by animateFloatAsState(
        targetValue = if (cursor.isClicking) 0.80f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "cursor_scale",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            val now = System.currentTimeMillis()
            marks.forEach { mark ->
                val remainingMs = (mark.expiresAtMs - now).coerceAtLeast(0L)
                val fadeAlpha = (remainingMs / 1200f).coerceIn(0f, 1f)
                val accent = (mark.colorHex?.let { Color(it) } ?: defaultAccent).copy(alpha = fadeAlpha)
                val cx = (mark.x / 1000f) * size.width
                val cy = (mark.y / 1000f) * size.height

                when (mark.kind) {
                    MarkKind.PULSE_RING -> {
                        val baseR = 26f
                        val ringR = baseR + pulse * 38f
                        drawCircle(
                            color = accent.copy(alpha = (1f - pulse) * 0.72f * fadeAlpha),
                            radius = ringR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 4f),
                        )
                        drawCircle(
                            color = accent,
                            radius = baseR * 0.75f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 5f),
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.25f * fadeAlpha),
                            radius = baseR * 0.75f,
                            center = Offset(cx, cy),
                        )
                    }

                    MarkKind.ACTION_RIPPLE -> {
                        val rippleColor = AmberAct.copy(alpha = fadeAlpha)
                        val age = ((now - mark.createdAtMs).coerceAtLeast(0L) / 1400f).coerceIn(0f, 1f)
                        drawCircle(
                            color = rippleColor.copy(alpha = (1f - age) * 0.85f),
                            radius = 18f + age * 78f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 5f),
                        )
                        drawCircle(
                            color = rippleColor.copy(alpha = (1f - age) * 0.35f),
                            radius = 10f + age * 36f,
                            center = Offset(cx, cy),
                        )
                    }

                    MarkKind.HIGHLIGHT_BOX -> {
                        val bw = (mark.width / 1000f) * size.width
                        val bh = (mark.height / 1000f) * size.height
                        val tl = Offset(cx - bw / 2f, cy - bh / 2f)
                        drawRoundRect(
                            color = accent.copy(alpha = 0.14f * fadeAlpha),
                            topLeft = tl,
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(24f, 24f),
                        )
                        drawRoundRect(
                            color = accent,
                            topLeft = tl,
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(24f, 24f),
                            style = Stroke(
                                width = 4.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 10f), phase = pulse * 28f),
                            ),
                        )
                    }

                    MarkKind.DIRECTIONAL_ARROW -> {
                        val ex = (mark.x2 / 1000f) * size.width
                        val ey = (mark.y2 / 1000f) * size.height
                        drawLine(
                            color = accent,
                            start = Offset(cx, cy),
                            end = Offset(ex, ey),
                            strokeWidth = 6f,
                            cap = StrokeCap.Round,
                        )
                        val angle = atan2((ey - cy).toDouble(), (ex - cx).toDouble())
                        val headLen = 28f
                        val arrowPath = Path().apply {
                            moveTo(ex, ey)
                            lineTo(
                                (ex - headLen * cos(angle - 0.5)).toFloat(),
                                (ey - headLen * sin(angle - 0.5)).toFloat(),
                            )
                            moveTo(ex, ey)
                            lineTo(
                                (ex - headLen * cos(angle + 0.5)).toFloat(),
                                (ey - headLen * sin(angle + 0.5)).toFloat(),
                            )
                        }
                        drawPath(arrowPath, color = accent, style = Stroke(width = 6f, cap = StrokeCap.Round))
                    }

                    MarkKind.POINTER_BEACON -> {
                        drawCircle(
                            color = accent.copy(alpha = (1f - pulse) * 0.6f * fadeAlpha),
                            radius = 18f + pulse * 44f,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = fadeAlpha),
                            radius = 10f,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = accent,
                            radius = 10f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 4f),
                        )
                    }

                    MarkKind.NOTE_CARD -> Unit
                }
            }
        }

        // Render floating glass note cards & labeled callouts cleanly inside screen bounds
        marks.filter { it.label.isNotBlank() && it.kind != MarkKind.ACTION_RIPPLE }.forEach { mark ->
            val targetX = ((mark.x / 1000f) * wPx).roundToInt()
            val targetY = ((mark.y / 1000f) * hPx).roundToInt()
            val offsetY = if (mark.kind == MarkKind.HIGHLIGHT_BOX) {
                (targetY - ((mark.height / 2000f) * hPx).roundToInt() - 62).coerceAtLeast(16)
            } else {
                (targetY + 26).coerceIn(16, (hPx - 110).roundToInt().coerceAtLeast(16))
            }
            val offsetX = (targetX - 180).coerceIn(16, (wPx - 360).roundToInt().coerceAtLeast(16))

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .widthIn(max = 220.dp)
                    .background(noteBg.copy(alpha = 0.94f), RoundedCornerShape(14.dp))
                    .border(1.dp, defaultAccent.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = mark.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = noteText,
                )
            }
        }

        // Animated Skydive AI Mouse Cursor Arrow
        if (cursor.visible) {
            val cursorPxX = ((animatedCursorX / 1000f) * wPx).roundToInt().coerceIn(4, (wPx - 20).roundToInt().coerceAtLeast(4))
            val cursorPxY = ((animatedCursorY / 1000f) * hPx).roundToInt().coerceIn(4, (hPx - 20).roundToInt().coerceAtLeast(4))
            val cursorAccent = if (cursor.isClicking) AmberAct else defaultAccent

            // Crisp pointer arrow whose tip sits right at (cursorPxX, cursorPxY)
            Canvas(
                modifier = Modifier
                    .offset { IntOffset(cursorPxX - 12, cursorPxY - 12) }
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = cursorClickScale
                        scaleY = cursorClickScale
                    }
            ) {
                val tip = Offset(12f, 12f)
                // Soft glowing halo at cursor tip
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(cursorAccent.copy(alpha = if (cursor.isClicking) 0.72f else 0.42f), Color.Transparent),
                        center = tip,
                        radius = if (cursor.isClicking) 38f else 28f,
                    ),
                    radius = if (cursor.isClicking) 38f else 28f,
                    center = tip,
                )

                val arrowPath = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(tip.x + 2f, tip.y + 62f)
                    lineTo(tip.x + 19f, tip.y + 47f)
                    lineTo(tip.x + 32f, tip.y + 72f)
                    lineTo(tip.x + 43f, tip.y + 66f)
                    lineTo(tip.x + 30f, tip.y + 41f)
                    lineTo(tip.x + 52f, tip.y + 40f)
                    close()
                }
                // Drop shadow silhouette for crisp contrast over any app background
                drawPath(
                    path = arrowPath,
                    color = Color.Black.copy(alpha = 0.55f),
                    style = Stroke(width = 8f, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
                // Luminous white cursor body
                drawPath(
                    path = arrowPath,
                    color = Color.White,
                )
                // Accent edge outline
                drawPath(
                    path = arrowPath,
                    color = cursorAccent,
                    style = Stroke(width = 3.5f, join = StrokeJoin.Round, cap = StrokeCap.Round),
                )
            }

            // Compact floating label badge next to cursor tail
            if (cursor.label.isNotBlank()) {
                val badgeX = (cursorPxX + 26).coerceIn(12, (wPx - 240).roundToInt().coerceAtLeast(12))
                val badgeY = (cursorPxY + 28).coerceIn(12, (hPx - 80).roundToInt().coerceAtLeast(12))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(badgeX, badgeY) }
                        .widthIn(max = 180.dp)
                        .background(ObsidianSolid.copy(alpha = 0.94f), RoundedCornerShape(999.dp))
                        .border(1.dp, cursorAccent.copy(alpha = 0.85f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = cursor.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
