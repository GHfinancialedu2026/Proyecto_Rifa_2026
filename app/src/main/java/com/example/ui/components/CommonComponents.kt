package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BoothReceiptIcon
import com.example.data.local.CompensationType
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tactile Swipe Gesture Interface for Critical Approvals (Swipe Right to Confirm, optional Reject button).
 */
@Composable
fun SwipeToConfirmBar(
    label: String,
    confirmColor: Color = RiskGreen,
    onConfirmed: () -> Unit,
    onRejected: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "swipe_confirm"
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    val thumbSizeDp = 48.dp
    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    var triggered by remember { mutableStateOf(false) }

    val maxDragPx = (trackWidthPx - thumbSizePx - with(density) { 8.dp.toPx() }).coerceAtLeast(1f)
    val progress = (dragOffsetPx / maxDragPx).coerceIn(0f, 1f)
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(stiffness = 500f),
        label = "swipe_offset"
    )
    val trackBg by animateColorAsState(
        targetValue = if (progress > 0.72f) confirmColor.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
        label = "swipe_bg"
    )

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onRejected != null) {
            FilledTonalIconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRejected()
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = RiskRedContainer,
                    contentColor = RiskRed
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("${testTagPrefix}_reject_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Rechazar acción")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(trackBg)
                .onSizeChanged { trackWidthPx = it.width.toFloat() }
                .padding(3.dp)
                .testTag("${testTagPrefix}_track"),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = if (triggered) "Confirmado ✓" else label,
                style = MaterialTheme.typography.labelLarge,
                color = if (progress > 0.6f) confirmColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(start = 44.dp, end = 12.dp)
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(animatedOffset.roundToInt(), 0) }
                    .size(thumbSizeDp)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(confirmColor, confirmColor.copy(alpha = 0.85f))
                        )
                    )
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            if (!triggered) {
                                dragOffsetPx = (dragOffsetPx + delta).coerceIn(0f, maxDragPx)
                            }
                        },
                        onDragStopped = {
                            if (dragOffsetPx >= maxDragPx * 0.72f) {
                                triggered = true
                                dragOffsetPx = maxDragPx
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirmed()
                            } else {
                                dragOffsetPx = 0f
                            }
                        }
                    )
                    .testTag("${testTagPrefix}_thumb"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (triggered) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Deslizar para confirmar",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

/**
 * Mandatory 2FA + Swipe-to-Confirm Dialog for Owner-Exclusive Critical Modifications.
 */
@Composable
fun OwnerTwoFactorDialog(
    title: String,
    description: String,
    confirmActionLabel: String = "Deslizar para Autorizar (2FA)",
    onDismiss: () -> Unit,
    onAuthorized: (twoFactorCode: String) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Shield,
                contentDescription = "Verificación 2FA Dueño",
                tint = BurnishedGold,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        codeError = null
                    },
                    label = { Text("Código 2FA del Dueño") },
                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = codeError != null,
                    supportingText = codeError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_2fa_input")
                )
                SwipeToConfirmBar(
                    label = confirmActionLabel,
                    confirmColor = BurnishedGold,
                    onConfirmed = {
                        if (code.trim().length < 4) {
                            codeError = "Ingrese el código 2FA obligatorio."
                        } else {
                            onAuthorized(code.trim())
                        }
                    },
                    testTagPrefix = "owner_2fa_swipe"
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("owner_2fa_cancel")) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Selects high-contrast foreground text/icon color for any colored panel header band
 * across all light, dark, and custom themes.
 */
fun panelHeaderContentColor(headerColor: Color): Color =
    if (headerColor.luminance() < 0.50f) Color.White else DeepInkText

/**
 * Semantic classification for all system notification and alert panels:
 * - [ALERT]: Critical / urgent alerts across the entire system -> Rosa suave ([AlertSoftRose]).
 * - Non-critical notifications / notices automatically receive a distinct header color by type.
 */
enum class SystemNotificationKind {
    /** Urgent / critical alert panel -> Rosa suave (soft rose). */
    ALERT,
    /** Positive confirmation, approval, or healthy status notice -> Green. */
    CONFIRMATION_SUCCESS,
    /** General informational or acknowledged notice -> Blue. */
    INFO_NOTICE,
    /** Operational action reminder (e.g. pending invoice to settle) -> Teal. */
    ACTION_REMINDER,
    /** Modification / audit change notice (e.g. Owner draw modification) -> Burnished Gold. */
    CHANGE_MODIFICATION,
    /** System / schedule / policy notice -> Purple. */
    SYSTEM_NOTICE
}

/**
 * Automatically resolves the panel header and matching border color for any notification or alert
 * panel according to its semantic [kind].
 */
fun notificationHeaderColor(kind: SystemNotificationKind): Color = when (kind) {
    SystemNotificationKind.ALERT -> AlertSoftRose
    SystemNotificationKind.CONFIRMATION_SUCCESS -> RiskGreen
    SystemNotificationKind.INFO_NOTICE -> InfoBlue
    SystemNotificationKind.ACTION_REMINDER -> ImperialTeal
    SystemNotificationKind.CHANGE_MODIFICATION -> BurnishedGold
    SystemNotificationKind.SYSTEM_NOTICE -> RestrictedPurple
}

/**
 * Adaptive body tint color for notification panels in both Light and Dark themes.
 */
@Composable
fun notificationBodyTintColor(kind: SystemNotificationKind): Color {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (kind) {
        SystemNotificationKind.ALERT -> if (isDark) AlertSoftRoseDarkContainer else AlertSoftRoseContainer
        SystemNotificationKind.CONFIRMATION_SUCCESS -> if (isDark) RiskGreenDarkContainer else RiskGreenContainer.copy(alpha = 0.52f)
        SystemNotificationKind.INFO_NOTICE -> if (isDark) MaterialTheme.colorScheme.surface else InfoBlue.copy(alpha = 0.08f)
        SystemNotificationKind.ACTION_REMINDER -> if (isDark) AdminIntDarkContainer.copy(alpha = 0.55f) else AdminIntContainer.copy(alpha = 0.45f)
        SystemNotificationKind.CHANGE_MODIFICATION -> if (isDark) RiskAmberDarkContainer.copy(alpha = 0.65f) else BurnishedGoldContainer.copy(alpha = 0.55f)
        SystemNotificationKind.SYSTEM_NOTICE -> if (isDark) AdminExtDarkContainer.copy(alpha = 0.60f) else AdminExtContainer.copy(alpha = 0.55f)
    }
}

/**
 * Deterministic, recognizable accent color assigned to each booth so booth chips and
 * the descriptive panel below share the exact same visual color identity when selected.
 */
fun boothAccentColor(boothId: String, index: Int): Color {
    if (BoothDistinctPalette.isEmpty()) return ImperialTeal
    val safeIndex = if (index >= 0) index % BoothDistinctPalette.size
    else (boothId.hashCode() and 0x7FFFFFFF) % BoothDistinctPalette.size
    return BoothDistinctPalette[safeIndex]
}

/**
 * Reusable system panel with a distinct colored top header band that visually separates the
 * header from the panel body and highlights the outer border in the exact same color as the header.
 */
@Composable
fun SystemTitledPanel(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    headerColor: Color = MaterialTheme.colorScheme.primary,
    bodyContainerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = MaterialTheme.shapes.medium,
    borderWidth: Dp = 1.4.dp,
    headerTrailing: (@Composable RowScope.(Color) -> Unit)? = null,
    bodyPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    bodySpacing: Dp = 6.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val onHeader = panelHeaderContentColor(headerColor)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = bodyContainerColor),
        border = BorderStroke(borderWidth, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(onHeader.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = onHeader,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = onHeader,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = onHeader.copy(alpha = 0.88f),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (headerTrailing != null) {
                    Spacer(Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        headerTrailing(onHeader)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bodyPadding),
                verticalArrangement = Arrangement.spacedBy(bodySpacing),
                content = content
            )
        }
    }
}

/**
 * Generic system panel card with a custom colored top header slot and matching outer border.
 */
@Composable
fun SystemHeaderBorderCard(
    headerColor: Color = MaterialTheme.colorScheme.primary,
    bodyContainerColor: Color = MaterialTheme.colorScheme.surface,
    shape: Shape = MaterialTheme.shapes.medium,
    borderWidth: Dp = 1.4.dp,
    modifier: Modifier = Modifier,
    headerPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    bodyPadding: PaddingValues = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
    bodySpacing: Dp = 6.dp,
    headerContent: @Composable RowScope.(Color) -> Unit,
    bodyContent: @Composable ColumnScope.() -> Unit
) {
    val onHeader = panelHeaderContentColor(headerColor)
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = bodyContainerColor),
        border = BorderStroke(borderWidth, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(headerPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                headerContent(onHeader)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bodyPadding),
                verticalArrangement = Arrangement.spacedBy(bodySpacing),
                content = bodyContent
            )
        }
    }
}

@Composable
fun StatMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val onHeader = panelHeaderContentColor(accentColor)
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.4.dp, accentColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentColor)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = onHeader,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(5.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(onHeader.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = onHeader,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun RoleChip(role: UserRole, isExternal: Boolean = false) {
    val bg = when (role) {
        UserRole.OWNER -> BurnishedGold.copy(alpha = 0.2f)
        UserRole.MANAGEMENT -> MidnightNavy.copy(alpha = 0.15f)
        UserRole.ADMINISTRATOR -> ImperialTeal.copy(alpha = 0.18f)
        UserRole.CASHIER -> RiskGreen.copy(alpha = 0.16f)
        UserRole.HR -> InfoBlue.copy(alpha = 0.16f)
        UserRole.SELLER -> MaterialTheme.colorScheme.surfaceVariant
        UserRole.ROTATOR -> RestrictedPurple.copy(alpha = 0.16f)
    }
    val fg = when (role) {
        UserRole.OWNER -> BurnishedGold
        UserRole.MANAGEMENT -> MaterialTheme.colorScheme.primary
        UserRole.ADMINISTRATOR -> ImperialTeal
        UserRole.CASHIER -> RiskGreen
        UserRole.HR -> InfoBlue
        UserRole.SELLER -> MaterialTheme.colorScheme.onSurfaceVariant
        UserRole.ROTATOR -> RestrictedPurple
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = if (isExternal) "${role.labelEs} • Ext" else role.labelEs,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val headerColor = MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerColor)
    val hasLowerBody = !subtitle.isNullOrBlank() || action != null

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.4.dp, headerColor),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = onHeader,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (hasLowerBody) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (action != null) {
                        Spacer(Modifier.width(8.dp))
                        action.invoke()
                    }
                }
            }
        }
    }
}

/**
 * Deterministic Canvas-drawn QR Verification Matrix for Digital Receipts (paperless/WhatsApp workflow).
 */
@Composable
fun QrCodeVerificationBox(
    code: String,
    modifier: Modifier = Modifier,
    qrPayload: String = code
) {
    val effectivePayload = qrPayload.ifBlank { code }
    val qrImageBitmap = remember(effectivePayload) {
        QrCodeUtility.generateQrBitmap(content = effectivePayload, sizePx = 280)?.asImageBitmap()
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SubtleBorderLight),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(10.dp)
        ) {
            if (qrImageBitmap != null) {
                Image(
                    bitmap = qrImageBitmap,
                    contentDescription = "Código QR verificable $code",
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.size(124.dp)
                )
            } else {
                Canvas(modifier = Modifier.size(96.dp)) {
                    val grid = 11
                    val cellW = size.width / grid
                    val cellH = size.height / grid
                    val seed = code.hashCode()
                    for (r in 0 until grid) {
                        for (c in 0 until grid) {
                            val isCorner = (r < 3 && c < 3) || (r < 3 && c >= grid - 3) || (r >= grid - 3 && c < 3)
                            val bit = ((seed ushr ((r * grid + c) % 31)) and 1) == 1
                            if (isCorner || bit) {
                                drawRect(
                                    color = Color(0xFF0D253F),
                                    topLeft = Offset(c * cellW, r * cellH),
                                    size = Size(cellW * 0.92f, cellH * 0.92f)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = code,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = DeepInkText
            )
        }
    }
}

fun formatMoney(amount: Double): String = com.example.data.repository.formatNetCordobas(amount)

fun formatTimestampEs(timestamp: Long): String {
    if (timestamp <= 0L) return "Sin registro"
    return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(timestamp))
}

fun boothReceiptIconVector(key: String): ImageVector {
    return when (BoothReceiptIcon.entries.firstOrNull { it.name == key } ?: BoothReceiptIcon.STORE) {
        BoothReceiptIcon.STORE -> Icons.Default.Storefront
        BoothReceiptIcon.STAR -> Icons.Default.Star
        BoothReceiptIcon.DIAMOND -> Icons.Default.Diamond
        BoothReceiptIcon.BOLT -> Icons.Default.Bolt
        BoothReceiptIcon.TROPHY -> Icons.Default.EmojiEvents
        BoothReceiptIcon.TICKET -> Icons.Default.ConfirmationNumber
        BoothReceiptIcon.VERIFIED -> Icons.Default.Verified
        BoothReceiptIcon.CROWN -> Icons.Default.WorkspacePremium
    }
}

/**
 * Renders a booth's custom logo persisted in Room (Base64 data URI) or legacy file/content URI.
 * Falls back cleanly to [fallback] when no logo has been uploaded.
 */
@Composable
fun BoothLogoImage(
    logoData: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null,
    fallback: @Composable () -> Unit
) {
    val trimmed = logoData.trim()
    if (trimmed.isBlank()) {
        fallback()
        return
    }
    if (trimmed.startsWith("data:image", ignoreCase = true)) {
        val context = LocalContext.current
        val decodedBitmap = remember(trimmed) {
            ReceiptImageHelper.decodeCustomLogoBitmap(context, trimmed)?.asImageBitmap()
        }
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                colorFilter = colorFilter,
                modifier = modifier
            )
        } else {
            fallback()
        }
    } else {
        AsyncImage(
            model = Uri.parse(trimmed),
            contentDescription = contentDescription,
            contentScale = contentScale,
            colorFilter = colorFilter,
            modifier = modifier
        )
    }
}

/**
 * Distinct color-coded visual badge separating Internal corporate operations
 * from External / Rental (SaaS) administrators, posts, and inherited user accounts.
 */
@Composable
fun ClassificationBadge(
    isExternal: Boolean,
    companyName: String = "",
    modifier: Modifier = Modifier
) {
    val bg = if (isExternal) RestrictedPurple.copy(alpha = 0.16f) else ImperialTeal.copy(alpha = 0.15f)
    val fg = if (isExternal) RestrictedPurple else ImperialTeal
    val label = if (isExternal) {
        if (companyName.isNotBlank()) "EXTERNO • ${companyName.take(18)}" else "EXTERNO / RENTA"
    } else {
        "INTERNO"
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = if (isExternal) Icons.Default.Apartment else Icons.Default.VerifiedUser,
                contentDescription = if (isExternal) "Clasificación Externo" else "Clasificación Interno",
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact visual badge clearly distinguishing whether an Administrator (or user)
 * operates under Commission ("Comisión") or Fixed Salary ("Pago Fijo").
 */
@Composable
fun AdminCompensationChip(
    compType: CompensationType,
    modifier: Modifier = Modifier
) {
    val isCommission = compType == CompensationType.PERCENTAGE
    val fg = if (isCommission) BurnishedGold else ImperialTeal
    val bg = fg.copy(alpha = 0.16f)
    val label = if (isCommission) "TIPO COMISIÓN" else "PAGO FIJO"
    val icon = if (isCommission) Icons.Default.Percent else Icons.Default.Payments

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = if (isCommission) "Tipo Comisión por Venta" else "Tipo Pago Fijo",
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Prominent status summary card for the Administrator's main panel showing
 * whether the account is configured as Comisión por Venta or Pago Fijo,
 * along with its active rate or monthly fixed salary details.
 */
@Composable
fun AdminCompensationRegimeCard(
    admin: UserEntity,
    modifier: Modifier = Modifier
) {
    val isCommission = admin.compEnum == CompensationType.PERCENTAGE
    val accent = if (isCommission) BurnishedGold else ImperialTeal
    val onAccent = panelHeaderContentColor(accent)
    val regimeTitle = if (isCommission) "Administrador Tipo Comisión" else "Administrador Pago Fijo"
    val monthlySalary = if (admin.monthlyFixedSalary > 0.0) admin.monthlyFixedSalary else (admin.dailyWage * 30.0)
    val detailLine = if (isCommission) {
        "Comisión por venta: ${"%.1f".format(admin.commissionPct)}% • Gastos operativos: ${"%.1f".format(admin.operationalExpensePct)}%"
    } else {
        buildString {
            if (admin.isBiweeklyFixedSalary && admin.biweeklyFixedSalary > 0.0) {
                append("Salario fijo quincenal: ")
                append(formatMoney(admin.biweeklyFixedSalary))
            } else if (monthlySalary > 0.0) {
                append("Salario fijo mensual: ")
                append(formatMoney(monthlySalary))
            } else {
                append("Esquema de pago salarial fijo (sin comisión por venta)")
            }
            if (admin.goalBonusAmount > 0.0) {
                append(" • Bono meta: ")
                append(formatMoney(admin.goalBonusAmount))
            }
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_compensation_regime_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.72f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.08f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCommission) Icons.Default.Percent else Icons.Default.Payments,
                    contentDescription = regimeTitle,
                    tint = onAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = regimeTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AdminCompensationChip(
                        compType = admin.compEnum,
                        modifier = Modifier.testTag("admin_compensation_regime_badge")
                    )
                }
                Text(
                    text = detailLine,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Standardized green style for all Add / Create / "Nuevo" buttons across the application.
 */
@Composable
fun createActionButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = ActionCreateGreen,
    contentColor = Color.White,
    disabledContainerColor = ActionCreateGreen.copy(alpha = 0.38f),
    disabledContentColor = Color.White.copy(alpha = 0.72f)
)



