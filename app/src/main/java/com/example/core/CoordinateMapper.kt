package com.example.core

import kotlin.math.roundToInt

data class PixelPoint(val x: Float, val y: Float)

object CoordinateMapper {
    const val NORMALIZED_MAX = 1000

    /**
     * Maps normalized 0..1000 coordinates from Gemini into physical/logical screen pixels,
     * clamping out-of-range coordinates safely within visible display bounds and optional safe margins.
     */
    fun toPixels(
        normX: Int,
        normY: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        insetLeftPx: Int = 0,
        insetTopPx: Int = 0,
        insetRightPx: Int = 0,
        insetBottomPx: Int = 0,
    ): PixelPoint {
        val safeWidth = (screenWidthPx - insetLeftPx - insetRightPx).coerceAtLeast(1)
        val safeHeight = (screenHeightPx - insetTopPx - insetBottomPx).coerceAtLeast(1)
        val clampedX = normX.coerceIn(0, NORMALIZED_MAX)
        val clampedY = normY.coerceIn(0, NORMALIZED_MAX)
        val px = insetLeftPx + (clampedX / NORMALIZED_MAX.toFloat()) * safeWidth
        val py = insetTopPx + (clampedY / NORMALIZED_MAX.toFloat()) * safeHeight
        return PixelPoint(
            x = px.coerceIn(0f, screenWidthPx.coerceAtLeast(1).toFloat()),
            y = py.coerceIn(0f, screenHeightPx.coerceAtLeast(1).toFloat()),
        )
    }

    /**
     * Inverse maps a physical screen pixel position back to normalized 0..1000 coordinates.
     */
    fun toNormalized(
        px: Float,
        py: Float,
        screenWidthPx: Int,
        screenHeightPx: Int,
    ): Pair<Int, Int> {
        val w = screenWidthPx.coerceAtLeast(1).toFloat()
        val h = screenHeightPx.coerceAtLeast(1).toFloat()
        val nx = ((px / w) * NORMALIZED_MAX).roundToInt().coerceIn(0, NORMALIZED_MAX)
        val ny = ((py / h) * NORMALIZED_MAX).roundToInt().coerceIn(0, NORMALIZED_MAX)
        return nx to ny
    }

    /**
     * Calculates resized JPEG dimensions preserving aspect ratio with the longest side capped at maxSidePx.
     */
    fun computeScaledSize(width: Int, height: Int, maxSidePx: Int = 1024): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return maxSidePx to maxSidePx
        val longest = maxOf(width, height)
        if (longest <= maxSidePx) return width to height
        val scale = maxSidePx.toFloat() / longest.toFloat()
        val newW = (width * scale).roundToInt().coerceAtLeast(1)
        val newH = (height * scale).roundToInt().coerceAtLeast(1)
        return newW to newH
    }
}
