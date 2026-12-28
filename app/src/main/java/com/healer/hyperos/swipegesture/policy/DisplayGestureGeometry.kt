package com.healer.hyperos.swipegesture.policy

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shared phone + tablet display geometry calculations for edge trigger zones, horizontal
 * activation thresholds, vertical selection steps, and opposite-edge capsule margins.
 *
 * Design goals:
 * - Preserve Xiaomi 17 portrait (`1220x2656 @ 3.25`, `375dp x 817dp`) pixel behavior 1:1.
 * - Prevent wide/tablet screens (e.g. Xiaomi Pad 8 Pro `2136x3200` / `3200x2136 @ 2.75`,
 *   `777dp x 1164dp`) from requiring unreachable 5+ cm horizontal swipes or pushing the
 *   opposite-edge capsule too far inward from the screen edge.
 */
object DisplayGestureGeometry {

    const val MIN_EDGE_INSET_PX = 68
    const val EDGE_INSET_DP = 28f

    /**
     * Upper bound on the logical reference width (in dp) used for `slideDistanceRatio` and
     * opposite-edge capsule margin calculations.
     *
     * Exceeds standard phone portrait widths (~360–412dp) so phone portrait remains exact,
     * while capping tablet & landscape reference width to a comfortable single-thumb span.
     */
    const val MAX_SLIDE_REF_WIDTH_DP = 440f

    /**
     * Upper bound on the logical reference height (in dp) used for `menuStepRatio` vertical
     * selection steps so tall tablet portrait screens keep crisp ~50–56dp per-item travel.
     */
    const val MAX_STEP_REF_HEIGHT_DP = 860f

    const val OVERLAY_EDGE_GAP_WIDTH_RATIO = 0.036f
    const val MIN_OVERLAY_EDGE_GAP_PX = 12
    /** Lower bound matching `OppositeEdgeCapsuleView.effectiveScale` landscape auto-shrink floor. */
    const val MIN_EFFECTIVE_OVERLAY_SCALE = 0.55f
    const val CAPSULE_SLOT_SIZE_DP = 46f
    const val CAPSULE_SLOT_GAP_DP = 7f
    const val CAPSULE_VERTICAL_CHROME_DP = 60f
    const val MAX_OVERLAY_HEIGHT_RATIO = 0.84f
    const val MIN_OVERLAY_MAX_HEIGHT_PX = 120f
    const val OVERLAY_VERTICAL_MARGIN_RATIO = 0.03f
    const val MIN_OVERLAY_VERTICAL_MARGIN_DP = 24f

    fun edgeInsetPx(density: Float): Int {
        val validDensity = sanitizePositive(density)
        return if (validDensity != null) {
            maxOf(MIN_EDGE_INSET_PX, (EDGE_INSET_DP * validDensity).roundToInt())
        } else {
            MIN_EDGE_INSET_PX
        }
    }

    fun slideReferenceWidthPx(screenWidth: Int, density: Float): Float {
        val safeWidth = screenWidth.coerceAtLeast(1).toFloat()
        val validDensity = sanitizePositive(density) ?: return safeWidth
        val capPx = (MAX_SLIDE_REF_WIDTH_DP * validDensity).coerceAtLeast(1f)
        return min(safeWidth, capPx)
    }

    fun stepReferenceHeightPx(screenHeight: Int, density: Float): Float {
        val safeHeight = screenHeight.coerceAtLeast(1).toFloat()
        val validDensity = sanitizePositive(density) ?: return safeHeight
        val capPx = (MAX_STEP_REF_HEIGHT_DP * validDensity).coerceAtLeast(1f)
        return min(safeHeight, capPx)
    }

    /**
     * Computes the actual visual scale applied by `OppositeEdgeCapsuleView`, auto-shrinking
     * cleanly in short landscape displays down to [MIN_EFFECTIVE_OVERLAY_SCALE] so the capsule
     * fits within [MAX_OVERLAY_HEIGHT_RATIO] of the screen height.
     */
    fun computeEffectiveOverlayScale(
        requestedScale: Float,
        candidateCount: Int,
        displayHeightPx: Int,
        density: Float,
    ): Float {
        val rawScale = (if (requestedScale.isFinite()) requestedScale else SwipeGestureSettings.DEFAULT_MENU_SCALE)
            .coerceIn(SwipeGestureSettings.MIN_MENU_SCALE, SwipeGestureSettings.MAX_MENU_SCALE)
        val validDensity = sanitizePositive(density) ?: return rawScale
        if (displayHeightPx <= 0) return rawScale

        val count = candidateCount.coerceAtLeast(1)
        val baseHeightPx = (
            CAPSULE_VERTICAL_CHROME_DP +
                count * CAPSULE_SLOT_SIZE_DP +
                (count - 1) * CAPSULE_SLOT_GAP_DP
            ) * validDensity
        val maxHeightPx = (displayHeightPx * MAX_OVERLAY_HEIGHT_RATIO)
            .coerceAtLeast(MIN_OVERLAY_MAX_HEIGHT_PX)
        return min(rawScale, maxHeightPx / baseHeightPx)
            .coerceAtLeast(MIN_EFFECTIVE_OVERLAY_SCALE)
    }

    fun computeOverlayMarginX(
        screenWidth: Int,
        density: Float,
        scale: Float,
        edgeInsetOffsetPx: Int,
    ): Int {
        val safeScale = if (scale.isFinite()) {
            scale.coerceIn(MIN_EFFECTIVE_OVERLAY_SCALE, SwipeGestureSettings.MAX_MENU_SCALE)
        } else {
            SwipeGestureSettings.DEFAULT_MENU_SCALE
        }
        val refWidth = slideReferenceWidthPx(screenWidth, density)
        val desiredEdgeGapPx = (refWidth * OVERLAY_EDGE_GAP_WIDTH_RATIO * safeScale)
            .roundToInt()
            .coerceAtLeast(MIN_OVERLAY_EDGE_GAP_PX)
        return (desiredEdgeGapPx - edgeInsetOffsetPx.coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun computeOverlayMarginY(screenHeight: Int, density: Float): Int {
        val safeHeight = screenHeight.coerceAtLeast(0)
        val ratioMargin = (safeHeight * OVERLAY_VERTICAL_MARGIN_RATIO).roundToInt()
        val dpMargin = sanitizePositive(density)?.let {
            (MIN_OVERLAY_VERTICAL_MARGIN_DP * it).roundToInt()
        } ?: 0
        return maxOf(ratioMargin, dpMargin).coerceAtLeast(0)
    }

    private fun sanitizePositive(value: Float): Float? =
        if (value.isFinite() && value > 0f) value else null
}
