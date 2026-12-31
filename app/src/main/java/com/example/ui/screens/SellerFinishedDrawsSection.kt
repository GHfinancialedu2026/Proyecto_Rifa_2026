package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.local.*
import com.example.data.repository.FinishedDrawSnapshotBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class SellerDrawDatePreset(val labelEs: String, val daysBack: Int?) {
    TODAY("Hoy", 0),
    CUSTOM("Intervalo", null),
    DAYS_7("7 Días", 7),
    DAYS_15("15 Días", 15),
    DAYS_30("30 Días", 30),
    ALL("Todo", null)
}

enum class AdminCollectionStatus(
    val badgeLabel: String,
    val detailLabel: String
) {
    COLLECTED("COBRADO", "Cobrado por el Administrador"),
    PENDING("PENDIENTE", "Pendiente de cobrar por el Administrador")
}

data class SellerFinishedDrawRecord(
    val recordKey: String,
    val drawId: String,
    val shortDrawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val payoutMultiplier: Double,
    val shiftDayKey: String,
    val shiftDateMillis: Long,
    val displayDate: String,
    val shortDisplayDate: String = displayDate,
    val totalSales: Double,
    val playCount: Int,
    val winningNumber: String?,
    val shiftPrize: Double,
    val winningPlayCount: Int,
    val collectionStatus: AdminCollectionStatus,
    val raffleName: String = "",
    val boothId: String = "",
    val boothName: String = "",
    val adminName: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val sellerRole: String = UserRole.SELLER.name,
    val isPersisted: Boolean = false
)

/**
 * Pure aggregation & filtering engine for finished draws sold at the seller's assigned booth.
 * Strictly excludes active/open draws so only finished shifts belonging to the booth appear.
 */
object SellerFinishedDrawsEngine {

    private fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    private fun displayDateOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    private fun shortDisplayDateOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM/yy", Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatShortDrawId(drawId: String): String {
        val clean = drawId.trim()
        return if (clean.contains("-") && clean.length >= 24) {
            clean.take(8).uppercase(Locale.US)
        } else {
            clean.uppercase(Locale.US)
        }
    }

    fun startOfDayMillis(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun utcPickerMillisToLocalDayStart(utcMillis: Long): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val localCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return localCal.timeInMillis
    }

    fun localMillisToUtcPickerMillis(localMillis: Long): Long {
        val localCal = Calendar.getInstance().apply { timeInMillis = localMillis }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(Calendar.YEAR, localCal.get(Calendar.YEAR))
            set(Calendar.MONTH, localCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, localCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return utcCal.timeInMillis
    }

    fun buildFinishedBoothDraws(
        boothId: String,
        tenantId: String,
        tickets: List<TicketSaleEntity>,
        draws: List<DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerFinishedDrawRecord> {
        if (boothId.isBlank()) return emptyList()
        val drawById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }
        val todayKey = dayKeyOf(serverNowMillis, timeZone)

        val boothValidTickets = tickets.filter { t ->
            !t.isVoided && t.tenantId == tenantId && t.boothId == boothId && t.drawId in drawById
        }

        return boothValidTickets
            .groupBy { t -> t.drawId to dayKeyOf(t.createdAt, timeZone) }
            .mapNotNull { (key, shiftTickets) ->
                val (drawId, shiftDayKey) = key
                val draw = drawById[drawId] ?: return@mapNotNull null

                // Strict guard: never include draws that are currently active/open
                val isFinished = when {
                    shiftDayKey < todayKey -> true
                    shiftDayKey == todayKey -> {
                        draw.isClosed ||
                            draw.isAutoBlocked ||
                            draw.winningNumber != null ||
                            !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis)
                    }
                    else -> false
                }
                if (!isFinished) return@mapNotNull null

                val totalSales = shiftTickets.sumOf { it.amount }
                val latestTs = shiftTickets.maxOf { it.createdAt }
                val normalizedWinner = if (shiftDayKey == todayKey) {
                    draw.winningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')
                } else {
                    null
                }
                val safeMult = draw.payoutMultiplier.coerceAtLeast(1.0)
                val winningTickets = if (normalizedWinner != null) {
                    shiftTickets.filter { it.number.padStart(2, '0') == normalizedWinner }
                } else {
                    emptyList()
                }
                val shiftPrize = winningTickets.sumOf { it.amount * safeMult }
                val isCollectedByAdmin = shiftTickets.isNotEmpty() &&
                    shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }

                SellerFinishedDrawRecord(
                    recordKey = "${draw.id}|$shiftDayKey",
                    drawId = draw.id,
                    shortDrawId = formatShortDrawId(draw.id),
                    drawName = draw.name,
                    drawColorHex = draw.colorHex,
                    cutoffTime = draw.cutoffTime,
                    payoutMultiplier = safeMult,
                    shiftDayKey = shiftDayKey,
                    shiftDateMillis = latestTs,
                    displayDate = displayDateOf(latestTs, timeZone),
                    shortDisplayDate = shortDisplayDateOf(latestTs, timeZone),
                    totalSales = totalSales,
                    playCount = shiftTickets.size,
                    winningNumber = normalizedWinner,
                    shiftPrize = shiftPrize,
                    winningPlayCount = winningTickets.size,
                    collectionStatus = if (isCollectedByAdmin) {
                        AdminCollectionStatus.COLLECTED
                    } else {
                        AdminCollectionStatus.PENDING
                    }
                )
            }
            .sortedByDescending { it.shiftDateMillis }
    }

    fun fromPersistedEntity(
        entity: FinishedDrawRecordEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): SellerFinishedDrawRecord {
        return SellerFinishedDrawRecord(
            recordKey = entity.id,
            drawId = entity.drawId,
            shortDrawId = formatShortDrawId(entity.drawId),
            drawName = entity.drawName,
            drawColorHex = entity.drawColorHex,
            cutoffTime = entity.cutoffTime,
            payoutMultiplier = entity.payoutMultiplier,
            shiftDayKey = entity.shiftDayKey,
            shiftDateMillis = entity.shiftDateMillis,
            displayDate = displayDateOf(entity.shiftDateMillis, timeZone),
            shortDisplayDate = shortDisplayDateOf(entity.shiftDateMillis, timeZone),
            totalSales = entity.totalSold,
            playCount = entity.playCount,
            winningNumber = entity.winningNumber,
            shiftPrize = entity.equivalentPrize,
            winningPlayCount = entity.winningPlayCount,
            collectionStatus = if (entity.isCollected) {
                AdminCollectionStatus.COLLECTED
            } else {
                AdminCollectionStatus.PENDING
            },
            raffleName = entity.raffleName,
            boothId = entity.boothId,
            boothName = entity.boothName,
            adminName = entity.adminName,
            sellerId = entity.sellerId,
            sellerName = entity.sellerName,
            sellerRole = entity.sellerRole,
            isPersisted = true
        )
    }

    fun buildUnifiedFinishedRecords(
        currentUser: UserEntity?,
        myBooth: BoothEntity?,
        tenantId: String,
        persistedRecords: List<FinishedDrawRecordEntity>,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerFinishedDrawRecord> {
        val scopedPersisted = persistedRecords.filter { rec ->
            rec.tenantId == tenantId &&
                rec.totalSold > 0.0 &&
                (
                    (myBooth != null && rec.boothId == myBooth.id) ||
                        (currentUser != null && rec.sellerId == currentUser.id)
                    )
        }

        // Compute any finished shifts that just expired before Room finishes its async upsert
        val liveSnapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = tenantId,
            draws = draws,
            booths = booths,
            users = users,
            tickets = tickets,
            existingSnapshots = scopedPersisted,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        ).filter { rec ->
            (myBooth != null && rec.boothId == myBooth.id) ||
                (currentUser != null && rec.sellerId == currentUser.id)
        }

        val mergedById = LinkedHashMap<String, SellerFinishedDrawRecord>()
        scopedPersisted.forEach { entity ->
            mergedById[entity.id] = fromPersistedEntity(entity, timeZone)
        }
        liveSnapshots.forEach { entity ->
            if (entity.id !in mergedById) {
                mergedById[entity.id] = fromPersistedEntity(entity, timeZone).copy(isPersisted = false)
            }
        }
        return mergedById.values.sortedByDescending { it.shiftDateMillis }
    }

    fun filterRecords(
        records: List<SellerFinishedDrawRecord>,
        startDateMillis: Long?,
        endDateMillis: Long?,
        drawIdFilter: String,
        query: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerFinishedDrawRecord> {
        val startBound = startDateMillis?.let { startOfDayMillis(it, timeZone) }
        val endBound = endDateMillis?.let { endOfDayMillis(it, timeZone) }
        val cleanQuery = query.trim()

        return records.filter { rec ->
            val inStart = startBound == null || rec.shiftDateMillis >= startBound
            val inEnd = endBound == null || rec.shiftDateMillis <= endBound
            val matchesDraw = drawIdFilter.isBlank() || rec.drawId == drawIdFilter
            val matchesQuery = cleanQuery.isBlank() ||
                rec.drawId.contains(cleanQuery, ignoreCase = true) ||
                rec.shortDrawId.contains(cleanQuery, ignoreCase = true) ||
                rec.drawName.contains(cleanQuery, ignoreCase = true) ||
                rec.raffleName.contains(cleanQuery, ignoreCase = true) ||
                rec.boothName.contains(cleanQuery, ignoreCase = true) ||
                rec.adminName.contains(cleanQuery, ignoreCase = true) ||
                rec.sellerName.contains(cleanQuery, ignoreCase = true) ||
                rec.displayDate.contains(cleanQuery, ignoreCase = true) ||
                (rec.winningNumber?.contains(cleanQuery, ignoreCase = true) == true)
            inStart && inEnd && matchesDraw && matchesQuery
        }
    }
}

fun LazyListScope.sellerFinishedDrawsHistoryItems(
    uiState: MainUiState,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long,
    onPrintReport: ((title: String, subtitle: String, lines: List<String>, footer: String) -> Unit)? = null
) {
    item {
        SellerFinishedDrawsContent(
            uiState = uiState,
            myBooth = myBooth,
            permittedDraws = permittedDraws,
            serverNowMillis = serverNowMillis,
            onPrintReport = onPrintReport
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellerFinishedDrawsContent(
    uiState: MainUiState,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long,
    onPrintReport: ((title: String, subtitle: String, lines: List<String>, footer: String) -> Unit)? = null
) {
    var selectedDatePreset by remember { mutableStateOf(SellerDrawDatePreset.ALL) }
    var customStartMillis by remember {
        mutableStateOf(
            SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis - 7L * 86_400_000L)
        )
    }
    var customEndMillis by remember {
        mutableStateOf(SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis))
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var selectedDrawTypeId by remember { mutableStateOf("") }
    var selectedDetailRecord by remember { mutableStateOf<SellerFinishedDrawRecord?>(null) }

    val usersById = remember(uiState.users) { uiState.users.associateBy { it.id } }
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }

    val allFinishedRecords = remember(
        uiState.currentUser?.id,
        myBooth?.id,
        uiState.activeTenantId,
        uiState.scopedFinishedDrawRecords,
        uiState.tickets,
        uiState.scopedDraws,
        uiState.booths,
        uiState.users,
        serverNowMillis / 30_000L
    ) {
        SellerFinishedDrawsEngine.buildUnifiedFinishedRecords(
            currentUser = uiState.currentUser,
            myBooth = myBooth,
            tenantId = uiState.activeTenantId,
            persistedRecords = uiState.scopedFinishedDrawRecords,
            draws = uiState.scopedDraws,
            booths = uiState.booths,
            users = uiState.users,
            tickets = uiState.tickets,
            serverNowMillis = serverNowMillis
        )
    }

    // Available draw types for filter: booth's permitted draws + any historical draw sold at this booth
    val drawFilterOptions = remember(permittedDraws, uiState.scopedDraws, allFinishedRecords) {
        val soldDrawIds = allFinishedRecords.map { it.drawId }.toSet()
        val combined = (permittedDraws + uiState.scopedDraws.filter { it.id in soldDrawIds })
            .distinctBy { it.id }
        combined
    }

    val (effectiveStartMillis, effectiveEndMillis) = remember(
        selectedDatePreset,
        customStartMillis,
        customEndMillis,
        serverNowMillis / 60_000L
    ) {
        when (selectedDatePreset) {
            SellerDrawDatePreset.ALL -> null to null
            SellerDrawDatePreset.CUSTOM -> {
                val low = minOf(customStartMillis, customEndMillis)
                val high = maxOf(customStartMillis, customEndMillis)
                low to high
            }
            else -> {
                val days = selectedDatePreset.daysBack ?: 0
                val start = SellerFinishedDrawsEngine.startOfDayMillis(
                    serverNowMillis - days.toLong() * 86_400_000L
                )
                val end = SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis)
                start to end
            }
        }
    }

    val filteredRecords = remember(
        allFinishedRecords,
        effectiveStartMillis,
        effectiveEndMillis,
        selectedDrawTypeId
    ) {
        SellerFinishedDrawsEngine.filterRecords(
            records = allFinishedRecords,
            startDateMillis = effectiveStartMillis,
            endDateMillis = effectiveEndMillis,
            drawIdFilter = selectedDrawTypeId,
            query = ""
        )
    }

    val filteredTotalSales = remember(filteredRecords) { filteredRecords.sumOf { it.totalSales } }
    val filteredTotalPrizes = remember(filteredRecords) { filteredRecords.sumOf { it.shiftPrize } }
    val pendingCollectionCount = remember(filteredRecords) {
        filteredRecords.count { it.collectionStatus == AdminCollectionStatus.PENDING }
    }
    val hasActiveFilters = selectedDatePreset != SellerDrawDatePreset.ALL ||
        selectedDrawTypeId.isNotBlank()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_finished_draws_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Sorteos Finalizados del Puesto",
            subtitle = when {
                myBooth != null -> "Registro guardado de sorteos finalizados de ${myBooth.name} (solo sorteos cerrados con ventas)"
                allFinishedRecords.isNotEmpty() -> "Registro guardado de tus sorteos finalizados como Rotador / Vendedor"
                else -> "Sin puesto asignado para consultar historial de sorteos"
            }
        )

        if (myBooth == null && allFinishedRecords.isEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Storefront, contentDescription = null, tint = RiskAmber)
                    Text(
                        text = "Tu usuario aún no tiene un puesto asignado ni sorteos finalizados guardados. Cuando registres ventas y finalice un sorteo, se guardará automáticamente aquí.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // Search & Filters Card (Date Interval + Draw Type)
        SystemTitledPanel(
            title = "Filtros de Búsqueda",
            icon = Icons.Default.FilterList,
            headerColor = MaterialTheme.colorScheme.primary,
            bodySpacing = 10.dp,
            headerTrailing = if (hasActiveFilters) {
                { onHdr ->
                    TextButton(
                        onClick = {
                            selectedDatePreset = SellerDrawDatePreset.ALL
                            selectedDrawTypeId = ""
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("seller_draws_clear_filters_btn")
                    ) {
                        Text("Limpiar", color = onHdr, fontWeight = FontWeight.Bold)
                    }
                }
            } else null
        ) {

                // Date Interval Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Intervalo de Fechas:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SellerDrawDatePreset.entries) { preset ->
                            FilterChip(
                                selected = selectedDatePreset == preset,
                                onClick = { selectedDatePreset = preset },
                                leadingIcon = if (preset == SellerDrawDatePreset.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(preset.labelEs) },
                                modifier = Modifier.testTag("seller_draws_date_${preset.name.lowercase()}")
                            )
                        }
                    }

                    // Explicit Custom From / To Date Pickers
                    if (selectedDatePreset == SellerDrawDatePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_draws_date_from_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Seleccionar fecha inicial",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${dateFormatter.format(Date(customStartMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_draws_date_to_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Event,
                                    contentDescription = "Seleccionar fecha final",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${dateFormatter.format(Date(customEndMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Draw Type Filter Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipo de Sorteo:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDrawTypeId.isBlank(),
                                onClick = { selectedDrawTypeId = "" },
                                label = { Text("Todos los Sorteos") },
                                modifier = Modifier.testTag("seller_draws_type_all")
                            )
                        }
                        items(drawFilterOptions, key = { it.id }) { draw ->
                            FilterChip(
                                selected = selectedDrawTypeId == draw.id,
                                onClick = { selectedDrawTypeId = draw.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(draw.colorHex))
                                    )
                                },
                                label = { Text(draw.name) },
                                modifier = Modifier.testTag("seller_draws_type_${draw.id}")
                            )
                        }
                    }
                }
        }

        // Results Section
        if (filteredRecords.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_draws_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = if (allFinishedRecords.isEmpty()) {
                            "Aún no hay sorteos finalizados registrados para este puesto."
                        } else {
                            "No se encontraron sorteos finalizados con los filtros seleccionados."
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Los sorteos que aún se encuentran activos aparecerán aquí automáticamente al finalizar el sorteo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val tableHeaderColor = MaterialTheme.colorScheme.primary
            val tableOnHeader = panelHeaderContentColor(tableHeaderColor)
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.8.dp, tableHeaderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_finished_draws_results_list")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Column Header Bar: Fecha | Sorteo | Num | Venta | Premio | Vendedor
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tableHeaderColor)
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            maxLines = 1,
                            modifier = Modifier.weight(1.1f)
                        )
                        Text(
                            text = "Sorteo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            maxLines = 1,
                            modifier = Modifier.weight(1.4f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            text = "Venta",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Vendedor",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(1.35f)
                        )
                    }

                    filteredRecords.forEachIndexed { idx, record ->
                        val resolvedSellerName = record.sellerName.ifBlank {
                            usersById[record.sellerId]?.fullName
                                ?: uiState.currentUser?.fullName
                                ?: "Vendedor"
                        }
                        val isSoldByRotator = record.sellerRole == UserRole.ROTATOR.name ||
                            usersById[record.sellerId]?.roleEnum == UserRole.ROTATOR
                        SellerFinishedDrawListRow(
                            record = record,
                            sellerDisplayName = resolvedSellerName,
                            isSoldByRotator = isSoldByRotator,
                            isAlternate = idx % 2 == 1,
                            onClick = { selectedDetailRecord = record }
                        )
                        if (idx < filteredRecords.lastIndex) {
                            HorizontalDivider(
                                color = if (isSoldByRotator) {
                                    RotatorAmber.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                }
                            )
                        }
                    }

                    // Totals Footer Strip
                    HorizontalDivider(color = tableHeaderColor.copy(alpha = 0.55f), thickness = 1.2.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Total (${filteredRecords.size})",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.weight(3.25f)
                        )
                        Text(
                            text = formatMoney(filteredTotalSales),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = ImperialTeal,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = formatMoney(filteredTotalPrizes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            ),
                            color = if (filteredTotalPrizes > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Toque fila",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(1.35f)
                        )
                    }
                }
            }

            if (onPrintReport != null) {
                val activePrinterCfg = uiState.systemPrefs.printerConfig
                FilledTonalButton(
                    onClick = {
                        val raffleName = myBooth?.raffleName?.takeIf { it.isNotBlank() }
                            ?: uiState.currentUser?.assignedRaffleName?.takeIf { it.isNotBlank() }
                            ?: uiState.systemPrefs.customBrandName.ifBlank { "Rifa" }
                        val boothLabel = myBooth?.name ?: "Puesto Asignado"
                        val sellerLabel = uiState.currentUser?.fullName ?: "Vendedor"
                        val lines = buildList {
                            add("Rifa: $raffleName")
                            add("Puesto: $boothLabel")
                            add("Vendedor: $sellerLabel")
                            add("Filtro: ${selectedDatePreset.labelEs}")
                            add("--------------------------------")
                            add("Sorteos: ${filteredRecords.size}")
                            add("Venta Total: ${formatMoney(filteredTotalSales)}")
                            add("Premios Total: ${formatMoney(filteredTotalPrizes)}")
                            add("Pendientes Cobro: $pendingCollectionCount")
                            add("--------------------------------")
                            filteredRecords.take(25).forEach { rec ->
                                val winStr = rec.winningNumber ?: "--"
                                val vendStr = rec.sellerName.ifBlank { usersById[rec.sellerId]?.fullName ?: sellerLabel }
                                add("${rec.shortDisplayDate} ${rec.drawName} Num:$winStr")
                                add("  Vta:${formatMoney(rec.totalSales)} Prm:${formatMoney(rec.shiftPrize)} Vend:$vendStr")
                            }
                            if (filteredRecords.size > 25) {
                                add("... y ${filteredRecords.size - 25} sorteo(s) mas")
                            }
                        }
                        onPrintReport(
                            "REPORTE SORTEOS FINALIZADOS",
                            "$boothLabel • ${selectedDatePreset.labelEs}",
                            lines,
                            "Impreso con configuracion ${activePrinterCfg.paperRollSize.widthMm}mm"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("seller_finished_draws_print_report_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Print,
                        contentDescription = "Imprimir reporte de sorteos finalizados",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Imprimir Reporte (${activePrinterCfg.paperRollSize.widthMm}mm)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    // Detail Dialog when Seller taps any row in the list
    selectedDetailRecord?.let { detail ->
        Dialog(onDismissRequest = { selectedDetailRecord = null }) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SellerFinishedDrawCard(record = detail)
                Button(
                    onClick = { selectedDetailRecord = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("seller_finished_draw_detail_close_btn")
                ) {
                    Text("Cerrar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Material 3 DatePickerDialog: Start Date (Desde)
    if (showStartDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customStartMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            customStartMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            if (customStartMillis > customEndMillis) {
                                customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(customStartMillis)
                            }
                        }
                        showStartDatePicker = false
                    },
                    modifier = Modifier.testTag("seller_draws_picker_from_ok")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha Desde", modifier = Modifier.padding(16.dp)) })
        }
    }

    // Material 3 DatePickerDialog: End Date (Hasta)
    if (showEndDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customEndMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(localStart)
                            if (customEndMillis < customStartMillis) {
                                customStartMillis = localStart
                            }
                        }
                        showEndDatePicker = false
                    },
                    modifier = Modifier.testTag("seller_draws_picker_to_ok")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha Hasta", modifier = Modifier.padding(16.dp)) })
        }
    }
}

@Composable
private fun SellerFinishedDrawListRow(
    record: SellerFinishedDrawRecord,
    sellerDisplayName: String,
    isSoldByRotator: Boolean,
    isAlternate: Boolean,
    onClick: () -> Unit
) {
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val rotatorRowBg = if (isDarkSurface) RotatorDarkContainer.copy(alpha = 0.72f) else RotatorContainer
    val rotatorAccent = if (isDarkSurface) RotatorCopperLight else RotatorCopper
    val rowBg = when {
        isSoldByRotator -> rotatorRowBg
        isAlternate -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surface
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(rowBg)
            .drawBehind {
                if (isSoldByRotator) {
                    drawRect(
                        color = rotatorAccent,
                        topLeft = Offset.Zero,
                        size = Size(width = 4.dp.toPx(), height = size.height)
                    )
                }
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 9.dp)
            .testTag("seller_finished_draw_row_${record.drawId}_${record.shiftDayKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Fecha
        Text(
            text = record.shortDisplayDate,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp
            ),
            color = if (isSoldByRotator) rotatorAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (isSoldByRotator) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            modifier = Modifier.weight(1.1f)
        )
        // Sorteo
        Row(
            modifier = Modifier.weight(1.4f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(record.drawColorHex))
            )
            Text(
                text = record.drawName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        // Num (Número ganador)
        Box(
            modifier = Modifier.weight(0.75f),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = if (record.winningNumber != null) Color(record.drawColorHex) else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = record.winningNumber ?: "--",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    ),
                    color = if (record.winningNumber != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                )
            }
        }
        // Venta
        Text(
            text = formatMoney(record.totalSales),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.25f)
        )
        // Premio
        Text(
            text = formatMoney(record.shiftPrize),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.5.sp
            ),
            color = if (record.shiftPrize > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.25f)
        )
        // Vendedor
        Column(
            modifier = Modifier
                .weight(1.35f)
                .padding(start = 4.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = sellerDisplayName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                fontWeight = if (isSoldByRotator) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSoldByRotator) rotatorAccent else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (isSoldByRotator) {
                Surface(
                    color = rotatorAccent,
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = "ROTADOR",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDarkSurface) DeepInkText else Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SellerFinishedDrawCard(record: SellerFinishedDrawRecord) {
    val isCollected = record.collectionStatus == AdminCollectionStatus.COLLECTED
    val statusColor = if (isCollected) RiskGreen else RiskAmber
    val statusContainer = if (isCollected) RiskGreenContainer else RiskAmberContainer
    val isSoldByRotator = record.sellerRole == UserRole.ROTATOR.name
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val rotatorCardBg = if (isDarkSurface) RotatorDarkContainer.copy(alpha = 0.65f) else RotatorContainer.copy(alpha = 0.55f)
    val rotatorAccent = if (isDarkSurface) RotatorCopperLight else RotatorCopper

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = if (isSoldByRotator) {
            CardDefaults.elevatedCardColors(containerColor = rotatorCardBg)
        } else {
            CardDefaults.elevatedCardColors()
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_finished_draw_card_${record.drawId}_${record.shiftDayKey}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Draw Name + Date/Cutoff + Admin Collection Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(record.drawColorHex))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.drawName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${record.displayDate} • Corte ${record.cutoffTime} • ${record.payoutMultiplier.toInt()}x",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = statusContainer,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = record.collectionStatus.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isCollected) RiskGreen else DeepInkText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Draw ID & Saved Shift Metadata Block (Rifa, Puesto, Administrador, Vendedor/Rotador)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID Sorteo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = record.shortDrawId,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (record.raffleName.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Rifa",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = record.raffleName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (record.boothName.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Puesto",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = record.boothName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (record.adminName.isNotBlank()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Administrador",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = record.adminName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (record.sellerName.isNotBlank()) {
                        val roleTag = if (record.sellerRole == UserRole.ROTATOR.name) "Rotador" else "Vendedor"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = roleTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = record.sellerName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Core Metrics Grid: Total Sales | Winning Number | Equivalent Prize
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Venta Total
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Venta Total",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(record.totalSales),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ImperialTeal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${record.playCount} jugada(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Número Ganador
                Surface(
                    color = if (record.winningNumber != null) {
                        Color(record.drawColorHex).copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (record.winningNumber != null) Color(record.drawColorHex).copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.weight(0.85f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Nº Ganador",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = record.winningNumber?.let { "#$it" } ?: "--",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (record.winningNumber != null) Color(record.drawColorHex) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (record.winningNumber != null) "Oficial" else "Pendiente",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Premio del Sorteo
                Surface(
                    color = if (record.shiftPrize > 0.0) {
                        BurnishedGold.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (record.shiftPrize > 0.0) BurnishedGold.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(record.shiftPrize),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (record.shiftPrize > 0.0) BurnishedGold else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                record.winningNumber == null -> "Sin declarar"
                                record.winningPlayCount > 0 -> "${record.winningPlayCount} boleto(s) gan."
                                else -> "Sin ganadores"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Explicit Admin Collection Status Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isCollected) Icons.Default.CheckCircle else Icons.Default.PendingActions,
                    contentDescription = record.collectionStatus.detailLabel,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Estado: ${record.collectionStatus.detailLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }
        }
    }
}
