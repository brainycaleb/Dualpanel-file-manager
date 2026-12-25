package com.example

import android.graphics.Rect
import androidx.compose.ui.unit.dp
import com.example.ui.components.HingeKind
import com.example.ui.components.computeFoldPosture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FoldablePostureTest {

    @Test
    fun flatStandardPhoneResolvesToFlatPosture() {
        val posture = computeFoldPosture(
            windowWidthPx = 1080,
            windowHeightPx = 2400,
            density = 2.75f,
            foldingBounds = null,
            orientationIsVertical = true,
            isHalfOpened = false,
            isSeparating = false,
            isOccluding = false
        )
        assertEquals(HingeKind.FLAT, posture.hingeKind)
        assertFalse(posture.hasPhysicalHinge)
        assertFalse(posture.isCoverOrCompactFlip)
        assertFalse(posture.isUnfoldedLarge)
        assertEquals("", posture.badgeLabel)
    }

    @Test
    fun flipCoverScreenShortHeightTriggersCompactCoverMode() {
        val posture = computeFoldPosture(
            windowWidthPx = 748,
            windowHeightPx = 720,
            density = 2.0f,
            foldingBounds = null,
            orientationIsVertical = false,
            isHalfOpened = false,
            isSeparating = false,
            isOccluding = false
        )
        assertEquals(HingeKind.FLAT, posture.hingeKind)
        assertTrue(posture.isCoverOrCompactFlip)
        assertEquals("COVER", posture.badgeLabel)
    }

    @Test
    fun narrowOuterScreenTriggersCompactCoverMode() {
        val posture = computeFoldPosture(
            windowWidthPx = 904,
            windowHeightPx = 2316,
            density = 2.75f,
            foldingBounds = null,
            orientationIsVertical = true,
            isHalfOpened = false,
            isSeparating = false,
            isOccluding = false
        )
        assertTrue(posture.isCoverOrCompactFlip)
        assertFalse(posture.isUnfoldedLarge)
    }

    @Test
    fun bookHalfOpenedVerticalHingeSnapsSplitRatioAndSafeGap() {
        val posture = computeFoldPosture(
            windowWidthPx = 2000,
            windowHeightPx = 2200,
            density = 2.5f,
            foldingBounds = Rect(980, 0, 1020, 2200),
            orientationIsVertical = true,
            isHalfOpened = true,
            isSeparating = true,
            isOccluding = false
        )
        assertEquals(HingeKind.BOOK, posture.hingeKind)
        assertTrue(posture.isBook)
        assertFalse(posture.isTabletop)
        assertTrue(posture.isUnfoldedLarge)
        assertEquals(0.5f, posture.hingeFraction, 0.01f)
        assertEquals(16.dp, posture.hingeGapDp)
        assertEquals("BOOK", posture.badgeLabel)
    }

    @Test
    fun tabletopFlexModeHorizontalHingeComputesOffCenterFraction() {
        val posture = computeFoldPosture(
            windowWidthPx = 1080,
            windowHeightPx = 2200,
            density = 2.5f,
            foldingBounds = Rect(0, 1040, 1080, 1100),
            orientationIsVertical = false,
            isHalfOpened = true,
            isSeparating = true,
            isOccluding = true
        )
        assertEquals(HingeKind.TABLETOP, posture.hingeKind)
        assertTrue(posture.isTabletop)
        assertFalse(posture.isBook)
        assertTrue(posture.isOccluding)
        assertEquals(1070f / 2200f, posture.hingeFraction, 0.01f)
        assertEquals(24.dp, posture.hingeGapDp)
        assertEquals("FLEX", posture.badgeLabel)
    }

    @Test
    fun separatingVerticalDualScreenFlagsDualBadgeAndMinGap() {
        val posture = computeFoldPosture(
            windowWidthPx = 2400,
            windowHeightPx = 1800,
            density = 2.0f,
            foldingBounds = Rect(1196, 0, 1204, 1800),
            orientationIsVertical = true,
            isHalfOpened = false,
            isSeparating = true,
            isOccluding = false
        )
        assertEquals(HingeKind.SEPARATING_VERTICAL, posture.hingeKind)
        assertTrue(posture.isBook)
        assertEquals(16.dp, posture.hingeGapDp)
        assertEquals("DUAL", posture.badgeLabel)
    }

    @Test
    fun separatingHorizontalDualScreenFlagsDualHBadge() {
        val posture = computeFoldPosture(
            windowWidthPx = 1200,
            windowHeightPx = 2400,
            density = 2.0f,
            foldingBounds = Rect(0, 1190, 1200, 1210),
            orientationIsVertical = false,
            isHalfOpened = false,
            isSeparating = true,
            isOccluding = false
        )
        assertEquals(HingeKind.SEPARATING_HORIZONTAL, posture.hingeKind)
        assertTrue(posture.isTabletop)
        assertEquals("DUAL-H", posture.badgeLabel)
    }

    @Test
    fun extremeHingeBoundsClampFractionAndGapSafely() {
        val posture = computeFoldPosture(
            windowWidthPx = 1000,
            windowHeightPx = 2000,
            density = 2.0f,
            foldingBounds = Rect(50, 0, 250, 2000),
            orientationIsVertical = true,
            isHalfOpened = true,
            isSeparating = true,
            isOccluding = true
        )
        assertEquals(0.32f, posture.hingeFraction, 0.001f)
        assertEquals(48.dp, posture.hingeGapDp)
    }
}
