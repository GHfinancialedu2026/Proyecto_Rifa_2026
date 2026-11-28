package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DrawEntity
import com.example.data.local.TicketSaleEntity
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.ui.theme.*
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class NumberMatrixCellSummary(
    val number: String,
    val totalAmount: Double,
    val totalEquivalentPrize: Double,
    val playCount: Int,
    val tickets: List<TicketSaleEntity>
)

data class NumberMatrixBoothBreakdown(
    val boothId: String,
    val boothName: String,
    val totalAmount: Double,
    val totalEquivalentPrize: Double,
    val playCount: Int
)

/**
 * Shared 00-99 matrix aggregation engine used across Seller, Risk, and Macro matrices.
 * System-wide functional rule:
 * - Every matrix displays data strictly for the selected draw AND the current date (default)
 *   or user-selected search date, honoring the draw's specific date and cutoff hour.
 * - Owner and Management general/macro matrices sum movement across all booths for that
 *   specific draw, date, and cutoff time.
 * - Always excludes voided tickets, normalizes numbers to 2 digits (00-99), and computes
 *   total equivalent prize per number = sum(soldAmount * draw.payoutMultiplier).
 */
object NumberMatrixAggregator {

    fun cutoffMillisForDate(
        targetDateMillis: Long,
        cutoffTime: String?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long? {
        if (cutoffTime.isNullOrBlank()) return null
        val hm = RestrictedNumberValidator.parseCutoffHourMinute(cutoffTime) ?: return null
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = targetDateMillis
            set(Calendar.HOUR_OF_DAY, hm.first)
            set(Calendar.MINUTE, hm.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun matchesDrawDateAndCutoff(
        ticket: TicketSaleEntity,
        drawId: String,
        targetDateKey: String,
        cutoffMillis: Long?,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (ticket.isVoided) return false
        if (ticket.drawId != drawId) return false
        val ticketDayKey = DailyDrawRegistryBuilder.dayKeyOf(ticket.createdAt, timeZone)
        if (ticketDayKey != targetDateKey) return false
        if (cutoffMillis != null && ticket.createdAt > cutoffMillis) return false
        return true
    }

    fun aggregateForDrawOnDate(
        tickets: List<TicketSaleEntity>,
        draw: DrawEntity,
        targetDateMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<String, NumberMatrixCellSummary> {
        val safeMult = draw.payoutMultiplier.coerceAtLeast(1.0)
        val targetDateKey = DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis, timeZone)
        val cutoffMillis = cutoffMillisForDate(targetDateMillis, draw.cutoffTime, timeZone)
        return tickets
            .filter { t ->
                matchesDrawDateAndCutoff(
                    ticket = t,
                    drawId = draw.id,
                    targetDateKey = targetDateKey,
                    cutoffMillis = cutoffMillis,
                    timeZone = timeZone
                )
            }
            .groupBy { it.number.padStart(2, '0') }
            .mapValues { (num, lines) ->
                val soldTotal = lines.sumOf { it.amount }
                NumberMatrixCellSummary(
                    number = num,
                    totalAmount = soldTotal,
                    totalEquivalentPrize = soldTotal * safeMult,
                    playCount = lines.size,
                    tickets = lines.sortedByDescending { it.createdAt }
                )
            }
    }

    fun aggregateForDraw(
        tickets: List<TicketSaleEntity>,
        drawId: String,
        payoutMultiplier: Double = 80.0,
        targetDateMillis: Long? = null,
        cutoffTime: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<String, NumberMatrixCellSummary> {
        val safeMult = payoutMultiplier.coerceAtLeast(1.0)
        val targetDateKey = targetDateMillis?.let { DailyDrawRegistryBuilder.dayKeyOf(it, timeZone) }
        val cutoffMillis = if (targetDateMillis != null) {
            cutoffMillisForDate(targetDateMillis, cutoffTime, timeZone)
        } else {
            null
        }
        return tickets
            .filter { t ->
                if (targetDateKey != null) {
                    matchesDrawDateAndCutoff(
                        ticket = t,
                        drawId = drawId,
                        targetDateKey = targetDateKey,
                        cutoffMillis = cutoffMillis,
                        timeZone = timeZone
                    )
                } else {
                    !t.isVoided && t.drawId == drawId
                }
            }
            .groupBy { it.number.padStart(2, '0') }
            .mapValues { (num, lines) ->
                val soldTotal = lines.sumOf { it.amount }
                NumberMatrixCellSummary(
                    number = num,
                    totalAmount = soldTotal,
                    totalEquivalentPrize = soldTotal * safeMult,
                    playCount = lines.size,
                    tickets = lines.sortedByDescending { it.createdAt }
                )
            }
    }

    fun aggregateAcrossDraws(
        tickets: List<TicketSaleEntity>,
        drawsById: Map<String, DrawEntity>,
        drawIdFilter: String? = null,
        targetDateMillis: Long? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Map<String, NumberMatrixCellSummary> {
        val targetDateKey = targetDateMillis?.let { DailyDrawRegistryBuilder.dayKeyOf(it, timeZone) }
        val filtered = tickets.filter { t ->
            if (t.isVoided) return@filter false
            if (!drawIdFilter.isNullOrBlank() && t.drawId != drawIdFilter) return@filter false
            if (targetDateKey != null && targetDateMillis != null) {
                val drawCutoff = drawsById[t.drawId]?.cutoffTime
                val cutoffMs = cutoffMillisForDate(targetDateMillis, drawCutoff, timeZone)
                matchesDrawDateAndCutoff(t, t.drawId, targetDateKey, cutoffMs, timeZone)
            } else {
                true
            }
        }
        return filtered
            .groupBy { it.number.padStart(2, '0') }
            .mapValues { (num, lines) ->
                val soldTotal = lines.sumOf { it.amount }
                val equivalentPrizeTotal = lines.sumOf { t ->
                    val mult = (drawsById[t.drawId]?.payoutMultiplier ?: 80.0).coerceAtLeast(1.0)
                    t.amount * mult
                }
                NumberMatrixCellSummary(
                    number = num,
                    totalAmount = soldTotal,
                    totalEquivalentPrize = equivalentPrizeTotal,
                    playCount = lines.size,
                    tickets = lines.sortedByDescending { it.createdAt }
                )
            }
    }

    fun summarizeByBooth(
        tickets: List<TicketSaleEntity>,
        boothNamesById: Map<String, String>,
        payoutMultiplier: Double
    ): List<NumberMatrixBoothBreakdown> {
        val safeMult = payoutMultiplier.coerceAtLeast(1.0)
        return tickets
            .groupBy { it.boothId }
            .map { (boothId, lines) ->
                val totalSold = lines.sumOf { it.amount }
                NumberMatrixBoothBreakdown(
                    boothId = boothId,
                    boothName = boothNamesById[boothId]
                        ?: lines.firstOrNull()?.boothCode?.takeIf { it.isNotBlank() }
                        ?: "Puesto",
                    totalAmount = totalSold,
                    totalEquivalentPrize = totalSold * safeMult,
                    playCount = lines.size
                )
            }
            .sortedByDescending { it.totalAmount }
    }

    fun distinctActiveBoothCount(matrixMap: Map<String, NumberMatrixCellSummary>): Int {
        return matrixMap.values
            .asSequence()
            .flatMap { it.tickets.asSequence() }
            .map { it.boothId }
            .filter { it.isNotBlank() }
            .distinct()
            .count()
    }

    fun localDayStartToUtcPickerMillis(
        localDayStartMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val localCal = Calendar.getInstance(timeZone).apply { timeInMillis = localDayStartMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun utcPickerMillisToLocalDayStart(
        utcMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
        return Calendar.getInstance(timeZone).apply {
            clear()
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun formatCompactPrize(prizeAmount: Double): String = when {
        prizeAmount >= 1_000_000.0 -> "${"%.1f".format(Locale.US, prizeAmount / 1_000_000.0).removeSuffix(".0")}M"
        prizeAmount >= 1_000.0 -> "${"%.1f".format(Locale.US, prizeAmount / 1_000.0).removeSuffix(".0")}k"
        else -> prizeAmount.toInt().toString()
    }
}

/**
 * Reusable system-wide Date & Specific Draw Cutoff Search Bar for every 00-99 Matrix.
 * Defaults to the current authoritative date and lets the user switch to Yesterday or pick any date.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumberMatrixDateSearchBar(
    selectedDateMillis: Long,
    todayStartMillis: Long,
    selectedDraw: DrawEntity?,
    timeZone: TimeZone,
    palette: MatrixAdaptivePalette,
    onDateSelected: (Long) -> Unit,
    testTagPrefix: String,
    macroBoothSummary: String? = null,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val selectedDayKey = remember(selectedDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(selectedDateMillis, timeZone)
    }
    val todayDayKey = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(todayStartMillis, timeZone)
    }
    val yesterdayStartMillis = remember(todayStartMillis, timeZone.id) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStartMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
    }
    val yesterdayDayKey = remember(yesterdayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(yesterdayStartMillis, timeZone)
    }
    val displayDate = remember(selectedDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(selectedDateMillis, timeZone)
    }
    val isToday = selectedDayKey == todayDayKey
    val isYesterday = selectedDayKey == yesterdayDayKey

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = palette.cardBg,
        border = BorderStroke(1.dp, palette.unsoldBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_date_search_bar")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Fecha consultada en matriz",
                            tint = palette.soldCellBg,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isToday) "Fecha: $displayDate (Hoy)" else "Fecha búsqueda: $displayDate",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("${testTagPrefix}_active_date_label")
                        )
                    }
                    if (selectedDraw != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Hora del sorteo",
                                tint = palette.secondaryText,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Sorteo: ${selectedDraw.name} • Hora cierre: ${selectedDraw.cutoffTime}",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = { showDatePicker = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("${testTagPrefix}_pick_date_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = "Buscar otra fecha",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Buscar fecha", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isToday,
                    onClick = { onDateSelected(todayStartMillis) },
                    label = { Text("Hoy", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.unsoldCellBg,
                        labelColor = palette.primaryText,
                        selectedContainerColor = palette.chipSelectedBg,
                        selectedLabelColor = palette.chipSelectedText
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isToday,
                        borderColor = palette.unsoldBorder,
                        selectedBorderColor = palette.chipSelectedBg
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_date_today_chip")
                )
                FilterChip(
                    selected = isYesterday,
                    onClick = { onDateSelected(yesterdayStartMillis) },
                    label = { Text("Ayer", style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.unsoldCellBg,
                        labelColor = palette.primaryText,
                        selectedContainerColor = palette.chipSelectedBg,
                        selectedLabelColor = palette.chipSelectedText
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = isYesterday,
                        borderColor = palette.unsoldBorder,
                        selectedBorderColor = palette.chipSelectedBg
                    ),
                    modifier = Modifier.testTag("${testTagPrefix}_date_yesterday_chip")
                )
                if (!macroBoothSummary.isNullOrBlank()) {
                    Surface(
                        color = palette.soldCellBg.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, palette.soldCellBg.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = palette.soldCellBg,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = macroBoothSummary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = NumberMatrixAggregator.localDayStartToUtcPickerMillis(
                selectedDateMillis,
                timeZone
            )
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            onDateSelected(
                                NumberMatrixAggregator.utcPickerMillisToLocalDayStart(utcMs, timeZone)
                            )
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("${testTagPrefix}_date_picker_confirm")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

data class MatrixAdaptivePalette(
    val isDarkTheme: Boolean,
    val sheetBg: Color,
    val frameBg: Color,
    val unsoldCellBg: Color,
    val unsoldBorder: Color,
    val unsoldNumText: Color,
    val cardBg: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val soldCellBg: Color,
    val soldPeakCellBg: Color,
    val soldNumText: Color,
    val soldAmtText: Color,
    val soldPeakAmtText: Color,
    val soldPeakBorder: Color,
    val inspectedBorder: Color,
    val chipSelectedBg: Color,
    val chipSelectedText: Color
)

@Composable
fun rememberMatrixAdaptivePalette(): MatrixAdaptivePalette {
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return remember(isDarkTheme) {
        MatrixAdaptivePalette(
            isDarkTheme = isDarkTheme,
            sheetBg = if (isDarkTheme) MatrixDarkSheetBg else MatrixLightGraySheetBg,
            frameBg = if (isDarkTheme) MatrixDarkFrameBg else MatrixLightGrayFrameBg,
            unsoldCellBg = if (isDarkTheme) MatrixDarkCellBg else MatrixLightGrayCellBg,
            unsoldBorder = if (isDarkTheme) MatrixDarkBorder else MatrixLightGrayBorder,
            unsoldNumText = if (isDarkTheme) MatrixDarkMutedText else MatrixLightGrayMutedText,
            cardBg = if (isDarkTheme) ObsidianSurfaceHigh else CrispWhiteSurface,
            primaryText = if (isDarkTheme) CrispLightText else DeepInkText,
            secondaryText = if (isDarkTheme) SoftSlateText else MutedSlateText,
            soldCellBg = if (isDarkTheme) MatrixSoldBrightTeal else MatrixSoldDarkTeal,
            soldPeakCellBg = if (isDarkTheme) BurnishedGoldLight else MidnightNavy,
            soldNumText = if (isDarkTheme) MidnightNavyDeep else Color.White,
            soldAmtText = if (isDarkTheme) MidnightNavyDeep.copy(alpha = 0.85f) else MatrixSoldAmountLight,
            soldPeakAmtText = if (isDarkTheme) MidnightNavyDeep else BurnishedGoldLight,
            soldPeakBorder = if (isDarkTheme) BurnishedGold else BurnishedGoldLight,
            inspectedBorder = if (isDarkTheme) Color.White else CountdownVibrantOrange,
            chipSelectedBg = if (isDarkTheme) MatrixSoldBrightTeal else MidnightNavy,
            chipSelectedText = if (isDarkTheme) MidnightNavyDeep else Color.White
        )
    }
}

data class MatrixLegendItem(
    val color: Color,
    val label: String,
    val isBold: Boolean = true
)

data class NumberMatrixCellStyle(
    val backgroundColor: Color,
    val borderColor: Color,
    val numberTextColor: Color,
    val amountTextColor: Color,
    val borderWidthDp: Float = 0.75f
)

fun defaultNumberMatrixCellStyle(
    palette: MatrixAdaptivePalette,
    summary: NumberMatrixCellSummary?,
    maxCellPrize: Double,
    isRestricted: Boolean,
    isInspected: Boolean
): NumberMatrixCellStyle {
    val soldPrizeAmt = summary?.totalEquivalentPrize ?: 0.0
    val isSold = soldPrizeAmt > 0.0
    val intensity = if (maxCellPrize > 0.0) {
        (soldPrizeAmt / maxCellPrize).toFloat().coerceIn(0f, 1f)
    } else 0f
    val isPeakSold = isSold && intensity >= 0.7f && maxCellPrize > 0.0

    val cellBg = when {
        !isSold -> palette.unsoldCellBg
        isPeakSold -> palette.soldPeakCellBg
        else -> palette.soldCellBg
    }
    val cellBorder = when {
        isInspected -> palette.inspectedBorder
        isPeakSold -> palette.soldPeakBorder
        isRestricted && !isSold -> RestrictedPurple
        isSold -> palette.soldCellBg
        else -> palette.unsoldBorder
    }
    val numberTextColor = if (isSold) palette.soldNumText else palette.unsoldNumText
    val amountTextColor = when {
        isPeakSold -> palette.soldPeakAmtText
        isSold -> palette.soldAmtText
        else -> palette.unsoldNumText.copy(alpha = 0.55f)
    }
    val borderWidth = when {
        isInspected -> 2f
        isPeakSold || (isRestricted && !isSold) -> 1.25f
        else -> 0.75f
    }
    return NumberMatrixCellStyle(
        backgroundColor = cellBg,
        borderColor = cellBorder,
        numberTextColor = numberTextColor,
        amountTextColor = amountTextColor,
        borderWidthDp = borderWidth
    )
}

fun riskAwareNumberMatrixCellStyle(
    palette: MatrixAdaptivePalette,
    draw: DrawEntity,
    summary: NumberMatrixCellSummary?,
    maxCellPrize: Double,
    isRestricted: Boolean,
    isInspected: Boolean
): NumberMatrixCellStyle {
    val soldAmt = summary?.totalAmount ?: 0.0
    val eqPrize = summary?.totalEquivalentPrize ?: 0.0
    val isSold = eqPrize > 0.0
    if (!isSold) {
        return defaultNumberMatrixCellStyle(
            palette = palette,
            summary = summary,
            maxCellPrize = maxCellPrize,
            isRestricted = isRestricted,
            isInspected = isInspected
        )
    }
    val isRedRisk = eqPrize >= draw.maxTotalRiskCap ||
        eqPrize >= draw.maxTotalRiskCap * 0.85 ||
        soldAmt >= draw.redThreshold
    val isAmberRisk = !isRedRisk && (
        eqPrize >= draw.maxTotalRiskCap * 0.50 ||
            soldAmt >= draw.amberThreshold
        )
    return when {
        isRedRisk -> NumberMatrixCellStyle(
            backgroundColor = RiskRed,
            borderColor = if (isInspected) palette.inspectedBorder else RiskRed,
            numberTextColor = Color.White,
            amountTextColor = Color.White.copy(alpha = 0.92f),
            borderWidthDp = if (isInspected) 2f else 1.25f
        )
        isAmberRisk -> NumberMatrixCellStyle(
            backgroundColor = RiskAmber,
            borderColor = if (isInspected) palette.inspectedBorder else RiskAmber,
            numberTextColor = MidnightNavyDeep,
            amountTextColor = MidnightNavyDeep.copy(alpha = 0.88f),
            borderWidthDp = if (isInspected) 2f else 1.15f
        )
        else -> defaultNumberMatrixCellStyle(
            palette = palette,
            summary = summary,
            maxCellPrize = maxCellPrize,
            isRestricted = isRestricted,
            isInspected = isInspected
        )
    }
}

@Composable
fun NumberMatrixKpiRow(
    totalSold: Double,
    totalPlays: Int,
    multiplierSubtitle: String,
    maxCellPrize: Double,
    distinctNumbersSold: Int,
    palette: MatrixAdaptivePalette,
    salesTitle: String = "Venta Total Sorteo",
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatMetricCard(
            title = salesTitle,
            value = formatMoney(totalSold),
            subtitle = "$totalPlays jugadas • $multiplierSubtitle",
            icon = Icons.Default.Payments,
            accentColor = palette.soldCellBg,
            modifier = Modifier.weight(1f)
        )
        StatMetricCard(
            title = "Mayor Premio Nº",
            value = formatMoney(maxCellPrize),
            subtitle = "$distinctNumbersSold / 100 números vendidos",
            icon = Icons.Default.GridOn,
            accentColor = if (palette.isDarkTheme) BurnishedGoldLight else MidnightNavy,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun NumberMatrixModeAndLegendRow(
    onlySoldNumbers: Boolean,
    distinctNumbersSold: Int,
    onToggleOnlySold: (Boolean) -> Unit,
    palette: MatrixAdaptivePalette,
    legendItems: List<MatrixLegendItem>,
    filterAllTestTag: String,
    filterSoldTestTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = !onlySoldNumbers,
                onClick = { onToggleOnlySold(false) },
                label = { Text("Matriz 00–99") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.unsoldCellBg,
                    labelColor = palette.primaryText,
                    selectedContainerColor = palette.chipSelectedBg,
                    selectedLabelColor = palette.chipSelectedText
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = !onlySoldNumbers,
                    borderColor = palette.unsoldBorder,
                    selectedBorderColor = palette.chipSelectedBg
                ),
                modifier = Modifier.testTag(filterAllTestTag)
            )
            FilterChip(
                selected = onlySoldNumbers,
                onClick = { onToggleOnlySold(true) },
                label = { Text("Vendidos ($distinctNumbersSold)") },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.unsoldCellBg,
                    labelColor = palette.primaryText,
                    selectedContainerColor = palette.soldCellBg,
                    selectedLabelColor = palette.soldNumText
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = onlySoldNumbers,
                    borderColor = palette.unsoldBorder,
                    selectedBorderColor = palette.soldCellBg
                ),
                modifier = Modifier.testTag(filterSoldTestTag)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            legendItems.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(item.color)
                    )
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.isBold) palette.primaryText else palette.secondaryText,
                        fontWeight = if (item.isBold) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun NumberMatrixGrid00To99(
    matrixMap: Map<String, NumberMatrixCellSummary>,
    restrictedSet: Set<String>,
    inspectedNumber: String?,
    maxCellPrize: Double,
    palette: MatrixAdaptivePalette,
    cellTestTagPrefix: String,
    gridTestTag: String,
    onCellClick: (String) -> Unit,
    cellStyleProvider: (
        numKey: String,
        summary: NumberMatrixCellSummary?,
        isRestricted: Boolean,
        isInspected: Boolean
    ) -> NumberMatrixCellStyle = { _, summary, isRestricted, isInspected ->
        defaultNumberMatrixCellStyle(
            palette = palette,
            summary = summary,
            maxCellPrize = maxCellPrize,
            isRestricted = isRestricted,
            isInspected = isInspected
        )
    },
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = palette.frameBg,
        border = BorderStroke(1.dp, palette.unsoldBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag(gridTestTag)
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (rowIdx in 0 until 10) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (colIdx in 0 until 10) {
                        val numKey = (rowIdx * 10 + colIdx).toString().padStart(2, '0')
                        val summary = matrixMap[numKey]
                        val soldPrizeAmt = summary?.totalEquivalentPrize ?: 0.0
                        val isSold = soldPrizeAmt > 0.0
                        val isRestricted = numKey in restrictedSet
                        val isInspected = inspectedNumber == numKey
                        val style = cellStyleProvider(numKey, summary, isRestricted, isInspected)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(style.backgroundColor)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCellClick(numKey)
                                }
                                .testTag("$cellTestTagPrefix$numKey"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                shape = RoundedCornerShape(6.dp),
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
                                        .padding(2.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (isSold) Color.White else RestrictedPurple),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSold) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(RestrictedPurple)
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = numKey,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (isSold) FontWeight.ExtraBold else FontWeight.Medium,
                                        fontSize = 11.sp
                                    ),
                                    color = style.numberTextColor
                                )
                                Text(
                                    text = if (isSold) {
                                        NumberMatrixAggregator.formatCompactPrize(soldPrizeAmt)
                                    } else "-",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = if (isSold) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 8.sp
                                    ),
                                    color = style.amountTextColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NumberMatrixSoldList(
    matrixMap: Map<String, NumberMatrixCellSummary>,
    restrictedSet: Set<String>,
    inspectedNumber: String?,
    maxCellPrize: Double,
    prizeMultiplierLabel: String,
    emptyMessage: String,
    palette: MatrixAdaptivePalette,
    rowTestTagPrefix: String,
    onRowClick: (String) -> Unit,
    badgeStyleProvider: ((NumberMatrixCellSummary) -> Pair<Color, Color>)? = null,
    riskBadgeLabelProvider: ((NumberMatrixCellSummary) -> Pair<String, Color>?)? = null,
    modifier: Modifier = Modifier
) {
    val sortedSold = remember(matrixMap) {
        matrixMap.values.sortedByDescending { it.totalEquivalentPrize }
    }
    if (sortedSold.isEmpty()) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = palette.unsoldCellBg,
            border = BorderStroke(1.dp, palette.unsoldBorder),
            modifier = modifier.fillMaxWidth()
        ) {
            Text(
                text = emptyMessage,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText,
                modifier = Modifier.padding(16.dp)
            )
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sortedSold.forEach { entry ->
                val isRest = entry.number in restrictedSet
                val isPeak = maxCellPrize > 0.0 && (entry.totalEquivalentPrize / maxCellPrize) >= 0.7
                val (badgeBg, badgeText) = badgeStyleProvider?.invoke(entry) ?: (
                    (if (isPeak) palette.soldPeakCellBg else palette.soldCellBg) to palette.soldNumText
                    )
                val riskTag = riskBadgeLabelProvider?.invoke(entry)

                Surface(
                    onClick = { onRowClick(entry.number) },
                    shape = MaterialTheme.shapes.medium,
                    color = palette.cardBg,
                    border = BorderStroke(
                        width = if (inspectedNumber == entry.number) 1.5.dp else 1.dp,
                        color = if (inspectedNumber == entry.number) palette.inspectedBorder else palette.unsoldBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("$rowTestTagPrefix${entry.number}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = badgeBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Nº ${entry.number}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = badgeText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "${entry.playCount} jugada(s) • Venta ${formatMoney(entry.totalAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.secondaryText
                                )
                                if (isRest || riskTag != null) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        if (riskTag != null) {
                                            Surface(color = riskTag.second, shape = RoundedCornerShape(4.dp)) {
                                                Text(
                                                    text = riskTag.first,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                    color = if (riskTag.second == RiskAmber) MidnightNavyDeep else Color.White,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        if (isRest) {
                                            Surface(color = RestrictedPurple, shape = RoundedCornerShape(4.dp)) {
                                                Text(
                                                    text = "REST.",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoney(entry.totalEquivalentPrize),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = when {
                                    riskTag != null -> riskTag.second
                                    isPeak -> if (palette.isDarkTheme) BurnishedGoldLight else MidnightNavy
                                    else -> palette.soldCellBg
                                }
                            )
                            Text(
                                text = prizeMultiplierLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = palette.secondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}
