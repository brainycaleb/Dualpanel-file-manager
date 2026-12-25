package com.example.ui.components

import android.graphics.Rect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import kotlinx.coroutines.flow.emptyFlow

/**
 * Semantic foldable & flip hardware posture derived from Jetpack WindowManager
 * plus compact cover-screen heuristics for flip outer displays.
 */
enum class HingeKind(val badgeLabel: String) {
    FLAT(""),
    BOOK("BOOK"),
    TABLETOP("FLEX"),
    SEPARATING_VERTICAL("DUAL"),
    SEPARATING_HORIZONTAL("DUAL-H")
}

@Immutable
data class FoldPosture(
    val hingeKind: HingeKind = HingeKind.FLAT,
    val isHalfOpened: Boolean = false,
    val isSeparating: Boolean = false,
    val isOccluding: Boolean = false,
    val hingeFraction: Float = 0.5f,
    val hingeGapDp: Dp = 10.dp,
    val isCoverOrCompactFlip: Boolean = false,
    val isUnfoldedLarge: Boolean = false,
    val widthDp: Float = 411f,
    val heightDp: Float = 891f
) {
    val isBook: Boolean
        get() = hingeKind == HingeKind.BOOK || hingeKind == HingeKind.SEPARATING_VERTICAL

    val isTabletop: Boolean
        get() = hingeKind == HingeKind.TABLETOP || hingeKind == HingeKind.SEPARATING_HORIZONTAL

    val hasPhysicalHinge: Boolean
        get() = hingeKind != HingeKind.FLAT

    val isSmallWidth: Boolean
        get() = widthDp < 400f

    val isUltraNarrowWidth: Boolean
        get() = widthDp < 350f

    val isCompactHeight: Boolean
        get() = heightDp < 600f

    val badgeLabel: String
        get() = when {
            hingeKind != HingeKind.FLAT -> hingeKind.badgeLabel
            isCoverOrCompactFlip -> "COVER"
            else -> ""
        }

    companion object {
        val FLAT = FoldPosture()
    }
}

val LocalFoldPosture = compositionLocalOf { FoldPosture.FLAT }

/**
 * Pure posture resolver kept free of Android UI dependencies so every foldable/flip
 * and small-screen edge case can be unit-tested deterministically.
 */
fun computeFoldPosture(
    windowWidthPx: Int,
    windowHeightPx: Int,
    density: Float,
    foldingBounds: Rect?,
    orientationIsVertical: Boolean,
    isHalfOpened: Boolean,
    isSeparating: Boolean,
    isOccluding: Boolean
): FoldPosture {
    val safeDensity = density.coerceAtLeast(0.5f)
    val widthDp = windowWidthPx / safeDensity
    val heightDp = windowHeightPx / safeDensity
    val isCover = widthDp < 360f || heightDp < 460f
    val isUnfolded = widthDp >= 600f && heightDp >= 480f

    if (foldingBounds == null || (!isHalfOpened && !isSeparating && !isOccluding)) {
        return FoldPosture(
            hingeKind = HingeKind.FLAT,
            isHalfOpened = false,
            isSeparating = false,
            isOccluding = false,
            hingeFraction = 0.5f,
            hingeGapDp = 10.dp,
            isCoverOrCompactFlip = isCover,
            isUnfoldedLarge = isUnfolded,
            widthDp = widthDp,
            heightDp = heightDp
        )
    }

    val kind = when {
        orientationIsVertical && isHalfOpened -> HingeKind.BOOK
        !orientationIsVertical && isHalfOpened -> HingeKind.TABLETOP
        orientationIsVertical -> HingeKind.SEPARATING_VERTICAL
        else -> HingeKind.SEPARATING_HORIZONTAL
    }

    val rawFraction = if (orientationIsVertical && windowWidthPx > 0) {
        foldingBounds.exactCenterX() / windowWidthPx.toFloat()
    } else if (!orientationIsVertical && windowHeightPx > 0) {
        foldingBounds.exactCenterY() / windowHeightPx.toFloat()
    } else {
        0.5f
    }
    val fraction = rawFraction.coerceIn(0.32f, 0.68f)

    val rawSpanPx = if (orientationIsVertical) foldingBounds.width() else foldingBounds.height()
    val minSafeGapDp = if (isOccluding || isSeparating) 16.dp else 12.dp
    val computedGapDp = (rawSpanPx / safeDensity).dp
    val safeGap = computedGapDp.coerceIn(minSafeGapDp, 48.dp)

    return FoldPosture(
        hingeKind = kind,
        isHalfOpened = isHalfOpened,
        isSeparating = isSeparating,
        isOccluding = isOccluding,
        hingeFraction = fraction,
        hingeGapDp = safeGap,
        isCoverOrCompactFlip = isCover && kind == HingeKind.FLAT,
        isUnfoldedLarge = isUnfolded,
        widthDp = widthDp,
        heightDp = heightDp
    )
}

/**
 * Resolves the workspace layout mode taking dual-pane preference, foldable posture,
 * and ultra-narrow small screens into account.
 */
fun resolveEffectiveLayoutMode(
    preferred: com.example.data.LayoutMode,
    dualPaneEnabled: Boolean,
    autoFoldAdapt: Boolean,
    posture: FoldPosture,
    workspaceWidthDp: Float
): com.example.data.LayoutMode = when {
    !dualPaneEnabled -> com.example.data.LayoutMode.SINGLE_EXPANDED
    autoFoldAdapt && posture.isCoverOrCompactFlip -> com.example.data.LayoutMode.SINGLE_EXPANDED
    autoFoldAdapt && posture.isBook -> com.example.data.LayoutMode.SPLIT_VERTICAL
    autoFoldAdapt && posture.isTabletop -> com.example.data.LayoutMode.SPLIT_HORIZONTAL
    preferred == com.example.data.LayoutMode.SPLIT_VERTICAL && workspaceWidthDp < 340f ->
        com.example.data.LayoutMode.SINGLE_EXPANDED
    else -> preferred
}

/**
 * Adaptive minimum grid tile size (in dp) so small phones and narrow split panes
 * cleanly fit 2-3 readable columns without cramped or oversized tiles.
 */
fun adaptiveGridMinCellSizeDp(paneWidthDp: Float): Int = when {
    paneWidthDp < 200f -> 64
    paneWidthDp < 320f -> 74
    paneWidthDp < 480f -> 88
    else -> 108
}

/**
 * Scales the right-to-left folder back-swipe threshold proportionally to the pane width
 * so narrow split panes and small screens trigger back navigation effortlessly.
 */
fun computeSwipeBackThresholdPx(containerWidthPx: Float, density: Float): Float {
    val safeDensity = density.coerceAtLeast(0.5f)
    return (containerWidthPx * 0.24f).coerceIn(44f * safeDensity, 74f * safeDensity)
}

/**
 * Observes live Jetpack WindowManager folding features and computes [FoldPosture].
 * Falls back cleanly to flat / size-class detection on standard phones and previews.
 */
@Composable
fun rememberFoldPosture(
    windowWidthPx: Int,
    windowHeightPx: Int
): FoldPosture {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val activity = remember(context) { context.findActivityOrNull() }
    val layoutFlow = remember(activity) {
        if (activity != null) {
            runCatching { WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity) }
                .getOrElse { emptyFlow() }
        } else {
            emptyFlow()
        }
    }
    val layoutInfo by layoutFlow.collectAsStateWithLifecycle(initialValue = WindowLayoutInfo(emptyList()))
    val folding = layoutInfo.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()

    return remember(windowWidthPx, windowHeightPx, density, folding) {
        if (folding != null) {
            computeFoldPosture(
                windowWidthPx = windowWidthPx,
                windowHeightPx = windowHeightPx,
                density = density,
                foldingBounds = folding.bounds,
                orientationIsVertical = folding.orientation == FoldingFeature.Orientation.VERTICAL,
                isHalfOpened = folding.state == FoldingFeature.State.HALF_OPENED,
                isSeparating = folding.isSeparating,
                isOccluding = folding.occlusionType == FoldingFeature.OcclusionType.FULL
            )
        } else {
            computeFoldPosture(
                windowWidthPx = windowWidthPx,
                windowHeightPx = windowHeightPx,
                density = density,
                foldingBounds = null,
                orientationIsVertical = true,
                isHalfOpened = false,
                isSeparating = false,
                isOccluding = false
            )
        }
    }
}
