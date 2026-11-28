package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.SellerTicketsSearchEngine
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.data.repository.TicketNumberIdCodec
import com.example.security.SecurityConstants
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class InternalSalesDateMode(val labelEs: String) {
    TODAY("Hoy"),
    ALL("Todas"),
    SPECIFIC_DATE("Fecha Específica")
}

private enum class InternalSalesPrizeFilter(val labelEs: String) {
    ALL("Todas"),
    WINNERS("Ganadores"),
    PENDING("Pend. Pago"),
    PAID("Pagados")
}

/**
 * Consultation of sales across ALL Internal System Booths ("Todos los puestos internos").
 *
 * Global Anti-Fraud Policy:
 * - ONLY the Business Owner (`UserRole.OWNER`) can view the unique ID (`NUM-XXXX-XXXX`)
 *   of each sold number in internal booth sales.
 * - All other users (Management, Administrator, Cashier, HR, Seller, Rotator) are strictly
 *   denied access to sold-number unique IDs.
 */
fun LazyListScope.ownerInternalBoothSalesItems(
    uiState: MainUiState,
    actor: UserEntity,
    serverNowMillis: Long
) {
    item(key = "owner_internal_booth_sales_section") {
        OwnerInternalBoothSalesContent(
            uiState = uiState,
            actor = actor,
            serverNowMillis = serverNowMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OwnerInternalBoothSalesContent(
    uiState: MainUiState,
    actor: UserEntity,
    serverNowMillis: Long
) {
    val isOwner = actor.roleEnum == UserRole.OWNER
    val timeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val todayStartMillis = remember(serverNowMillis / 60_000L, timeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, timeZone)
    }
    val todayKey = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(todayStartMillis, timeZone)
    }
    val dateFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val timeFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val internalBooths = remember(uiState.booths) {
        uiState.booths.filter {
            it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
        }
    }
    val internalBoothMap = remember(internalBooths) { internalBooths.associateBy { it.id } }
    val internalBoothIds = remember(internalBooths) { internalBooths.map { it.id }.toSet() }
    val internalDraws = remember(uiState.draws) {
        uiState.draws.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
    }
    val internalDrawMap = remember(internalDraws) { internalDraws.associateBy { it.id } }
    val usersById = remember(uiState.users) { uiState.users.associateBy { it.id } }
    val internalDailyReg = remember(uiState.dailyDrawRegistry) {
        uiState.dailyDrawRegistry.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
    }
    val internalFinished = remember(uiState.finishedDrawRecords) {
        uiState.finishedDrawRecords.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
    }

    var dateMode by remember { mutableStateOf(InternalSalesDateMode.TODAY) }
    var specificDateMillis by remember { mutableLongStateOf(todayStartMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedDrawId by remember { mutableStateOf("") }
    var selectedBoothId by remember { mutableStateOf("") }
    var prizeFilter by remember { mutableStateOf(InternalSalesPrizeFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var visibleCount by remember { mutableIntStateOf(40) }

    val allInternalSales = remember(uiState.tickets, internalBoothIds) {
        uiState.tickets.filter { t ->
            !t.isVoided &&
                t.tenantId == SecurityConstants.TENANT_INTERNAL &&
                (internalBoothIds.isEmpty() || t.boothId in internalBoothIds)
        }.sortedByDescending { it.createdAt }
    }

    val filteredSales = remember(
        allInternalSales,
        dateMode,
        specificDateMillis,
        todayKey,
        selectedDrawId,
        selectedBoothId,
        prizeFilter,
        searchQuery,
        isOwner,
        internalDrawMap,
        internalDailyReg,
        internalFinished,
        internalBoothMap,
        usersById
    ) {
        val targetSpecificKey = DailyDrawRegistryBuilder.dayKeyOf(specificDateMillis, timeZone)
        val q = searchQuery.trim()
        allInternalSales.filter { sale ->
            val saleDayKey = DailyDrawRegistryBuilder.dayKeyOf(sale.createdAt, timeZone)
            val matchesDate = when (dateMode) {
                InternalSalesDateMode.TODAY -> saleDayKey == todayKey
                InternalSalesDateMode.ALL -> true
                InternalSalesDateMode.SPECIFIC_DATE -> saleDayKey == targetSpecificKey
            }
            if (!matchesDate) return@filter false
            if (selectedDrawId.isNotBlank() && sale.drawId != selectedDrawId) return@filter false
            if (selectedBoothId.isNotBlank() && sale.boothId != selectedBoothId) return@filter false

            val draw = internalDrawMap[sale.drawId]
            val winNum = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                draw = draw,
                targetDateKey = saleDayKey,
                dailyRegistry = internalDailyReg,
                finishedRecords = internalFinished,
                todayKey = todayKey
            ) ?: sale.declaredWinningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')
            val isWinner = winNum != null && sale.number.trim().padStart(2, '0') == winNum
            val isPaid = sale.isPrizePaid || sale.prizePayoutStatusEnum == PrizePayoutStatus.PAID

            val matchesPrize = when (prizeFilter) {
                InternalSalesPrizeFilter.ALL -> true
                InternalSalesPrizeFilter.WINNERS -> isWinner
                InternalSalesPrizeFilter.PENDING -> isWinner && !isPaid
                InternalSalesPrizeFilter.PAID -> isWinner && isPaid
            }
            if (!matchesPrize) return@filter false

            if (q.isBlank()) return@filter true
            val boothName = sale.boothName.ifBlank { internalBoothMap[sale.boothId]?.name.orEmpty() }
            val sellerName = usersById[sale.sellerId]?.fullName.orEmpty()
            val shortFolio = SellerTicketsSearchEngine.formatShortTicketId(sale.ticketFolioUuid)
            val matchesOwnerNumberId = isOwner && (
                TicketNumberIdCodec.formatSoldNumberUniqueId(sale.id).contains(q, ignoreCase = true) ||
                    TicketNumberIdCodec.matchesSoldNumberUniqueId(q, sale.id)
                )
            sale.number.contains(q, ignoreCase = true) ||
                shortFolio.contains(q, ignoreCase = true) ||
                boothName.contains(q, ignoreCase = true) ||
                sellerName.contains(q, ignoreCase = true) ||
                matchesOwnerNumberId
        }
    }

    val totalFilteredAmount = remember(filteredSales) { filteredSales.sumOf { it.amount } }
    val distinctFoliosCount = remember(filteredSales) { filteredSales.map { it.ticketFolioUuid }.distinct().size }
    val distinctBoothsCount = remember(filteredSales) { filteredSales.map { it.boothId }.distinct().size }
    val filteredPrizeEval = remember(filteredSales, internalDraws, internalDailyReg, internalFinished, serverNowMillis / 60_000L) {
        SellerWinnersSearchEngine.evaluateFinancePrizes(
            tickets = filteredSales,
            draws = internalDraws,
            dailyRegistry = internalDailyReg,
            finishedRecords = internalFinished,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_internal_booth_sales_container"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Ventas • Todos los Puestos Internos",
            subtitle = if (isOwner) {
                "Consulta exclusiva Dueño con ID único de cada número vendido en la red interna"
            } else {
                "Consulta general de puestos internos • ID único de número denegado por normativa"
            }
        )

        // Normative Policy Banner
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = if (isOwner) MidnightNavy else RiskRedContainer.copy(alpha = 0.85f),
            border = BorderStroke(
                width = 1.5.dp,
                color = if (isOwner) BurnishedGold else RiskRed
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (isOwner) "owner_number_id_policy_allowed_banner" else "non_owner_number_id_policy_denied_banner")
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isOwner) Icons.Default.VerifiedUser else Icons.Default.GppBad,
                    contentDescription = if (isOwner) "Acceso autorizado Dueño" else "Acceso denegado",
                    tint = if (isOwner) BurnishedGoldLight else RiskRed,
                    modifier = Modifier.size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isOwner) {
                            "Normativa Antifraude • Acceso Exclusivo del Dueño"
                        } else {
                            "Normativa Antifraude • ID de Número Denegado"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isOwner) BurnishedGoldLight else RiskRed
                    )
                    Text(
                        text = if (isOwner) {
                            "Solo el Dueño puede ver el ID único (NUM-XXXX-XXXX) de cada número vendido en todos los puestos internos. Ningún otro rol tiene acceso a este código."
                        } else {
                            "Por normativa general, únicamente el Dueño puede consultar el ID único de los números vendidos para impedir reclamos indebidos de premios."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOwner) Color.White.copy(alpha = 0.92f) else DeepInkText
                    )
                }
            }
        }

        // KPI Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Ventas Internas",
                value = formatMoney(totalFilteredAmount),
                subtitle = "${filteredSales.size} núm. • $distinctFoliosCount bol.",
                icon = Icons.Default.PointOfSale,
                accentColor = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Premios Pend.",
                value = formatMoney(filteredPrizeEval.pendingPrizeTotal),
                subtitle = "${filteredPrizeEval.pendingTicketsCount} bol. • $distinctBoothsCount/${internalBooths.size} puestos",
                icon = Icons.Default.PendingActions,
                accentColor = if (filteredPrizeEval.pendingPrizeTotal > 0.0) RiskAmber else RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }

        // Filter Card
        OutlinedCard(
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        visibleCount = 40
                    },
                    label = {
                        Text(
                            if (isOwner) "Buscar Nº, Folio, Puesto, Vendedor o ID Único"
                            else "Buscar Nº, Folio, Puesto o Vendedor"
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_internal_sales_search_input")
                )

                // Date chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InternalSalesDateMode.entries) { mode ->
                        FilterChip(
                            selected = dateMode == mode,
                            onClick = {
                                dateMode = mode
                                visibleCount = 40
                                if (mode == InternalSalesDateMode.SPECIFIC_DATE) showDatePicker = true
                            },
                            label = {
                                Text(
                                    if (mode == InternalSalesDateMode.SPECIFIC_DATE && dateMode == mode) {
                                        dateFormatter.format(Date(specificDateMillis))
                                    } else {
                                        mode.labelEs
                                    }
                                )
                            },
                            modifier = Modifier.testTag("internal_sales_date_${mode.name.lowercase()}")
                        )
                    }
                }

                // Booth selector chips (All Internal Booths)
                if (internalBooths.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedBoothId.isBlank(),
                                onClick = { selectedBoothId = ""; visibleCount = 40 },
                                label = { Text("Todos los Puestos (${internalBooths.size})") },
                                modifier = Modifier.testTag("internal_sales_booth_all")
                            )
                        }
                        items(internalBooths, key = { it.id }) { booth ->
                            FilterChip(
                                selected = selectedBoothId == booth.id,
                                onClick = { selectedBoothId = booth.id; visibleCount = 40 },
                                label = { Text(booth.name) },
                                modifier = Modifier.testTag("internal_sales_booth_${booth.id}")
                            )
                        }
                    }
                }

                // Draw chips
                if (internalDraws.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDrawId.isBlank(),
                                onClick = { selectedDrawId = ""; visibleCount = 40 },
                                label = { Text("Todos los Sorteos") },
                                modifier = Modifier.testTag("internal_sales_draw_all")
                            )
                        }
                        items(internalDraws, key = { it.id }) { draw ->
                            FilterChip(
                                selected = selectedDrawId == draw.id,
                                onClick = { selectedDrawId = draw.id; visibleCount = 40 },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(Color(draw.colorHex))
                                    )
                                },
                                label = { Text(draw.name) },
                                modifier = Modifier.testTag("internal_sales_draw_${draw.id}")
                            )
                        }
                    }
                }

                // Prize status filter
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InternalSalesPrizeFilter.entries) { pf ->
                        FilterChip(
                            selected = prizeFilter == pf,
                            onClick = { prizeFilter = pf; visibleCount = 40 },
                            label = { Text(pf.labelEs) },
                            modifier = Modifier.testTag("internal_sales_prize_${pf.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Sales List
        if (filteredSales.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_internal_sales_empty")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        text = "No se encontraron ventas de puestos internos para estos filtros.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val displayed = filteredSales.take(visibleCount)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayed.forEach { sale ->
                    val boothObj = internalBoothMap[sale.boothId]
                    val isInternalBooth = boothObj?.let {
                        it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                    } ?: (sale.tenantId == SecurityConstants.TENANT_INTERNAL)
                    val canSeeUniqueId = SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(
                        actor = actor,
                        isInternalBooth = isInternalBooth
                    )
                    val draw = internalDrawMap[sale.drawId]
                    val saleDayKey = DailyDrawRegistryBuilder.dayKeyOf(sale.createdAt, timeZone)
                    val winNum = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                        draw = draw,
                        targetDateKey = saleDayKey,
                        dailyRegistry = internalDailyReg,
                        finishedRecords = internalFinished,
                        todayKey = todayKey
                    ) ?: sale.declaredWinningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')
                    val isWinner = winNum != null && sale.number.trim().padStart(2, '0') == winNum
                    val isPaid = sale.isPrizePaid || sale.prizePayoutStatusEnum == PrizePayoutStatus.PAID
                    val prizeAmt = if (isWinner) {
                        when {
                            isPaid && sale.prizePaidAmount > 0.0 -> sale.prizePaidAmount
                            sale.prizeAmount > 0.0 -> sale.prizeAmount
                            else -> sale.amount * (draw?.payoutMultiplier ?: 80.0)
                        }
                    } else 0.0

                    val boothLabel = sale.boothName.ifBlank { boothObj?.name ?: "Puesto Interno" }
                    val boothCode = sale.boothCode.ifBlank { boothObj?.displayBoothCode.orEmpty() }
                    val sellerName = usersById[sale.sellerId]?.fullName ?: "Vendedor"
                    val shortFolio = SellerTicketsSearchEngine.formatShortTicketId(sale.ticketFolioUuid)

                    ElevatedCard(
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("internal_sale_card_${sale.id}")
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        color = if (isWinner) BurnishedGold else Color(draw?.colorHex ?: 0xFF0E6E6E),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "#${sale.number.padStart(2, '0')}",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = if (isWinner) DeepInkText else Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$boothLabel${if (boothCode.isNotBlank()) " ($boothCode)" else ""}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${draw?.name ?: "Sorteo"} • ${timeFormatter.format(Date(sale.createdAt))} • $sellerName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatMoney(sale.amount),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = ImperialTeal
                                    )
                                    Text(
                                        text = "Boleto $shortFolio",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (isWinner) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = if (isPaid) RiskGreenContainer else RiskAmberContainer,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (isPaid) "GANADOR • PAGADO" else "GANADOR • PENDIENTE DE PAGO",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = if (isPaid) RiskGreen else DeepInkText,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                    Text(
                                        text = "Premio: ${formatMoney(prizeAmt)}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (isPaid) RiskGreen else BurnishedGold
                                    )
                                }
                            }

                            // Strict Role-Gated Unique Sold-Number ID Row
                            if (canSeeUniqueId) {
                                val uniqueNumberId = TicketNumberIdCodec.formatSoldNumberUniqueId(sale.id)
                                Surface(
                                    color = BurnishedGoldContainer.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, BurnishedGold),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("owner_sold_number_unique_id_${sale.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Key,
                                                contentDescription = "ID único del número vendido",
                                                tint = DeepInkText,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "ID Único Nº (Solo Dueño):",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = DeepInkText
                                            )
                                        }
                                        Text(
                                            text = uniqueNumberId,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MidnightNavy
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("denied_sold_number_unique_id_${sale.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "ID único restringido",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "ID Único del Número: Denegado (exclusivo Dueño)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredSales.size > displayed.size) {
                    OutlinedButton(
                        onClick = { visibleCount += 40 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("owner_internal_sales_load_more")
                    ) {
                        Text("Mostrar más (${filteredSales.size - displayed.size} restantes)")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(specificDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            specificDateMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("internal_sales_date_picker_ok")
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha de Ventas Internas", modifier = Modifier.padding(16.dp)) })
        }
    }
}
