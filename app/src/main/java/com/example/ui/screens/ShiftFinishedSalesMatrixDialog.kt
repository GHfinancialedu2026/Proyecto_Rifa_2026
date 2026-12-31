package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.DrawLastFiveSalesAverageCalculator
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone
import kotlin.random.Random

/**
 * Popup modal dialog shown automatically on the POS Sales screen whenever a shift finishes
 * (or opened on demand for the most recently finished shift of the day).
 *
 * Displays ONLY the newly finished draw with:
 * - Main header colored with the finished draw's color
 * - Booth logo, prominent date & time badge, booth name, draw name, and seller name
 * - Full-fit compact 10x10 (00–99) sales matrix optimized to show all 100 numbers at once
 * - Direct WhatsApp matrix image sharing (without the plain-text WhatsApp button)
 */
@Composable
fun ShiftFinishedSalesMatrixDialog(
    seller: UserEntity,
    booth: BoothEntity?,
    brandName: String,
    finishedDraw: DrawEntity,
    targetDateMillis: Long,
    allScopedTickets: List<TicketSaleEntity>,
    allScopedNumberRules: List<NumberRuleEntity>,
    allFinishedDrawRecords: List<FinishedDrawRecordEntity> = emptyList(),
    serverNowMillis: Long,
    timeZone: TimeZone,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val matrixSnapshotLayer = rememberGraphicsLayer()
    val palette = rememberMatrixAdaptivePalette()

    var inspectedNumber by remember(finishedDraw.id) { mutableStateOf<String?>(null) }
    var isCapturingSnapshot by remember { mutableStateOf(false) }

    // Random 2-digit verification code that must be entered to unlock closing the matrix
    // (prevents accidentally dismissing the shift-end matrix before sharing it via WhatsApp).
    val requiredCloseCode = remember(finishedDraw.id, targetDateMillis, serverNowMillis) {
        Random.nextInt(10, 100).toString()
    }
    var enteredCloseCode by remember(finishedDraw.id, targetDateMillis, serverNowMillis) {
        mutableStateOf("")
    }
    val isCloseUnlocked = enteredCloseCode.trim() == requiredCloseCode
    val isWrongFullCode = enteredCloseCode.length == 2 && !isCloseUnlocked

    val displayDate = remember(targetDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(targetDateMillis, timeZone)
    }
    val targetDayKey = remember(targetDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis, timeZone)
    }

    val sellerMatrixMap = remember(
        allScopedTickets,
        seller.id,
        finishedDraw.id,
        finishedDraw.cutoffTime,
        finishedDraw.payoutMultiplier,
        targetDateMillis,
        timeZone.id
    ) {
        SellerMatrixAggregator.aggregateForSellerAndDraw(
            tickets = allScopedTickets,
            sellerId = seller.id,
            drawId = finishedDraw.id,
            payoutMultiplier = finishedDraw.payoutMultiplier,
            targetDateMillis = targetDateMillis,
            cutoffTime = finishedDraw.cutoffTime,
            timeZone = timeZone
        )
    }
    val sharedMatrixMap = remember(sellerMatrixMap) {
        sellerMatrixMap.mapValues { (_, v) ->
            NumberMatrixCellSummary(
                number = v.number,
                totalAmount = v.totalAmount,
                totalEquivalentPrize = v.totalEquivalentPrize,
                playCount = v.playCount,
                tickets = v.tickets
            )
        }
    }
    val restrictedSet = remember(allScopedNumberRules, finishedDraw.id) {
        allScopedNumberRules
            .filter { it.drawId == finishedDraw.id && it.isRestricted }
            .map { it.number.padStart(2, '0') }
            .toSet()
    }

    val totalSoldCordobas = remember(sharedMatrixMap) { sharedMatrixMap.values.sumOf { it.totalAmount } }
    val lastFiveSalesAverage = remember(
        finishedDraw.id,
        finishedDraw.name,
        booth?.id,
        seller.id,
        targetDayKey,
        totalSoldCordobas,
        allFinishedDrawRecords,
        allScopedTickets,
        timeZone.id
    ) {
        DrawLastFiveSalesAverageCalculator.compute(
            drawId = finishedDraw.id,
            drawName = finishedDraw.name,
            boothId = booth?.id,
            sellerId = seller.id,
            targetDayKey = targetDayKey,
            currentShiftTotalSold = totalSoldCordobas,
            finishedDrawRecords = allFinishedDrawRecords,
            tickets = allScopedTickets,
            timeZone = timeZone,
            windowSize = 5
        )
    }
    val distinctNumbersSold = sharedMatrixMap.size
    val totalPlays = remember(sharedMatrixMap) { sharedMatrixMap.values.sumOf { it.playCount } }
    val maxCellPrize = remember(sharedMatrixMap) {
        sharedMatrixMap.values.maxOfOrNull { it.totalEquivalentPrize } ?: 0.0
    }
    val drawMultiplier = finishedDraw.payoutMultiplier.coerceAtLeast(1.0)

    val drawColor = Color(finishedDraw.colorHex)
    val onDrawColor = panelHeaderContentColor(drawColor)
    val isDarkDrawHeader = drawColor.luminance() < 0.45f
    val dateTimeBadgeBg = if (isDarkDrawHeader) {
        Color.Black.copy(alpha = 0.34f)
    } else {
        MidnightNavy.copy(alpha = 0.90f)
    }
    val dateTimeBadgeFg = if (isDarkDrawHeader) Color(0xFFFFF3C4) else Color.White
    val dateTimeBadgeBorder = if (isDarkDrawHeader) {
        Color(0xFFFFE082).copy(alpha = 0.85f)
    } else {
        MidnightNavyDeep
    }

    val whatsAppGreen = Color(0xFF1B8E4B)
    val boothDisplayName = booth?.name?.takeIf { it.isNotBlank() } ?: "Puesto sin asignar"

    Dialog(
        onDismissRequest = { if (isCloseUnlocked) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = isCloseUnlocked,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = palette.sheetBg,
            contentColor = palette.primaryText,
            border = BorderStroke(2.dp, drawColor),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .widthIn(max = 600.dp)
                .fillMaxHeight(0.96f)
                .testTag("shift_finished_matrix_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Live Screenshot Capture Container: records exact header + summary + 00-99 matrix presented to user
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(palette.sheetBg)
                        .drawWithContent {
                            matrixSnapshotLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(matrixSnapshotLayer)
                        }
                        .testTag("shift_finished_matrix_capture_area")
                ) {
                // Main Header Panel: finished draw color background + booth logo + standout date/time + booth, draw, seller
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(drawColor)
                        .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
                        .testTag("shift_finished_matrix_header_panel"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Booth Logo
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isDarkDrawHeader) Color.White.copy(alpha = 0.18f) else MidnightNavy.copy(alpha = 0.14f),
                            border = BorderStroke(1.5.dp, onDrawColor.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("shift_finished_matrix_booth_logo")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BoothLogoImage(
                                    logoData = booth?.customLogoUri.orEmpty(),
                                    contentDescription = "Logo del puesto $boothDisplayName",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(10.dp))
                                ) {
                                    Icon(
                                        imageVector = boothReceiptIconVector(booth?.receiptIconKey.orEmpty()),
                                        contentDescription = "Logo del puesto",
                                        tint = onDrawColor,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        // Draw Name, Booth Name, Seller Name
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ConfirmationNumber,
                                    contentDescription = null,
                                    tint = onDrawColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Sorteo: ${finishedDraw.name}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    ),
                                    color = onDrawColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("shift_finished_matrix_draw_name")
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = null,
                                    tint = onDrawColor.copy(alpha = 0.90f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Puesto: $boothDisplayName",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = onDrawColor.copy(alpha = 0.95f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("shift_finished_matrix_booth_name")
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = onDrawColor.copy(alpha = 0.88f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Vendedor: ${seller.fullName}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = onDrawColor.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("shift_finished_matrix_seller_name")
                                )
                            }
                        }

                        // Close button (locked until the 2-digit verification code matches)
                        IconButton(
                            enabled = isCloseUnlocked,
                            onClick = { if (isCloseUnlocked) onDismiss() },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("shift_finished_matrix_close_icon")
                        ) {
                            Icon(
                                imageVector = if (isCloseUnlocked) Icons.Default.Close else Icons.Default.Lock,
                                contentDescription = if (isCloseUnlocked) {
                                    "Cerrar matriz de venta"
                                } else {
                                    "Ingrese el código de 2 cifras para habilitar el cierre"
                                },
                                tint = if (isCloseUnlocked) onDrawColor else onDrawColor.copy(alpha = 0.42f)
                            )
                        }
                    }

                    // Standout Date & Time Badge
                    Surface(
                        color = dateTimeBadgeBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.2.dp, dateTimeBadgeBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp)
                            .testTag("shift_finished_matrix_datetime_badge")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = dateTimeBadgeFg,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = displayDate,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                ),
                                color = dateTimeBadgeFg,
                                maxLines = 1
                            )
                            Text(
                                text = "   •   ",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = dateTimeBadgeFg.copy(alpha = 0.75f)
                            )
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = dateTimeBadgeFg,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Hora: ${finishedDraw.cutoffTime}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                ),
                                color = dateTimeBadgeFg,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Hora del servidor de internet verificada",
                                tint = dateTimeBadgeFg,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Highlighted Key Metrics Strip: Total Sale of Draw + Last 5 Sales Average (captured in WhatsApp snapshot)
                val isLightSheet = palette.sheetBg.luminance() >= 0.45f
                val totalHighlightBorder = palette.soldCellBg
                val totalHighlightBg = if (isLightSheet) {
                    palette.soldCellBg.copy(alpha = 0.13f)
                } else {
                    palette.soldCellBg.copy(alpha = 0.24f)
                }
                val totalHighlightLabel = if (isLightSheet) palette.soldCellBg else Color(0xFF80F2E4)
                val avgHighlightBorder = BurnishedGold
                val avgHighlightBg = if (isLightSheet) {
                    BurnishedGoldContainer
                } else {
                    BurnishedGold.copy(alpha = 0.22f)
                }
                val avgHighlightLabel = if (isLightSheet) Color(0xFF8C6200) else BurnishedGoldLight

                Surface(
                    color = palette.cardBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("shift_finished_matrix_kpi_highlight_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Highlighted Card 1: Total Sale of the Draw
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = totalHighlightBg,
                                border = BorderStroke(1.8.dp, totalHighlightBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shift_finished_matrix_total_highlight")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Payments,
                                            contentDescription = null,
                                            tint = totalHighlightLabel,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "VENTA TOTAL SORTEO",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.2.sp
                                            ),
                                            color = totalHighlightLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = formatMoney(totalSoldCordobas),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 16.sp,
                                            lineHeight = 19.sp
                                        ),
                                        color = palette.primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("shift_finished_matrix_total_value")
                                    )
                                }
                            }

                            // Highlighted Card 2: Moving Average of Last 5 Sales of This Draw
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = avgHighlightBg,
                                border = BorderStroke(1.8.dp, avgHighlightBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shift_finished_matrix_avg5_highlight")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Insights,
                                            contentDescription = null,
                                            tint = avgHighlightLabel,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "PROM. ÚLT. 5 VENTAS",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.2.sp
                                            ),
                                            color = avgHighlightLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = formatMoney(lastFiveSalesAverage.averageAmount),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 16.sp,
                                                lineHeight = 19.sp
                                            ),
                                            color = palette.primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f, fill = false)
                                                .testTag("shift_finished_matrix_avg5_value")
                                        )
                                        Text(
                                            text = if (lastFiveSalesAverage.sampleCount > 0) {
                                                "(${lastFiveSalesAverage.sampleCount}/5)"
                                            } else {
                                                "(0/5)"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.5.sp
                                            ),
                                            color = avgHighlightLabel,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Compact Secondary Row: Numbers / Plays + Legend Dots
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "NÚM: $distinctNumbersSold/100 • $totalPlays jug. (${drawMultiplier.toInt()}x)",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactLegendDot(color = palette.soldCellBg, label = "Vend.", textColor = palette.primaryText)
                                CompactLegendDot(color = palette.soldPeakCellBg, label = "Top", textColor = palette.primaryText)
                                CompactLegendDot(color = RestrictedPurple, label = "Rest.", textColor = palette.secondaryText)
                            }
                        }
                    }
                }
                HorizontalDivider(color = palette.unsoldBorder)

                // Optional Compact Inspected Number Detail Strip
                inspectedNumber?.let { num ->
                    val cell = sharedMatrixMap[num]
                    Surface(
                        color = palette.cardBg,
                        border = BorderStroke(1.dp, ImperialTeal),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (cell != null) {
                                    "#$num${if (num in restrictedSet) " (Rest.)" else ""}: ${formatMoney(cell.totalAmount)} • ${cell.playCount} jug. • Premio: ${formatMoney(cell.totalEquivalentPrize)}"
                                } else {
                                    "#$num${if (num in restrictedSet) " (Rest.)" else ""}: Sin ventas en este turno"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { inspectedNumber = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar detalle del número",
                                    tint = palette.secondaryText,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Optimized Full-Fit 10x10 Matrix Area (all 00–99 visible without scrolling on phones)
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    val rowSpacing = 2.dp
                    val framePadding = 3.dp
                    val computedCellHeight = (maxHeight - framePadding * 2 - rowSpacing * 9) / 10f
                    val needsScroll = computedCellHeight < 27.dp
                    val effectiveCellHeight: Dp = if (needsScroll) {
                        33.dp
                    } else {
                        computedCellHeight.coerceAtMost(50.dp)
                    }

                    val gridContainerModifier = if (needsScroll) {
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxSize()
                    }

                    Box(
                        modifier = gridContainerModifier,
                        contentAlignment = Alignment.Center
                    ) {
                        CompactFullFitNumberMatrixGrid(
                            matrixMap = sharedMatrixMap,
                            restrictedSet = restrictedSet,
                            inspectedNumber = inspectedNumber,
                            maxCellPrize = maxCellPrize,
                            palette = palette,
                            cellHeight = effectiveCellHeight,
                            rowSpacing = rowSpacing,
                            framePadding = framePadding,
                            cellTestTagPrefix = "shift_finished_matrix_cell_",
                            gridTestTag = "shift_finished_matrix_grid_00_99",
                            onCellClick = { num ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                inspectedNumber = if (inspectedNumber == num) null else num
                            }
                        )
                    }
                }
                } // End Live Screenshot Capture Container

                // 2-Digit Close Confirmation Guard (placed outside the screenshot capture container so WhatsApp image stays clean)
                HorizontalDivider(color = palette.unsoldBorder)
                Surface(
                    color = when {
                        isCloseUnlocked -> RiskGreenContainer.copy(alpha = 0.55f)
                        isWrongFullCode -> RiskRedContainer.copy(alpha = 0.55f)
                        else -> palette.cardBg
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shift_finished_matrix_close_guard_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isCloseUnlocked) Icons.Default.LockOpen else Icons.Default.Lock,
                            contentDescription = null,
                            tint = when {
                                isCloseUnlocked -> RiskGreen
                                isWrongFullCode -> RiskRed
                                else -> RiskAmber
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Código para cerrar:",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = palette.primaryText,
                                    maxLines = 1
                                )
                                Surface(
                                    color = MidnightNavy,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.2.dp, BurnishedGold),
                                    modifier = Modifier.testTag("shift_finished_matrix_close_code_badge")
                                ) {
                                    Text(
                                        text = requiredCloseCode,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp
                                        ),
                                        color = BurnishedGoldLight,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    isCloseUnlocked -> "Código verificado • Ya puede cerrar la matriz"
                                    isWrongFullCode -> "Código incorrecto • Ingrese $requiredCloseCode para cerrar"
                                    else -> "Envíe por WhatsApp e ingrese las 2 cifras para cerrar"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = when {
                                    isCloseUnlocked -> RiskGreen
                                    isWrongFullCode -> RiskRed
                                    else -> palette.secondaryText
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedTextField(
                            value = enteredCloseCode,
                            onValueChange = { raw ->
                                enteredCloseCode = raw.filter { it.isDigit() }.take(2)
                            },
                            placeholder = {
                                Text(
                                    text = "00",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            textStyle = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            ),
                            isError = isWrongFullCode,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(78.dp)
                                .testTag("shift_finished_matrix_close_code_input")
                        )
                    }
                }

                // Bottom Single-Row Action Bar: Live Screenshot WhatsApp Share + Code-Protected Close
                HorizontalDivider(color = palette.unsoldBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.cardBg)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        enabled = !isCapturingSnapshot,
                        onClick = {
                            if (isCapturingSnapshot) return@Button
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isCapturingSnapshot = true
                            coroutineScope.launch {
                                try {
                                    val capturedBitmap = runCatching {
                                        matrixSnapshotLayer.toImageBitmap().asAndroidBitmap()
                                    }.getOrNull()

                                    val shareResult = if (capturedBitmap != null && capturedBitmap.width > 0 && capturedBitmap.height > 0) {
                                        val savedUriResult = withContext(Dispatchers.IO) {
                                            ShiftMatrixShareHelper.saveMatrixSnapshotToUri(
                                                context = context,
                                                snapshotBitmap = capturedBitmap,
                                                draw = finishedDraw,
                                                displayDate = displayDate
                                            )
                                        }
                                        savedUriResult.mapCatching { uri ->
                                            ShiftMatrixShareHelper.shareMatrixSnapshotUriViaWhatsApp(
                                                context = context,
                                                uri = uri,
                                                draw = finishedDraw
                                            ).getOrThrow()
                                        }
                                    } else {
                                        ShiftMatrixShareHelper.shareMatrixImageViaWhatsApp(
                                            context = context,
                                            brandName = brandName,
                                            draw = finishedDraw,
                                            displayDate = displayDate,
                                            booth = booth,
                                            seller = seller,
                                            matrixMap = sharedMatrixMap,
                                            restrictedSet = restrictedSet,
                                            generatedAtMillis = serverNowMillis,
                                            timeZone = timeZone,
                                            lastFiveAverageAmount = lastFiveSalesAverage.averageAmount,
                                            lastFiveSampleCount = lastFiveSalesAverage.sampleCount
                                        )
                                    }
                                    shareResult.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "No se pudo enviar la captura de la matriz por WhatsApp.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } finally {
                                    isCapturingSnapshot = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = whatsAppGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("shift_finished_share_whatsapp_image_btn")
                    ) {
                        if (isCapturingSnapshot) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Enviar captura de matriz por WhatsApp",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isCapturingSnapshot) "Capturando..." else "Compartir por WhatsApp",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        enabled = isCloseUnlocked,
                        onClick = { if (isCloseUnlocked) onDismiss() },
                        border = BorderStroke(
                            width = if (isCloseUnlocked) 1.5.dp else 1.dp,
                            color = if (isCloseUnlocked) RiskGreen else palette.unsoldBorder
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("shift_finished_matrix_close_btn")
                    ) {
                        Icon(
                            imageVector = if (isCloseUnlocked) Icons.Default.Check else Icons.Default.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Cerrar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactLegendDot(
    color: Color,
    label: String,
    textColor: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * Full-fit responsive 10x10 (00–99) grid optimized so all 100 numbers fit cleanly on screen
 * simultaneously without clipping text or requiring vertical scroll on standard phones.
 */
@Composable
private fun CompactFullFitNumberMatrixGrid(
    matrixMap: Map<String, NumberMatrixCellSummary>,
    restrictedSet: Set<String>,
    inspectedNumber: String?,
    maxCellPrize: Double,
    palette: MatrixAdaptivePalette,
    cellHeight: Dp,
    rowSpacing: Dp,
    framePadding: Dp,
    cellTestTagPrefix: String,
    gridTestTag: String,
    onCellClick: (String) -> Unit
) {
    val compactTypography = cellHeight < 35.dp
    val numFontSize = if (compactTypography) 9.5.sp else 10.5.sp
    val colSpacing = 1.5.dp

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = palette.frameBg,
        border = BorderStroke(1.dp, palette.unsoldBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(gridTestTag)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(framePadding)
        ) {
            val cellWidthDp = ((maxWidth.value - colSpacing.value * 9f) / 10f).coerceAtLeast(24f)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(rowSpacing)
            ) {
                for (rowIdx in 0 until 10) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(colSpacing)
                    ) {
                        for (colIdx in 0 until 10) {
                            val numKey = (rowIdx * 10 + colIdx).toString().padStart(2, '0')
                            val summary = matrixMap[numKey]
                            val soldPrizeAmt = summary?.totalEquivalentPrize ?: 0.0
                            val isSold = soldPrizeAmt > 0.0
                            val isRestricted = numKey in restrictedSet
                            val isInspected = inspectedNumber == numKey
                            val style = defaultNumberMatrixCellStyle(
                                palette = palette,
                                summary = summary,
                                maxCellPrize = maxCellPrize,
                                isRestricted = isRestricted,
                                isInspected = isInspected
                            )
                            val prizeText = if (isSold) {
                                NumberMatrixAggregator.formatFullPrize(soldPrizeAmt)
                            } else "-"
                            val prizeFontSizeSp = if (isSold) {
                                NumberMatrixAggregator.computeFullPrizeFontSizeSp(
                                    charCount = prizeText.length,
                                    cellWidthDp = cellWidthDp,
                                    cellHeightDp = cellHeight.value
                                )
                            } else 7.8f

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(cellHeight)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(style.backgroundColor)
                                    .clickable { onCellClick(numKey) }
                                    .testTag("$cellTestTagPrefix$numKey"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color.Transparent,
                                    border = BorderStroke(
                                        width = style.borderWidthDp.dp,
                                        color = style.borderColor
                                    )
                                ) {}

                                if (isRestricted) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(1.5.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (isSold) Color.White else RestrictedPurple),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSold) {
                                            Box(
                                                modifier = Modifier
                                                    .size(3.dp)
                                                    .clip(CircleShape)
                                                    .background(RestrictedPurple)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 0.5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = numKey,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = if (isSold) FontWeight.ExtraBold else FontWeight.Medium,
                                            fontSize = numFontSize,
                                            lineHeight = numFontSize,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        color = style.numberTextColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = prizeText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.SansSerif,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = if (isSold) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = prizeFontSizeSp.sp,
                                            lineHeight = (prizeFontSizeSp + 0.8f).sp,
                                            letterSpacing = if (prizeText.length >= 5) (-0.3).sp else (-0.1).sp,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                                        ),
                                        color = style.amountTextColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Visible
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
