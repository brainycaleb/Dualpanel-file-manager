package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.InlineTelemetry
import com.example.ui.theme.LocalPaneVaultStyle

/**
 * Minimal, precision toggle point rendered directly before any storage, folder, or file.
 * Keeps its visual footprint small (16.dp pill) while enforcing a 48.dp accessible tap target.
 */
@Composable
fun InlineInfoTogglePoint(
    expanded: Boolean,
    isLoading: Boolean,
    accentColor: Color,
    itemName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "inline_info_toggle_rot"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(
                onClickLabel = if (expanded) "Hide details for $itemName" else "Show details for $itemName",
                onClick = onClick
            )
            .let { if (tag.isNotBlank()) it.testTag(tag) else it },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(
                    if (expanded) accentColor.copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                )
                .border(
                    width = if (expanded) 1.2.dp else 0.9.dp,
                    color = if (expanded) accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                isLoading -> CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    strokeWidth = 1.4.dp,
                    color = accentColor
                )
                expanded -> Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Collapse info",
                    tint = accentColor,
                    modifier = Modifier
                        .size(12.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
                else -> Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                )
            }
        }
    }
}

/**
 * Compact, razor-thin High-Density Information row sliding directly beneath a storage,
 * folder, or file entry without bloated card elevation or wasted vertical space.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HighDensityInfoRow(
    telemetry: InlineTelemetry,
    accentColor: Color,
    compact: Boolean = false,
    onCopyHash: ((String, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val style = LocalPaneVaultStyle.current
    val mono = style.monoFontFamily
    val scale = style.fileListFontScale.coerceIn(0.8f, 1.35f)
    val labelSize = (9.5f * scale).sp
    val valueSize = (10f * scale).sp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                MaterialTheme.colorScheme.surfaceContainerLow.copy(
                    alpha = if (style.isGlassEnabled) 0.62f else 0.92f
                )
            )
            .testTag("high_density_info_${telemetry.key}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .background(accentColor.copy(alpha = if (style.isGlassEnabled) 0.08f else 0.055f))
                .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(accentColor.copy(alpha = 0.85f))
            )
            Spacer(modifier = Modifier.width(if (compact) 6.dp else 8.dp))
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                TelemetryDatum("SZ", telemetry.sizeText, labelSize, valueSize, mono, accentColor)
                TelemetryDatum("MOD", telemetry.modifiedText, labelSize, valueSize, mono, accentColor)
                TelemetryDatum("PERM", telemetry.permissionsText, labelSize, valueSize, mono, accentColor)
                TelemetryDatum("TYPE", telemetry.fileTypeText, labelSize, valueSize, mono, accentColor)
                val shaPreview = compactDigestPreview(telemetry.sha256)
                val mdPreview = compactDigestPreview(telemetry.md5)
                val shaCopyable = telemetry.sha256.length >= 32 && !telemetry.isLoading
                val mdCopyable = telemetry.md5.length >= 32 && !telemetry.isLoading
                TelemetryDatum(
                    label = "SHA256",
                    value = shaPreview,
                    labelSize = labelSize,
                    valueSize = valueSize,
                    mono = mono,
                    accentColor = accentColor,
                    onClick = if (shaCopyable && onCopyHash != null) {
                        { onCopyHash("SHA-256", telemetry.sha256) }
                    } else null
                )
                TelemetryDatum(
                    label = "MD5",
                    value = mdPreview,
                    labelSize = labelSize,
                    valueSize = valueSize,
                    mono = mono,
                    accentColor = accentColor,
                    onClick = if (mdCopyable && onCopyHash != null) {
                        { onCopyHash("MD5", telemetry.md5) }
                    } else null
                )
                if (!telemetry.errorText.isNullOrBlank()) {
                    TelemetryDatum(
                        label = "ERR",
                        value = telemetry.errorText,
                        labelSize = labelSize,
                        valueSize = valueSize,
                        mono = mono,
                        accentColor = MaterialTheme.colorScheme.error,
                        valueColor = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    }
}

@Composable
private fun TelemetryDatum(
    label: String,
    value: String,
    labelSize: androidx.compose.ui.unit.TextUnit,
    valueSize: androidx.compose.ui.unit.TextUnit,
    mono: androidx.compose.ui.text.font.FontFamily,
    accentColor: Color,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(accentColor.copy(alpha = 0.10f))
            .clickable(onClickLabel = "Copy $label", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 1.dp)
    } else {
        Modifier
    }
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = mono,
                fontSize = labelSize,
                lineHeight = labelSize * 1.25f,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor.copy(alpha = 0.90f),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = mono,
                fontSize = valueSize,
                lineHeight = valueSize * 1.25f
            ),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

internal fun compactDigestPreview(raw: String): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return "—"
    if (clean.length <= 16) return clean
    if (clean.startsWith("—") || clean.contains(' ')) return clean
    return "${clean.take(8)}…${clean.takeLast(6)}"
}
