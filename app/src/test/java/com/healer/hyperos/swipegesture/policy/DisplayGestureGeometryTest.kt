package com.healer.hyperos.swipegesture.policy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayGestureGeometryTest {

    @Test
    fun xiaomi17PortraitPreservesExactOriginalPixelGeometry() {
        val width = 1220
        val height = 2656
        val density = 3.25f

        assertEquals(91, DisplayGestureGeometry.edgeInsetPx(density))
        assertEquals(1220f, DisplayGestureGeometry.slideReferenceWidthPx(width, density), 1e-4f)
        assertEquals(2656f, DisplayGestureGeometry.stepReferenceHeightPx(height, density), 1e-4f)
        // Edge pad at scale=1.0 is round(15 * 3.25) = 49px; desired gap is round(1220 * 0.036) = 44px -> marginX = 0.
        assertEquals(0, DisplayGestureGeometry.computeOverlayMarginX(width, density, 1.0f, 49))
        assertEquals(80, DisplayGestureGeometry.computeOverlayMarginY(height, density))
    }

    @Test
    fun xiaomiPad8ProPortraitAndLandscapeCapSlideWidthAndKeepConsistentOppositeEdgeMargin() {
        val density = 2.75f
        val edgePadScale1 = 41 // round(15 * 2.75)

        // Edge inset (77px) cleanly covers Pad 8 Pro's 57px GestureStubLeft/Right.
        val edgeInset = DisplayGestureGeometry.edgeInsetPx(density)
        assertEquals(77, edgeInset)
        assertTrue(edgeInset > 57)

        // Both portrait (2136x3200) and landscape (3200x2136) cap slide reference width to 440dp = 1210px.
        assertEquals(1210f, DisplayGestureGeometry.slideReferenceWidthPx(2136, density), 1e-4f)
        assertEquals(1210f, DisplayGestureGeometry.slideReferenceWidthPx(3200, density), 1e-4f)

        // Portrait height (3200px = 1164dp) caps step reference to 860dp = 2365px; landscape (2136px = 777dp) stays 2136px.
        assertEquals(2365f, DisplayGestureGeometry.stepReferenceHeightPx(3200, density), 1e-4f)
        assertEquals(2136f, DisplayGestureGeometry.stepReferenceHeightPx(2136, density), 1e-4f)

        // Opposite-edge margin stays crisp (3px + 41px = 44px ~ 16dp) instead of drifting 115px inward.
        assertEquals(3, DisplayGestureGeometry.computeOverlayMarginX(3200, density, 1.0f, edgePadScale1))
        assertEquals(3, DisplayGestureGeometry.computeOverlayMarginX(2136, density, 1.0f, edgePadScale1))

        // Vertical margin respects both 3% screen height and 24dp minimum.
        assertEquals(96, DisplayGestureGeometry.computeOverlayMarginY(3200, density))
        assertEquals(66, DisplayGestureGeometry.computeOverlayMarginY(2136, density))
    }

    @Test
    fun overlayMarginXHonorsAutoShrunkEffectiveScaleDownToFloor() {
        val width = 3200
        val density = 2.75f
        // refWidth = 1210px.
        // At effectiveScale = 0.70f: desiredEdgeGapPx = round(1210 * 0.036 * 0.70) = 30.
        // At effectiveScale = 0.60f: desiredEdgeGapPx = round(1210 * 0.036 * 0.60) = 26.
        // At effectiveScale = 0.55f: desiredEdgeGapPx = round(1210 * 0.036 * 0.55) = 24.
        assertEquals(30, DisplayGestureGeometry.computeOverlayMarginX(width, density, 0.70f, 0))
        assertEquals(26, DisplayGestureGeometry.computeOverlayMarginX(width, density, 0.60f, 0))
        assertEquals(
            24,
            DisplayGestureGeometry.computeOverlayMarginX(
                width,
                density,
                DisplayGestureGeometry.MIN_EFFECTIVE_OVERLAY_SCALE,
                0,
            ),
        )
        // With matching edgePadPx = round(15 * 2.75 * 0.55) = 23px, marginX is 1px (total 24px),
        // instead of jumping to 7px (total 30px) as it would if clamped at MIN_MENU_SCALE (0.70f).
        assertEquals(
            1,
            DisplayGestureGeometry.computeOverlayMarginX(
                width,
                density,
                DisplayGestureGeometry.MIN_EFFECTIVE_OVERLAY_SCALE,
                23,
            ),
        )
        // Scales below 0.55f clamp to 0.55f; scales above MAX_MENU_SCALE (1.40f) clamp to 1.40f.
        assertEquals(24, DisplayGestureGeometry.computeOverlayMarginX(width, density, 0.20f, 0))
        assertEquals(61, DisplayGestureGeometry.computeOverlayMarginX(width, density, 2.50f, 0))
    }

    @Test
    fun handlesInvalidDensityAndBoundaryValuesSafely() {
        assertEquals(DisplayGestureGeometry.MIN_EDGE_INSET_PX, DisplayGestureGeometry.edgeInsetPx(0f))
        assertEquals(DisplayGestureGeometry.MIN_EDGE_INSET_PX, DisplayGestureGeometry.edgeInsetPx(-2f))
        assertEquals(DisplayGestureGeometry.MIN_EDGE_INSET_PX, DisplayGestureGeometry.edgeInsetPx(Float.NaN))
        assertEquals(DisplayGestureGeometry.MIN_EDGE_INSET_PX, DisplayGestureGeometry.edgeInsetPx(Float.POSITIVE_INFINITY))

        // Unknown density falls back to raw pixel width/height (preserving legacy unit test behavior).
        assertEquals(1000f, DisplayGestureGeometry.slideReferenceWidthPx(1000, 0f), 1e-4f)
        assertEquals(2000f, DisplayGestureGeometry.stepReferenceHeightPx(2000, Float.NaN), 1e-4f)

        // Non-finite scale and negative dimensions never produce negative margins or NaN.
        assertEquals(
            0,
            DisplayGestureGeometry.computeOverlayMarginX(0, 2.75f, Float.NaN, 40),
        )
        assertEquals(
            66,
            DisplayGestureGeometry.computeOverlayMarginY(0, 2.75f),
        )
    }

    @Test
    fun effectiveOverlayScaleAutoShrinksConsistentlyWithOverlayMarginXAndHandlesInvalidInputs() {
        // Xiaomi 17 landscape (2656x1220 @ 3.25) with 10 candidates auto-shrinks to floor 0.55f.
        val x17LandscapeScale = DisplayGestureGeometry.computeEffectiveOverlayScale(
            requestedScale = 1.0f,
            candidateCount = 10,
            displayHeightPx = 1220,
            density = 3.25f,
        )
        assertEquals(DisplayGestureGeometry.MIN_EFFECTIVE_OVERLAY_SCALE, x17LandscapeScale, 1e-4f)
        // edgePadPx = round(15 * 3.25 * 0.55) = 27px; refWidth = 1430px; desiredGap = round(1430 * 0.036 * 0.55) = 28px.
        assertEquals(
            1,
            DisplayGestureGeometry.computeOverlayMarginX(2656, 3.25f, x17LandscapeScale, 27),
        )

        // 1080p landscape (2400x1080 @ 2.75) with 10 candidates lands between 0.55f and 0.70f (~0.5659f).
        val phone1080Scale = DisplayGestureGeometry.computeEffectiveOverlayScale(
            requestedScale = 1.0f,
            candidateCount = 10,
            displayHeightPx = 1080,
            density = 2.75f,
        )
        assertTrue(phone1080Scale > DisplayGestureGeometry.MIN_EFFECTIVE_OVERLAY_SCALE)
        assertTrue(phone1080Scale < SwipeGestureSettings.MIN_MENU_SCALE)

        // Xiaomi Pad 8 Pro landscape (3200x2136 @ 2.75) with 10 candidates caps 1.40f down to ~1.119f.
        val padLandscapeScale = DisplayGestureGeometry.computeEffectiveOverlayScale(
            requestedScale = 1.40f,
            candidateCount = 10,
            displayHeightPx = 2136,
            density = 2.75f,
        )
        assertEquals(1.1191f, padLandscapeScale, 1e-3f)

        // Invalid density, displayHeightPx, or NaN requestedScale never produce NaN or false shrink.
        assertEquals(
            1.0f,
            DisplayGestureGeometry.computeEffectiveOverlayScale(1.0f, 10, 1220, Float.NaN),
            1e-4f,
        )
        assertEquals(
            1.0f,
            DisplayGestureGeometry.computeEffectiveOverlayScale(1.0f, 10, 1220, 0f),
            1e-4f,
        )
        assertEquals(
            1.0f,
            DisplayGestureGeometry.computeEffectiveOverlayScale(1.0f, 10, 1220, -2.75f),
            1e-4f,
        )
        assertEquals(
            1.2f,
            DisplayGestureGeometry.computeEffectiveOverlayScale(1.2f, 10, 0, 2.75f),
            1e-4f,
        )
        assertEquals(
            SwipeGestureSettings.DEFAULT_MENU_SCALE,
            DisplayGestureGeometry.computeEffectiveOverlayScale(Float.NaN, 5, 2656, 3.25f),
            1e-4f,
        )
    }
}
