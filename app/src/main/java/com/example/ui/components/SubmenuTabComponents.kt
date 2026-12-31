package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RiskRed
import com.example.ui.theme.SubmenuDistinctAccentPalette

/**
 * Solid, theme-harmonized scrollable submenu chip.
 * Automatically adapts to whichever theme palette the user selected in settings:
 * - Selected: solid `primary` fill, `onPrimary` ExtraBold text & icon, check badge,
 *   elevated `secondary` border, and a crisp `3.dp` solid bottom accent indicator bar.
 * - Unselected: solid `secondaryContainer` fill with `onSecondaryContainer` text & icon.
 */
@Composable
fun ColoredSubmenuChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    accentColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    badgeCount: Int = 0,
    badgeColor: Color = RiskRed
) {
    @Suppress("UNUSED_VARIABLE")
    val ignoredLegacyAccent = accentColor

    val colorScheme = MaterialTheme.colorScheme
    val containerColor = if (selected) colorScheme.primary else colorScheme.secondaryContainer
    val contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSecondaryContainer
    val borderColor = if (selected) colorScheme.secondary else colorScheme.outlineVariant

    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = if (selected) 4.dp else 0.dp,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = borderColor
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .heightIn(min = 48.dp)
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                )
                if (badgeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = badgeColor,
                        contentColor = Color.White
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else "$badgeCount",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Submenú seleccionado",
                        tint = contentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(colorScheme.secondary)
                )
            }
        }
    }
}

fun submenuAccentAt(index: Int): Color =
    SubmenuDistinctAccentPalette[index.mod(SubmenuDistinctAccentPalette.size)]
