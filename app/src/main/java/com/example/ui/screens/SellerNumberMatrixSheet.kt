package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.ui.components.MatrixLegendItem
import com.example.ui.components.NumberMatrixAggregator
import com.example.ui.components.NumberMatrixCellSummary
import com.example.ui.components.NumberMatrixDateSearchBar
import com.example.ui.components.NumberMatrixGrid00To99
import com.example.ui.components.NumberMatrixKpiRow
import com.example.ui.components.NumberMatrixModeAndLegendRow
import com.example.ui.components.NumberMatrixSoldList
import com.example.ui.components.formatMoney
import com.example.ui.components.formatTimestampEs
import com.example.ui.components.rememberMatrixAdaptivePalette
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DoubleSwipeUpState(
    val swipeCount: Int = 0,
    val triggered: Boolean = false
)

/**
 * Deterministic rapid multi-swipe-up tracker.
 * Requires [requiredSwipes] (default 3) rapid consecutive upward swipes where each gap is <= [windowMs]
 * and all [requiredSwipes] complete within [totalSequenceWindowMs] to open the seller's personal 00-99 matrix.
 */
class DoubleSwipeUpTracker(
    private val requiredSwipes: Int = 3,
    private val windowMs: Long = 650L,
    private val totalSequenceWindowMs: Long = 1500L,
    private val debounceMs: Long = 70L
) {
    private val recentSwipeTimestamps = ArrayDeque<Long>()

    fun registerSwipeUp(nowMs: Long): DoubleSwipeUpState {
        if (recentSwipeTimestamps.isNotEmpty() && nowMs - recentSwipeTimestamps.last() < debounceMs) {
            return DoubleSwipeUpState(swipeCount = recentSwipeTimestamps.size, triggered = false)
        }
        if (recentSwipeTimestamps.isNotEmpty() && (nowMs - recentSwipeTimestamps.last()) > windowMs) {
            recentSwipeTimestamps.clear()
        }
        recentSwipeTimestamps.addLast(nowMs)
        while (recentSwipeTimestamps.isNotEmpty() && (nowMs - recentSwipeTimestamps.first()) > totalSequenceWindowMs) {
            recentSwipeTimestamps.removeFirst()
        }
        val targetCount = requiredSwipes.coerceAtLeast(1)
        return if (recentSwipeTimestamps.size >= targetCount) {
            recentSwipeTimestamps.clear()
            DoubleSwipeUpState(swipeCount = 0, triggered = true)
        } else {
            DoubleSwipeUpState(swipeCount = recentSwipeTimestamps.size, triggered = false)
        }
    }

    fun reset() {
        recentSwipeTimestamps.clear()
    }
}

data class SellerNumberCellSummary(
    val number: String,
    val totalAmount: Double,
    val totalEquivalentPrize: Double,
    val playCount: Int,
    val tickets: List<TicketSaleEntity>
)

/**
 * Strictly isolated aggregator computing a seller's OWN valid numbers (00-99) for a specific draw,
 * date (current date or user search date), and draw cutoff hour.
 * Calculates total equivalent prize sold per number = sum(soldAmount) * draw.payoutMultiplier.
 * Never includes voided tickets or tickets from any other seller/booth or date.
 */
object SellerMatrixAggregator {
    fun aggregateForSellerAndDraw(
        tickets: List<TicketSaleEntity>,
        sellerId: String,
        drawId: String,
        payoutMultiplier: Double = 80.0,
        targetDateMillis: Long? = null,
        cutoffTime: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<String, SellerNumberCellSummary> {
        val safeMult = payoutMultiplier.coerceAtLeast(1.0)
        val targetDateKey = targetDateMillis?.let { DailyDrawRegistryBuilder.dayKeyOf(it, timeZone) }
        val cutoffMillis = if (targetDateMillis != null) {
            NumberMatrixAggregator.cutoffMillisForDate(targetDateMillis, cutoffTime, timeZone)
        } else {
            null
        }
        val personalValid = tickets.filter { t ->
            if (t.sellerId != sellerId) return@filter false
            if (targetDateKey != null) {
                NumberMatrixAggregator.matchesDrawDateAndCutoff(
                    ticket = t,
                    drawId = drawId,
                    targetDateKey = targetDateKey,
                    cutoffMillis = cutoffMillis,
                    timeZone = timeZone
                )
            } else {
                t.drawId == drawId && !t.isVoided
            }
        }
        return personalValid
            .groupBy { it.number.padStart(2, '0') }
            .mapValues { (num, lines) ->
                val soldTotal = lines.sumOf { it.amount }
                SellerNumberCellSummary(
                    number = num,
                    totalAmount = soldTotal,
                    totalEquivalentPrize = soldTotal * safeMult,
                    playCount = lines.size,
                    tickets = lines.sortedByDescending { it.createdAt }
                )
            }
    }
}

/**
 * Tactile bottom swipe-up handle pinned cleanly on the Seller POS screen.
 * Swiping upward 3 times rapidly opens the seller's personal 00-99 matrix by draw.
 */
@Composable
fun SellerMatrixSwipeBar(
    swipeCount: Int,
    onSwipeUpDetected: () -> Unit,
    onDirectOpenClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 28.dp.toPx() }
    val isInProgress = swipeCount in 1..2
    val bgColor by animateColorAsState(
        targetValue = if (isInProgress) ImperialTeal.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "matrix_swipe_bar_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isInProgress) ImperialTeal else MaterialTheme.colorScheme.outlineVariant,
        label = "matrix_swipe_bar_border"
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .pointerInput(Unit) {
                var accumulatedUpPx = 0f
                var firedThisGesture = false
                detectVerticalDragGestures(
                    onDragStart = {
                        accumulatedUpPx = 0f
                        firedThisGesture = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0f && !firedThisGesture) {
                            accumulatedUpPx += -dragAmount
                            if (accumulatedUpPx >= swipeThresholdPx) {
                                firedThisGesture = true
                                onSwipeUpDetected()
                            }
                        }
                    },
                    onDragEnd = {
                        accumulatedUpPx = 0f
                        firedThisGesture = false
                    },
                    onDragCancel = {
                        accumulatedUpPx = 0f
                        firedThisGesture = false
                    }
                )
            }
            .testTag("seller_matrix_swipe_bar"),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (isInProgress) ImperialTeal else ImperialTeal.copy(alpha = 0.14f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardDoubleArrowUp,
                        contentDescription = "Deslizar hacia arriba tres veces rápido",
                        tint = if (isInProgress) Color.White else ImperialTeal,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isInProgress) {
                            "Desliza ↑ rápido ($swipeCount/3)"
                        } else {
                            "Desliza ↑↑↑ 3 veces rápido: Mi Matriz 00–99"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isInProgress) ImperialTeal else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Premio vendido por número en cada sorteo (C$)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDirectOpenClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("seller_matrix_open_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.GridView,
                    contentDescription = "Abrir mi matriz de numeración 00-99",
                    tint = ImperialTeal
                )
            }
        }
    }
}

/**
 * Full-detail 00-99 Personal Seller Number Matrix Modal Bottom Sheet filtered by Draw.
 * Strictly isolated to the current seller's own sales (zero global/administrative data exposure).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SellerNumberMatrixSheet(
    seller: UserEntity,
    draws: List<DrawEntity>,
    initialDrawId: String,
    allScopedTickets: List<TicketSaleEntity>,
    allScopedNumberRules: List<NumberRuleEntity>,
    serverNowMillis: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current

    val sortedDraws = remember(draws) {
        RestrictedNumberValidator.sortDrawsByCutoffAscending(draws)
    }
    val todayStartMillis = remember(serverNowMillis / 60_000L, timeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, timeZone)
    }
    var selectedDateMillis by remember(seller.id) {
        mutableLongStateOf(todayStartMillis)
    }
    val selectedDateDisplay = remember(selectedDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(selectedDateMillis, timeZone)
    }

    var selectedDrawId by remember(initialDrawId, sortedDraws) {
        mutableStateOf(
            when {
                sortedDraws.any { it.id == initialDrawId } -> initialDrawId
                else -> RestrictedNumberValidator.selectNearestClosingActiveDraw(
                    sortedDraws,
                    serverNowMillis,
                    timeZone
                )?.id ?: sortedDraws.firstOrNull()?.id.orEmpty()
            }
        )
    }
    var onlySoldNumbers by remember { mutableStateOf(false) }
    var inspectedNumber by remember(selectedDrawId, selectedDateMillis) { mutableStateOf<String?>(null) }

    val selectedDraw = sortedDraws.firstOrNull { it.id == selectedDrawId }
    val drawMultiplier = selectedDraw?.payoutMultiplier ?: 80.0
    val matrixMap = remember(
        allScopedTickets,
        seller.id,
        selectedDrawId,
        selectedDraw?.cutoffTime,
        drawMultiplier,
        selectedDateMillis,
        timeZone.id
    ) {
        if (selectedDrawId.isBlank()) emptyMap()
        else SellerMatrixAggregator.aggregateForSellerAndDraw(
            tickets = allScopedTickets,
            sellerId = seller.id,
            drawId = selectedDrawId,
            payoutMultiplier = drawMultiplier,
            targetDateMillis = selectedDateMillis,
            cutoffTime = selectedDraw?.cutoffTime,
            timeZone = timeZone
        )
    }
    val sharedMatrixMap = remember(matrixMap) {
        matrixMap.mapValues { (_, v) ->
            NumberMatrixCellSummary(
                number = v.number,
                totalAmount = v.totalAmount,
                totalEquivalentPrize = v.totalEquivalentPrize,
                playCount = v.playCount,
                tickets = v.tickets
            )
        }
    }
    val restrictedSet = remember(allScopedNumberRules, selectedDrawId) {
        allScopedNumberRules
            .filter { it.drawId == selectedDrawId && it.isRestricted }
            .map { it.number.padStart(2, '0') }
            .toSet()
    }

    val totalSoldCordobas = remember(matrixMap) { matrixMap.values.sumOf { it.totalAmount } }
    val distinctNumbersSold = matrixMap.size
    val totalPlays = remember(matrixMap) { matrixMap.values.sumOf { it.playCount } }
    val maxCellPrize = remember(matrixMap) { matrixMap.values.maxOfOrNull { it.totalEquivalentPrize } ?: 0.0 }

    val palette = rememberMatrixAdaptivePalette()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.sheetBg,
        contentColor = palette.primaryText,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp, bottom = 2.dp)
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(palette.unsoldNumText.copy(alpha = 0.55f))
            )
        },
        modifier = Modifier.testTag("seller_matrix_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 6.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Compact Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mi Matriz de Numeración (00–99)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Premio vendido (${drawMultiplier.toInt()}x) • ${seller.fullName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp).testTag("seller_matrix_close_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cerrar matriz de numeración",
                        tint = palette.primaryText
                    )
                }
            }

            // Draw Selector Chips
            if (sortedDraws.isEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = palette.unsoldCellBg,
                    border = BorderStroke(1.dp, palette.unsoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No hay sorteos asignados a tu puesto actualmente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.secondaryText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sortedDraws, key = { it.id }) { draw ->
                        val drawColor = Color(draw.colorHex)
                        val isSelected = draw.id == selectedDrawId
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedDrawId = draw.id
                                inspectedNumber = null
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(drawColor)
                                )
                            },
                            label = {
                                Text(
                                    text = "${draw.name} (${draw.cutoffTime})",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = palette.unsoldCellBg,
                                labelColor = palette.primaryText,
                                selectedContainerColor = palette.chipSelectedBg,
                                selectedLabelColor = palette.chipSelectedText
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = palette.unsoldBorder,
                                selectedBorderColor = palette.chipSelectedBg
                            ),
                            modifier = Modifier
                                .height(30.dp)
                                .testTag("seller_matrix_draw_${draw.id}")
                        )
                    }
                }
            }

            // Date & Specific Draw Cutoff Filter Bar with Consultation Clock inline beside "Ayer"
            NumberMatrixDateSearchBar(
                selectedDateMillis = selectedDateMillis,
                todayStartMillis = todayStartMillis,
                selectedDraw = selectedDraw,
                timeZone = timeZone,
                palette = palette,
                onDateSelected = { newDateMs ->
                    selectedDateMillis = newDateMs
                    inspectedNumber = null
                },
                testTagPrefix = "seller_matrix",
                consultedAtMillis = serverNowMillis,
                compactConsultedTimeInline = true
            )

            // Compact Personal Draw KPIs
            NumberMatrixKpiRow(
                totalSold = totalSoldCordobas,
                totalPlays = totalPlays,
                multiplierSubtitle = "Premio ${drawMultiplier.toInt()}x",
                maxCellPrize = maxCellPrize,
                distinctNumbersSold = distinctNumbersSold,
                palette = palette,
                compact = true
            )

            // Compact Filter Mode + Balanced Dark/Light Legend
            NumberMatrixModeAndLegendRow(
                onlySoldNumbers = onlySoldNumbers,
                distinctNumbersSold = distinctNumbersSold,
                onToggleOnlySold = { onlySoldNumbers = it },
                palette = palette,
                legendItems = listOf(
                    MatrixLegendItem(palette.soldCellBg, "Vendido"),
                    MatrixLegendItem(palette.soldPeakCellBg, "Top"),
                    MatrixLegendItem(RestrictedPurple, "Rest.", isBold = false)
                ),
                filterAllTestTag = "seller_matrix_filter_all",
                filterSoldTestTag = "seller_matrix_filter_sold",
                compact = true
            )

            // Tapped Number Breakdown Card
            val activeNum = inspectedNumber
            if (activeNum != null) {
                val cell = matrixMap[activeNum]
                val isRestricted = activeNum in restrictedSet
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = palette.cardBg,
                    border = BorderStroke(1.5.dp, if (cell != null) palette.soldCellBg else palette.unsoldBorder),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().testTag("seller_matrix_detail_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = if (cell != null) palette.soldCellBg else palette.frameBg,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "#$activeNum",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (cell != null) palette.soldNumText else palette.primaryText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                if (isRestricted) {
                                    Surface(color = RestrictedPurple, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = "RESTRINGIDO",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Premio: ${formatMoney(cell?.totalEquivalentPrize ?: 0.0)}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (cell != null) palette.soldCellBg else palette.secondaryText
                                )
                                if (cell != null) {
                                    Text(
                                        text = "Venta ${formatMoney(cell.totalAmount)} × ${drawMultiplier.toInt()}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.secondaryText
                                    )
                                }
                            }
                        }
                        if (cell == null) {
                            Text(
                                text = "Sin ventas del número #$activeNum en ${selectedDraw?.name ?: "este sorteo"} el $selectedDateDisplay.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.secondaryText
                            )
                        } else {
                            Text(
                                text = "${cell.playCount} jugada(s) registradas por ti en ${selectedDraw?.name ?: "este sorteo"} ($selectedDateDisplay):",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText
                            )
                            cell.tickets.take(6).forEach { ticket ->
                                val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
                                    this.timeZone = timeZone
                                }.format(Date(ticket.createdAt))
                                val linePrize = ticket.amount * drawMultiplier
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Folio ${ticket.ticketFolioUuid.take(8).uppercase()} • $timeStr • Venta ${formatMoney(ticket.amount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.primaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatMoney(linePrize),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = palette.soldCellBg
                                    )
                                }
                            }
                            if (cell.tickets.size > 6) {
                                Text(
                                    text = "+ ${cell.tickets.size - 6} jugadas adicionales • Última: ${formatTimestampEs(cell.tickets.first().createdAt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText
                                )
                            }
                        }
                    }
                }
            }

            // Matrix Content: Full 10x10 Adaptive Dark/Light Grid OR Compact Sold-Only List
            if (!onlySoldNumbers) {
                NumberMatrixGrid00To99(
                    matrixMap = sharedMatrixMap,
                    restrictedSet = restrictedSet,
                    inspectedNumber = inspectedNumber,
                    maxCellPrize = maxCellPrize,
                    palette = palette,
                    cellTestTagPrefix = "seller_matrix_cell_",
                    gridTestTag = "seller_matrix_grid_00_99",
                    cellHeightDp = 33f,
                    gridPaddingDp = 3f,
                    rowSpacingDp = 2f,
                    colSpacingDp = 1.5f,
                    onCellClick = { numKey ->
                        inspectedNumber = if (inspectedNumber == numKey) null else numKey
                    }
                )
            } else {
                NumberMatrixSoldList(
                    matrixMap = sharedMatrixMap,
                    restrictedSet = restrictedSet,
                    inspectedNumber = inspectedNumber,
                    maxCellPrize = maxCellPrize,
                    prizeMultiplierLabel = "Premio (${drawMultiplier.toInt()}x)",
                    emptyMessage = "No tienes números vendidos en ${selectedDraw?.name ?: "este sorteo"} el $selectedDateDisplay.",
                    palette = palette,
                    rowTestTagPrefix = "seller_matrix_sold_row_",
                    onRowClick = { numKey ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        inspectedNumber = numKey
                    }
                )
            }
        }
    }
}
