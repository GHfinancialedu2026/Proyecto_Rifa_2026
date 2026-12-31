package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.PrizeValidationResult
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.sellerCustomerDbItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenNewCustomer: () -> Unit,
    onSelectForPos: (CustomerEntity) -> Unit,
    timeZone: TimeZone = TimeZone.getDefault()
) {
    item {
        SectionHeader(
            title = "Base de Datos de Clientes del Vendedor",
            subtitle = "Código único automático (CL-XXXX), registro por puesto y puntos de lealtad",
            action = {
                Button(
                    onClick = onOpenNewCustomer,
                    colors = com.example.ui.components.createActionButtonColors(),
                    modifier = Modifier.testTag("pos_new_customer_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nuevo")
                }
            }
        )
    }

    item {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar por código de cliente, nombre o teléfono...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("customer_search_input")
        )
    }

    val filtered = uiState.scopedCustomers.filter { c ->
        val plainName = viewModel.decryptField(c.nameEnc)
        val plainPhone = viewModel.decryptField(c.phoneEnc)
        searchQuery.isBlank() ||
            c.uniqueCode.contains(searchQuery, ignoreCase = true) ||
            plainName.contains(searchQuery, ignoreCase = true) ||
            plainPhone.contains(searchQuery, ignoreCase = true)
    }

    if (filtered.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sin clientes registrados aún. Puede vender de forma anónima o registrar clientes frecuentes con código único automático.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(filtered, key = { it.id }) { c ->
            val plainName = remember(c.nameEnc) { viewModel.decryptField(c.nameEnc) }
            val plainPhone = remember(c.phoneEnc) { viewModel.decryptField(c.phoneEnc) }
            val threshold = uiState.systemPrefs.loyaltyRedeemThreshold
            val canRedeem = c.loyaltyPoints >= threshold
            val createdDateLabel = remember(c.createdAt, timeZone.id) {
                SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).apply {
                    this.timeZone = timeZone
                }.format(Date(c.createdAt))
            }
            val creatorLabel = remember(c.createdByUserName, c.sellerId, uiState.users) {
                c.createdByUserName.ifBlank {
                    uiState.users.firstOrNull { it.id == c.sellerId }?.fullName ?: "Vendedor"
                }
            }
            val boothLabel = remember(c.createdByBoothName, c.createdByBoothCode, c.createdByBoothId, uiState.booths) {
                val resolvedName = c.createdByBoothName.ifBlank {
                    uiState.booths.firstOrNull { it.id == c.createdByBoothId }?.name.orEmpty()
                }
                val resolvedCode = c.createdByBoothCode.ifBlank {
                    uiState.booths.firstOrNull { it.id == c.createdByBoothId }?.displayBoothCode.orEmpty()
                }
                if (resolvedName.isNotBlank()) {
                    if (resolvedCode.isNotBlank()) "$resolvedName ($resolvedCode)" else resolvedName
                } else {
                    "Sin puesto vinculado"
                }
            }

            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = ImperialTeal.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = c.uniqueCode,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = ImperialTeal,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(plainName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                "Tel: ${plainPhone.ifBlank { "Sin teléfono" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Creado por: $creatorLabel • Puesto: $boothLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Fecha de creación: $createdDateLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (canRedeem) RiskGreenContainer else BurnishedGoldContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${c.loyaltyPoints} pts",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (canRedeem) RiskGreen else DeepInkText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (canRedeem) "¡Elegible para boleto gratis ($threshold pts)!" else "Faltan ${(threshold - c.loyaltyPoints).coerceAtLeast(0)} pts para boleto gratis",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (canRedeem) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = { onSelectForPos(c) },
                            modifier = Modifier.testTag("select_customer_pos_${c.uniqueCode}")
                        ) {
                            Text("Usar en POS")
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.prizeValidationItems(
    qrCodeInput: String,
    onQrCodeChange: (String) -> Unit,
    lastValidation: PrizeValidationResult?,
    onValidate: (Boolean) -> Unit,
    onDismissValidation: () -> Unit,
    onScanQrClick: () -> Unit = {}
) {
    item {
        Spacer(Modifier.height(6.dp))
        SectionHeader(
            title = "Motor de Validación y Pago de Premios",
            subtitle = "Manual: ingrese el ID único del número ganador del boleto físico • QR: escanea y valida automáticamente"
        )
    }

    item {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onScanQrClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MidnightNavy,
                        contentColor = Color.White
                    ),
                    border = BorderStroke(1.5.dp, BurnishedGold),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("prize_scan_qr_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = BurnishedGoldLight,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Escanear QR del Boleto Ganador", fontWeight = FontWeight.ExtraBold, color = Color.White)
                }

                OutlinedTextField(
                    value = qrCodeInput,
                    onValueChange = onQrCodeChange,
                    label = { Text("ID Único del Número Ganador (ej: NUM-A4F8-2C19)", fontWeight = FontWeight.Bold) },
                    supportingText = {
                        Text("NO ingrese el ID/Folio del boleto. Use el ID único impreso junto al número ganador en el boleto físico.")
                    },
                    leadingIcon = { Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = MidnightNavy) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.78f),
                        unfocusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.52f),
                        focusedBorderColor = MidnightNavy,
                        unfocusedBorderColor = BurnishedGold,
                        focusedLabelColor = DeepInkText,
                        unfocusedLabelColor = DeepInkText,
                        focusedTextColor = DeepInkText,
                        unfocusedTextColor = DeepInkText,
                        cursorColor = MidnightNavy
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("prize_qr_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onValidate(false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("prize_verify_only_btn")
                    ) {
                        Text("Verificar ID")
                    }
                    Button(
                        onClick = { onValidate(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("prize_pay_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Validar y Pagar")
                    }
                }

                if (lastValidation != null) {
                    val bgColor = when {
                        lastValidation.isWinner && !lastValidation.alreadyPaid -> RiskGreenContainer
                        lastValidation.alreadyPaid -> RiskAmberContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    Surface(
                        color = bgColor,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lastValidation.message,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = DeepInkText
                                )
                                Text(
                                    text = "${lastValidation.drawName} • Ganador #${lastValidation.winningNumber} • Folio ${lastValidation.folioUuid.take(8).uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.8f)
                                )
                            }
                            IconButton(onClick = onDismissValidation) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar resultado")
                            }
                        }
                    }
                }
            }
        }
    }
}

fun LazyListScope.salesInquiryDetailedGridItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    user: UserEntity,
    selectedDateDays: Int,
    onDateDaysChange: (Int) -> Unit,
    selectedShiftDrawId: String,
    onShiftDrawChange: (String) -> Unit
) {
    val cutoff = System.currentTimeMillis() - selectedDateDays * 86_400_000L
    val myTicketsAll = uiState.scopedTickets.filter { it.sellerId == user.id }
    val validTickets = myTicketsAll.filter { !it.isVoided }
    val mySalesTotal = validTickets.sumOf { it.amount }
    val myCashTotal = validTickets.filter { it.paymentEnum == PaymentMethod.CASH }.sumOf { it.amount }
    val myDigitalTotal = mySalesTotal - myCashTotal
    val estCommission = mySalesTotal * (user.commissionPct / 100.0)

    item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatMetricCard(
                title = "Mis Ventas Válidas",
                value = formatMoney(mySalesTotal),
                subtitle = "Efectivo: ${formatMoney(myCashTotal)}",
                icon = Icons.Default.PointOfSale,
                accentColor = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            if (user.compEnum == CompensationType.FIXED) {
                val pct = ((mySalesTotal / user.salesGoalTarget.coerceAtLeast(1.0)) * 100.0).coerceIn(0.0, 150.0)
                StatMetricCard(
                    title = "Meta Salario Fijo",
                    value = "${pct.toInt()}%",
                    subtitle = if (mySalesTotal >= user.salesGoalTarget) "¡Bono +${formatMoney(user.goalBonusAmount)} desbloqueado!" else "Meta: ${formatMoney(user.salesGoalTarget)}",
                    icon = Icons.Default.EmojiEvents,
                    accentColor = if (mySalesTotal >= user.salesGoalTarget) RiskGreen else BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
            } else {
                StatMetricCard(
                    title = "Comisión (${user.commissionPct}%)",
                    value = formatMoney(estCommission),
                    subtitle = "Digital: ${formatMoney(myDigitalTotal)}",
                    icon = Icons.Default.Payments,
                    accentColor = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // Fixed-Salary Achieved Goals & Bonus Progress Bar
    if (user.compEnum == CompensationType.FIXED) {
        val achieved = mySalesTotal >= user.salesGoalTarget
        item {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = if (achieved) RiskGreenContainer else MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Metas Cumplidas y Bono Incentivo", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (achieved) "META CUMPLIDA" else "EN PROGRESO",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (achieved) RiskGreen else BurnishedGold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (mySalesTotal / user.salesGoalTarget.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f) },
                        color = if (achieved) RiskGreen else ImperialTeal,
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Text(
                        "Progreso: ${formatMoney(mySalesTotal)} / ${formatMoney(user.salesGoalTarget)} • Bono Gerencia: ${formatMoney(user.goalBonusAmount)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    // Filters: Date + Specific Shift/Draw
    item {
        SectionHeader(
            title = "Consulta de Ventas por Fecha y Sorteo (Cuadrícula)",
            subtitle = "Reimpresión de estado único y anulación/reembolso solo mientras el sorteo está abierto"
        )
    }

    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(1 to "Hoy", 7 to "7 Días", 30 to "30 Días", 365 to "Todo")) { (d, lbl) ->
                FilterChip(selected = selectedDateDays == d, onClick = { onDateDaysChange(d) }, label = { Text(lbl) })
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedShiftDrawId.isBlank(),
                    onClick = { onShiftDrawChange("") },
                    label = { Text("Todos los Sorteos") }
                )
            }
            val sortedFilterDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(uiState.scopedDraws)
            items(sortedFilterDraws, key = { it.id }) { draw ->
                FilterChip(
                    selected = selectedShiftDrawId == draw.id,
                    onClick = { onShiftDrawChange(draw.id) },
                    label = { Text("${draw.name} • ${draw.cutoffTime}") }
                )
            }
        }
    }

    val filteredTickets = myTicketsAll.filter { t ->
        t.createdAt >= cutoff && (selectedShiftDrawId.isBlank() || t.drawId == selectedShiftDrawId)
    }
    val groupedByFolio = filteredTickets.groupBy { it.ticketFolioUuid }
    val drawMap = uiState.scopedDraws.associateBy { it.id }

    if (groupedByFolio.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Sin boletos registrados para la fecha y sorteo seleccionados.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        // Detailed Grid Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MidnightNavy, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Folio / Hora", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(1.1f))
                Text("Números", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(1.4f))
                Text("Total", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.weight(0.9f))
            }
        }

        items(groupedByFolio.entries.toList().take(35), key = { it.key }) { (folio, lines) ->
            val first = lines.first()
            val draw = drawMap[first.drawId]
            val canVoid = !first.isVoided && draw != null && !draw.isClosed
            val ts = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(first.createdAt))
            val total = if (first.isLoyaltyFreeTicket) 0.0 else lines.sumOf { it.amount }
            val numbersSummary = lines.joinToString(", ") { "#${it.number}(${it.amount.toInt()})" }

            OutlinedCard(
                border = BorderStroke(1.dp, if (first.isVoided) RiskRed.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1.1f)) {
                            Text(folio.take(8).uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily))
                            Text("$ts • ${draw?.name ?: ""}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = numbersSummary,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            modifier = Modifier.weight(1.4f)
                        )
                        Text(
                            text = com.example.data.repository.formatNetCurrency(first.currencyEnum.symbol, total),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (first.isVoided) RiskRed else RiskGreen,
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasPendingPayout = lines.any { it.prizePayoutStatusEnum == PrizePayoutStatus.PENDING_PAYOUT }
                        val totalPrize = lines.sumOf { it.prizeAmount }
                        val badgeText = when {
                            first.isVoided -> "ANULADO / REEMBOLSADO"
                            first.isPrizePaid || lines.any { it.prizePayoutStatusEnum == PrizePayoutStatus.PAID } -> "PREMIO PAGADO"
                            hasPendingPayout -> "PENDIENTE DE PAGO • ${com.example.data.repository.formatNetCordobas(totalPrize)}"
                            first.reprintCount > 0 -> "QR: ${first.qrCodeHash} • Reimp #${first.reprintCount}"
                            else -> "QR: ${first.qrCodeHash}"
                        }
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (hasPendingPayout) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                first.isVoided -> RiskRed
                                hasPendingPayout -> BurnishedGold
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        val panelContext = LocalContext.current
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!first.isVoided) {
                                TextButton(
                                    onClick = { viewModel.reprintTicketFolioAndPrint(panelContext, folio) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("reprint_folio_${folio.take(6)}")
                                ) {
                                    Text("Reimprimir")
                                }
                            }
                            if (canVoid) {
                                val actor = uiState.currentUser
                                val ticketBooth = uiState.scopedBooths.firstOrNull { it.id == first.boothId }
                                val nowMs = uiState.serverClock.currentServerMillis()
                                val tz = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
                                val ticketDateKey = RotatorAssignmentEngine.dayKeyOf(first.createdAt, tz)
                                val isBlockedByRotator = actor != null && actor.roleEnum == UserRole.SELLER && (
                                    (ticketBooth != null && RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
                                        seller = actor,
                                        booth = ticketBooth,
                                        assignments = uiState.rotatorBoothAssignments,
                                        draws = uiState.scopedDraws,
                                        serverNowMillis = nowMs,
                                        timeZone = tz
                                    ) != null) ||
                                        RotatorAssignmentEngine.findSellerDrawDenialByRotator(
                                            seller = actor,
                                            boothId = ticketBooth?.id ?: first.boothId,
                                            boothName = ticketBooth?.name ?: first.boothName,
                                            boothPermittedDrawIds = ticketBooth?.permittedDrawIds.orEmpty(),
                                            drawId = first.drawId,
                                            drawName = draw?.name.orEmpty(),
                                            targetDateKey = ticketDateKey,
                                            assignments = uiState.rotatorBoothAssignments,
                                            drawsById = drawMap,
                                            serverNowMillis = nowMs,
                                            timeZone = tz
                                        ) != null
                                    )
                                TextButton(
                                    enabled = !uiState.isBlockedByNoInternet && !isBlockedByRotator,
                                    onClick = { viewModel.voidTicketFolio(folio) },
                                    colors = ButtonDefaults.textButtonColors(contentColor = RiskRed),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("void_folio_${folio.take(6)}")
                                ) {
                                    Text(
                                        when {
                                            isBlockedByRotator -> "Bloq. Rotador"
                                            uiState.isBlockedByNoInternet -> "Sin internet"
                                            else -> "Anular"
                                        }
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
