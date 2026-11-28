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
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BoothReceiptIcon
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

@Composable
fun StatMetricCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = if (isExternal) "${role.labelEs} • SaaS Ext" else role.labelEs,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        action?.invoke()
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

fun formatMoney(amount: Double): String = "C$ ${"%,.2f".format(amount)}"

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

