package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Deselect
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material.icons.filled.TimerOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.BoothEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.DailyDrawRegistryEntity
import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.RotatorBoothAssignmentEntity
import com.example.data.local.TicketSaleEntity
import com.example.data.local.UserEntity
import com.example.data.repository.CartLineItem
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.DrawDateReplicationTarget
import com.example.data.repository.MultiDrawDirectInvoiceRequest
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.TicketReplicationEvaluator
import com.example.ui.components.formatMoney
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.BurnishedGoldLight
import com.example.ui.theme.CountdownVibrantOrange
import com.example.ui.theme.DeepInkText
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskGreenContainer
import com.example.ui.theme.RiskRed
import com.example.ui.theme.RiskRedContainer
import java.util.Calendar
import java.util.TimeZone

private data class AvailableDateDrawOption(
    val draw: DrawEntity,
    val targetDateKey: String,
    val targetDateMillis: Long,
    val dateDisplay: String,
    val remainingMillis: Long,
    val localPrizeCap: Double,
    val isCurrentPosDrawToday: Boolean
) {
    val selectionKey: String
        get() = "${draw.id}|$targetDateKey"

    fun toTarget(): DrawDateReplicationTarget = DrawDateReplicationTarget(
        draw = draw,
        targetDateKey = targetDateKey,
        targetDateMillis = targetDateMillis
    )
}

/**
 * Direct Multi-Draw & Future Dates POS Sales Modal.
 * Allows the seller to select other active draws today and/or draws on future dates after today,
 * add plays (same plays across multiple draws/dates OR distinct plays per draw/date), inspect
 * real-time rule/cap validation per invoice, and charge the combined total of ALL prepared invoices
 * in one atomic action (or charge an individual invoice).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiDrawFutureSalesDialog(
    currentUser: UserEntity,
    booth: BoothEntity,
    tenantBooths: List<BoothEntity>,
    rotatorAssignments: List<RotatorBoothAssignmentEntity>,
    currentSelectedDrawId: String,
    currentPosCart: List<CartLineItem>,
    tenantDraws: List<DrawEntity>,
    tenantNumberRules: List<NumberRuleEntity>,
    tenantTickets: List<TicketSaleEntity>,
    dailyRegistryEntries: List<DailyDrawRegistryEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
    globalOperationsPaused: Boolean,
    isInternetConnected: Boolean = true,
    selectedCustomer: CustomerEntity?,
    initialPaymentMethod: PaymentMethod,
    onConfirmMultiInvoices: (requests: List<MultiDrawDirectInvoiceRequest>, paymentMethod: PaymentMethod) -> Unit,
    onDismiss: () -> Unit
) {
    val todayStartMillis = remember(serverNowMillis / 60_000L, timeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, timeZone)
    }
    val tomorrowStartMillis = remember(todayStartMillis, timeZone.id) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStartMillis
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
    }
    val todayKey = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(todayStartMillis, timeZone)
    }
    val todayDisplay = remember(todayStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(todayStartMillis, timeZone)
    }
    val tomorrowKey = remember(tomorrowStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(tomorrowStartMillis, timeZone)
    }
    val tomorrowDisplay = remember(tomorrowStartMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(tomorrowStartMillis, timeZone)
    }

    val drawsById = remember(tenantDraws) { tenantDraws.associateBy { it.id } }
    val permittedDraws = remember(tenantDraws, booth) {
        val list = if (booth.permittedDrawIds.isNotEmpty()) {
            tenantDraws.filter { it.id in booth.permittedDrawIds }
        } else {
            tenantDraws
        }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(list)
    }

    fun buildAvailableDrawsForDate(targetStartMillis: Long): List<AvailableDateDrawOption> {
        val effectiveMillis = TicketReplicationEvaluator.resolveEffectiveSaleTimestampForDate(
            targetDateMillis = targetStartMillis,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(effectiveMillis, timeZone)
        if (dateKey < todayKey) return emptyList()
        val dateDisplay = DailyDrawRegistryBuilder.displayDateOf(effectiveMillis, timeZone)
        val isToday = dateKey == todayKey
        val registryForDate = dailyRegistryEntries
            .filter { it.drawDateKey == dateKey }
            .associateBy { it.drawId }

        return permittedDraws.mapNotNull { draw ->
            if (draw.isClosed || draw.isAutoBlocked) return@mapNotNull null
            if (isToday) {
                if (!RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)) {
                    return@mapNotNull null
                }
                if (!DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                        draw = draw,
                        serverNowMillis = serverNowMillis,
                        targetDateKey = dateKey,
                        timeZone = timeZone,
                        todayRegistryEntry = registryForDate[draw.id]
                    )
                ) {
                    return@mapNotNull null
                }
            } else {
                val reg = registryForDate[draw.id]
                if (reg != null && !reg.winningNumber.isNullOrBlank()) return@mapNotNull null
            }

            val auth = RotatorAssignmentEngine.authorizeUserSale(
                user = currentUser,
                preferredBooth = booth,
                draw = draw,
                targetDateKey = dateKey,
                tenantBooths = tenantBooths,
                assignments = rotatorAssignments,
                drawsById = drawsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            if (!auth.authorized) return@mapNotNull null

            val remainingMs = if (isToday) {
                RestrictedNumberValidator.remainingMillisUntilCutoff(draw, serverNowMillis, timeZone)
                    ?.coerceAtLeast(0L) ?: 0L
            } else {
                0L
            }
            AvailableDateDrawOption(
                draw = draw,
                targetDateKey = dateKey,
                targetDateMillis = effectiveMillis,
                dateDisplay = dateDisplay,
                remainingMillis = remainingMs,
                localPrizeCap = booth.localSalesCapForDraw(draw.id),
                isCurrentPosDrawToday = isToday && draw.id == currentSelectedDrawId
            )
        }
    }

    val todayOptions = remember(
        permittedDraws, dailyRegistryEntries, rotatorAssignments, serverNowMillis / 1_000L, todayStartMillis, timeZone.id
    ) {
        buildAvailableDrawsForDate(todayStartMillis)
    }
    val tomorrowOptions = remember(
        permittedDraws, dailyRegistryEntries, rotatorAssignments, serverNowMillis / 60_000L, tomorrowStartMillis, timeZone.id
    ) {
        buildAvailableDrawsForDate(tomorrowStartMillis)
    }

    val initialDateMillis = remember(booth.id) {
        val otherActiveToday = todayOptions.any { !it.isCurrentPosDrawToday }
        if (otherActiveToday || todayOptions.isNotEmpty()) todayStartMillis else tomorrowStartMillis
    }
    var activeDateMillis by remember(booth.id) { mutableStateOf(initialDateMillis) }
    var customDateMillis by remember(booth.id) { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val activeDateKey = remember(activeDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(activeDateMillis, timeZone)
    }
    val activeDateDisplay = remember(activeDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(activeDateMillis, timeZone)
    }
    val isViewingToday = activeDateKey == todayKey

    val activeDateOptions = remember(
        activeDateKey, activeDateMillis, todayOptions, tomorrowOptions,
        permittedDraws, dailyRegistryEntries, rotatorAssignments, serverNowMillis / 1_000L, timeZone.id
    ) {
        when (activeDateKey) {
            todayKey -> todayOptions
            tomorrowKey -> tomorrowOptions
            else -> buildAvailableDrawsForDate(activeDateMillis)
        }
    }

    // Checked target draws receiving newly added numbers
    var selectedTargetsByKey by remember(booth.id) {
        val initialOption = todayOptions.firstOrNull { !it.isCurrentPosDrawToday }
            ?: tomorrowOptions.firstOrNull()
            ?: todayOptions.firstOrNull()
        mutableStateOf(
            if (initialOption != null) mapOf(initialOption.selectionKey to initialOption.toTarget()) else emptyMap()
        )
    }

    // Prepared independent invoices keyed by "drawId|yyyy-MM-dd"
    var draftInvoicesByKey by remember(booth.id) {
        mutableStateOf<Map<String, MultiDrawDirectInvoiceRequest>>(emptyMap())
    }

    // Prune any today target that closed while the modal was open
    LaunchedEffect(todayOptions) {
        val openTodayKeys = todayOptions.map { it.selectionKey }.toSet()
        val prunedTargets = selectedTargetsByKey.filterValues { t ->
            t.targetDateKey != todayKey || t.selectionKey in openTodayKeys
        }
        if (prunedTargets.size != selectedTargetsByKey.size) {
            selectedTargetsByKey = prunedTargets
        }
    }

    var numberInput by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("10") }
    var inputFeedbackError by remember { mutableStateOf<String?>(null) }
    var paymentMethod by remember(booth.id) { mutableStateOf(initialPaymentMethod) }

    val chargeSummary = remember(
        draftInvoicesByKey,
        booth,
        tenantNumberRules,
        tenantTickets,
        dailyRegistryEntries,
        serverNowMillis / 1_000L,
        timeZone.id,
        globalOperationsPaused,
        selectedCustomer?.id
    ) {
        TicketReplicationEvaluator.evaluateDirectMultiInvoices(
            requests = draftInvoicesByKey.values.toList(),
            booth = booth,
            allTenantNumberRules = tenantNumberRules,
            allTenantTickets = tenantTickets,
            dailyRegistryEntries = dailyRegistryEntries,
            serverNowMillis = serverNowMillis,
            globalOperationsPaused = globalOperationsPaused,
            customer = selectedCustomer,
            timeZone = timeZone
        )
    }

    val addLinesToSelectedTargets: (List<CartLineItem>) -> Unit = { newLines ->
        if (selectedTargetsByKey.isEmpty()) {
            inputFeedbackError = "Seleccione al menos un sorteo y fecha arriba antes de agregar números."
        } else if (newLines.isEmpty()) {
            inputFeedbackError = "Ingrese uno o varios números (00-99 o rango 10-15) y un monto mayor a 0."
        } else {
            val nextDrafts = LinkedHashMap(draftInvoicesByKey)
            selectedTargetsByKey.values.forEach { target ->
                val existing = nextDrafts[target.selectionKey]
                val updatedItems = (existing?.items.orEmpty()) + newLines
                nextDrafts[target.selectionKey] = MultiDrawDirectInvoiceRequest(
                    draw = target.draw,
                    targetDateKey = target.targetDateKey,
                    targetDateMillis = target.targetDateMillis,
                    items = updatedItems
                )
            }
            draftInvoicesByKey = nextDrafts
            inputFeedbackError = null
        }
    }

    val activeTargetKeysOnDate = remember(selectedTargetsByKey, activeDateKey) {
        selectedTargetsByKey.values.count { it.targetDateKey == activeDateKey }
    }
    val allActiveDateOptionsSelected =
        activeDateOptions.isNotEmpty() && activeTargetKeysOnDate == activeDateOptions.size

    val countTodayBadge = remember(selectedTargetsByKey, draftInvoicesByKey, todayKey) {
        (selectedTargetsByKey.values.filter { it.targetDateKey == todayKey }.map { it.selectionKey } +
            draftInvoicesByKey.values.filter { it.targetDateKey == todayKey }.map { it.selectionKey }).distinct().size
    }
    val countTomorrowBadge = remember(selectedTargetsByKey, draftInvoicesByKey, tomorrowKey) {
        (selectedTargetsByKey.values.filter { it.targetDateKey == tomorrowKey }.map { it.selectionKey } +
            draftInvoicesByKey.values.filter { it.targetDateKey == tomorrowKey }.map { it.selectionKey }).distinct().size
    }
    val customKey = remember(customDateMillis, timeZone.id) {
        customDateMillis?.let { DailyDrawRegistryBuilder.dayKeyOf(it, timeZone) }
    }
    val countCustomBadge = remember(selectedTargetsByKey, draftInvoicesByKey, customKey) {
        if (customKey == null) 0
        else (selectedTargetsByKey.values.filter { it.targetDateKey == customKey }.map { it.selectionKey } +
            draftInvoicesByKey.values.filter { it.targetDateKey == customKey }.map { it.selectionKey }).distinct().size
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 580.dp)
                .heightIn(max = 780.dp)
                .testTag("multi_draw_future_sales_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Editorial Header
                Surface(color = MidnightNavy, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = BurnishedGold.copy(alpha = 0.22f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.EventRepeat,
                                            contentDescription = null,
                                            tint = BurnishedGoldLight,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = stringResource(R.string.pos_multi_draw_future_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Hoy $todayDisplay • ${booth.name}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGoldLight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("multi_draw_future_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar venta en otros sorteos y fechas",
                                    tint = Color.White
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(BurnishedGold)
                        )
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Seller Workflow Notice Banner
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = BurnishedGold.copy(alpha = 0.14f),
                        border = BorderStroke(1.25.dp, BurnishedGold.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multi_draw_workflow_notice_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = BurnishedGold.copy(alpha = 0.24f),
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = stringResource(R.string.pos_multi_draw_workflow_notice_title),
                                        tint = BurnishedGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.pos_multi_draw_workflow_notice_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.pos_multi_draw_workflow_notice_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }

                    // 1. Date & Active Draw Selection
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Seleccione Fecha y Sorteos Activos",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Fecha vista: $activeDateDisplay (${activeDateOptions.size} activo(s))",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (activeDateOptions.size > 1) {
                            FilledTonalButton(
                                onClick = {
                                    val nextMap = LinkedHashMap(selectedTargetsByKey)
                                    if (allActiveDateOptionsSelected) {
                                        activeDateOptions.forEach { nextMap.remove(it.selectionKey) }
                                    } else {
                                        activeDateOptions.forEach { opt ->
                                            nextMap[opt.selectionKey] = opt.toTarget()
                                        }
                                    }
                                    selectedTargetsByKey = nextMap
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .testTag("multi_draw_select_all_date_btn")
                            ) {
                                Icon(
                                    imageVector = if (allActiveDateOptionsSelected) Icons.Default.Deselect else Icons.Default.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (allActiveDateOptionsSelected) "Ninguno" else "Todos (${activeDateOptions.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Date Chips (Hoy / Mañana / Otra Fecha Futura)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = activeDateKey == todayKey,
                            onClick = { activeDateMillis = todayStartMillis },
                            label = {
                                Text(
                                    text = if (countTodayBadge > 0) "Hoy ($countTodayBadge)" else "Hoy",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("multi_draw_date_today_chip")
                        )
                        FilterChip(
                            selected = activeDateKey == tomorrowKey,
                            onClick = { activeDateMillis = tomorrowStartMillis },
                            label = {
                                Text(
                                    text = if (countTomorrowBadge > 0) "Mañana ($countTomorrowBadge)" else "Mañana",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("multi_draw_date_tomorrow_chip")
                        )
                        val customLabel = remember(customDateMillis, countCustomBadge, timeZone.id) {
                            val d = customDateMillis?.let { DailyDrawRegistryBuilder.displayDateOf(it, timeZone).take(5) }
                            when {
                                d != null && countCustomBadge > 0 -> "$d ($countCustomBadge)"
                                d != null -> d
                                else -> "Otra Fecha"
                            }
                        }
                        val isCustomActive = customDateMillis != null &&
                            activeDateKey != todayKey &&
                            activeDateKey != tomorrowKey
                        FilterChip(
                            selected = isCustomActive,
                            onClick = { showDatePicker = true },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Elegir fecha futura",
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = customLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("multi_draw_date_custom_chip")
                        )
                    }

                    // Active Draws on Viewed Date
                    if (activeDateOptions.isEmpty()) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.TimerOff, contentDescription = null, tint = RiskRed)
                                Text(
                                    text = "No hay sorteos activos disponibles para el $activeDateDisplay. Seleccione Mañana u Otra Fecha posterior.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeDateOptions.forEach { opt ->
                                val drawColor = Color(opt.draw.colorHex)
                                val isChecked = opt.selectionKey in selectedTargetsByKey
                                val queuedInvoice = draftInvoicesByKey[opt.selectionKey]
                                val countdownLabel = RestrictedNumberValidator.formatCountdownHms(opt.remainingMillis)

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isChecked) drawColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    border = BorderStroke(
                                        width = if (isChecked) 2.dp else 1.dp,
                                        color = if (isChecked) drawColor else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedTargetsByKey = if (isChecked) {
                                                selectedTargetsByKey - opt.selectionKey
                                            } else {
                                                selectedTargetsByKey + (opt.selectionKey to opt.toTarget())
                                            }
                                        }
                                        .testTag("multi_draw_option_${opt.draw.id}_${opt.targetDateKey}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                selectedTargetsByKey = if (checked) {
                                                    selectedTargetsByKey + (opt.selectionKey to opt.toTarget())
                                                } else {
                                                    selectedTargetsByKey - opt.selectionKey
                                                }
                                            }
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(drawColor)
                                                    )
                                                    Text(
                                                        text = opt.draw.name,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (opt.isCurrentPosDrawToday) {
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                                            shape = RoundedCornerShape(4.dp)
                                                        ) {
                                                            Text(
                                                                text = "Actual",
                                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    color = if (isViewingToday) CountdownVibrantOrange else ImperialTeal,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = if (isViewingToday) {
                                                            "${opt.draw.cutoffTime} • $countdownLabel"
                                                        } else {
                                                            "${opt.dateDisplay.take(5)} • ${opt.draw.cutoffTime}"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Tope local: ${formatMoney(opt.localPrizeCap)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (queuedInvoice != null && queuedInvoice.items.isNotEmpty()) {
                                                    Text(
                                                        text = "${queuedInvoice.items.size} lín. • ${formatMoney(queuedInvoice.invoiceTotal)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = RiskGreen
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Show checked targets from other dates so multi-date selection is always visible
                    val checkedOtherDates = remember(selectedTargetsByKey, activeDateKey) {
                        selectedTargetsByKey.values
                            .filter { it.targetDateKey != activeDateKey }
                            .sortedWith(compareBy<DrawDateReplicationTarget> { it.targetDateKey }.thenBy { it.draw.cutoffTime })
                    }
                    if (checkedOtherDates.isNotEmpty()) {
                        Surface(
                            color = ImperialTeal.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "También marcados en otras fechas (${checkedOtherDates.size}):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ImperialTeal
                                )
                                checkedOtherDates.forEach { t ->
                                    val disp = DailyDrawRegistryBuilder.displayDateOf(t.targetDateMillis, timeZone)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "• ${t.draw.name} • $disp (${t.draw.cutoffTime})",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        TextButton(
                                            onClick = { selectedTargetsByKey = selectedTargetsByKey - t.selectionKey },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.heightIn(min = 32.dp)
                                        ) {
                                            Text("Quitar", style = MaterialTheme.typography.labelSmall, color = RiskRed)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Add Numbers & Amounts to Checked Target Draw(s)
                    OutlinedCard(
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("multi_draw_entry_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "2. Agregar Números (${selectedTargetsByKey.size} marcado(s))",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ImperialTeal
                                )
                                if (currentPosCart.isNotEmpty()) {
                                    FilledTonalButton(
                                        onClick = { addLinesToSelectedTargets(currentPosCart) },
                                        enabled = selectedTargetsByKey.isNotEmpty(),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .testTag("multi_draw_import_pos_cart_btn")
                                    ) {
                                        Text(
                                            text = "Usar carrito (${currentPosCart.size})",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = numberInput,
                                    onValueChange = {
                                        numberInput = it
                                        inputFeedbackError = null
                                    },
                                    label = { Text("Nº (ej: 15 o 10-12)") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                    modifier = Modifier
                                        .weight(1.15f)
                                        .testTag("multi_draw_number_input")
                                )
                                OutlinedTextField(
                                    value = amountInput,
                                    onValueChange = { raw ->
                                        amountInput = raw.filter { it.isDigit() || it == '.' }
                                        inputFeedbackError = null
                                    },
                                    label = { Text("Monto C$") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(0.85f)
                                        .testTag("multi_draw_amount_input")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf("5", "10", "20", "50", "100").forEach { preset ->
                                    Surface(
                                        color = if (amountInput == preset) ImperialTeal else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { amountInput = preset }
                                    ) {
                                        Text(
                                            text = "C$$preset",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (amountInput == preset) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                Button(
                                    onClick = {
                                        val parsedNums = RestrictedNumberValidator.parseQuickEntryNumbers(numberInput)
                                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                                        if (parsedNums.isEmpty() || amt <= 0.0) {
                                            inputFeedbackError = "Ingrese número(s) válidos (00-99, lista 05,14 o rango 10-15) y monto mayor a 0."
                                        } else {
                                            addLinesToSelectedTargets(parsedNums.map { CartLineItem(it, amt) })
                                            numberInput = ""
                                        }
                                    },
                                    enabled = selectedTargetsByKey.isNotEmpty(),
                                    colors = com.example.ui.components.createActionButtonColors(),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("multi_draw_add_line_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Agregar", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!inputFeedbackError.isNullOrBlank()) {
                                Text(
                                    text = inputFeedbackError!!,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // 3. Prepared Invoices List (with individual remove/charge + live validation)
                    if (chargeSummary.evaluatedInvoices.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "3. Facturas Listas para Cobrar (${chargeSummary.totalInvoicesCount})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(
                                onClick = { draftInvoicesByKey = emptyMap() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("multi_draw_clear_all_invoices_btn")
                            ) {
                                Text("Limpiar todo", style = MaterialTheme.typography.labelSmall, color = RiskRed)
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            chargeSummary.evaluatedInvoices.forEachIndexed { index, eval ->
                                val rawReq = draftInvoicesByKey[eval.selectionKey]
                                val rawItems = rawReq?.items.orEmpty()
                                val invoiceSubtotal = rawItems.sumOf { it.amount }
                                val drawColor = Color(eval.draw.colorHex)

                                OutlinedCard(
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = if (eval.isEligible) drawColor.copy(alpha = 0.65f) else RiskRed
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("multi_draw_invoice_card_${eval.draw.id}_${eval.drawDateKey}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(drawColor)
                                                )
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Factura ${index + 1} • ${eval.draw.name}",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${eval.drawDateDisplay} • Cierre ${eval.cutoffTime} • ${rawItems.size} línea(s)",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = formatMoney(invoiceSubtotal),
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = ImperialTeal
                                                )
                                                IconButton(
                                                    onClick = { draftInvoicesByKey = draftInvoicesByKey - eval.selectionKey },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "Quitar factura",
                                                        tint = RiskRed,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        // Line Chips (tap × to remove an individual number line)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            rawItems.forEachIndexed { lineIdx, item ->
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                                    ) {
                                                        Text(
                                                            text = "#${item.number.padStart(2, '0')} ${formatMoney(item.amount)}",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        )
                                                        Spacer(Modifier.width(4.dp))
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Quitar número ${item.number}",
                                                            tint = RiskRed,
                                                            modifier = Modifier
                                                                .size(16.dp)
                                                                .clip(CircleShape)
                                                                .clickable {
                                                                    val remaining = rawItems.filterIndexed { i, _ -> i != lineIdx }
                                                                    draftInvoicesByKey = if (remaining.isEmpty()) {
                                                                        draftInvoicesByKey - eval.selectionKey
                                                                    } else if (rawReq != null) {
                                                                        draftInvoicesByKey + (eval.selectionKey to rawReq.copy(items = remaining))
                                                                    } else {
                                                                        draftInvoicesByKey
                                                                    }
                                                                }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        // Live Validation Status + Optional Single-Invoice Quick Charge
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (eval.isEligible) Icons.Default.CheckCircle else Icons.Default.Block,
                                                    contentDescription = null,
                                                    tint = if (eval.isEligible) RiskGreen else RiskRed,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = eval.validationMessage,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (eval.isEligible) RiskGreen else RiskRed,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            if (chargeSummary.totalInvoicesCount > 1 && eval.isEligible && isInternetConnected && rawReq != null) {
                                                TextButton(
                                                    onClick = {
                                                        onConfirmMultiInvoices(listOf(rawReq), paymentMethod)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier.heightIn(min = 34.dp)
                                                ) {
                                                    Text(
                                                        text = "Cobrar sola",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ImperialTeal
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Combined Total Charge Summary Card
                        ElevatedCard(
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = RiskGreenContainer.copy(alpha = 0.65f)
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("multi_draw_grand_total_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        tint = RiskGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Cobro Total de Todas las Facturas",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Facturas a emitir:", style = MaterialTheme.typography.bodySmall, color = DeepInkText)
                                    Text(
                                        text = "${chargeSummary.totalInvoicesCount} factura(s) (${chargeSummary.totalLinesCount} líneas)",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = DeepInkText
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Fechas:", style = MaterialTheme.typography.bodySmall, color = DeepInkText)
                                    Text(
                                        text = chargeSummary.dateDisplay,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = DeepInkText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (chargeSummary.totalInvoicesCount > 1) {
                                    Surface(
                                        color = ImperialTeal.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Print,
                                                contentDescription = null,
                                                tint = ImperialTeal,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Se emitirán e imprimirán ${chargeSummary.totalInvoicesCount} facturas independientes cobrando el total acumulado.",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = DeepInkText
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = RiskGreen.copy(alpha = 0.55f))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "TOTAL A COBRAR",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = DeepInkText
                                        )
                                        Text(
                                            text = "Suma total en Córdobas (C$)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepInkText.copy(alpha = 0.78f)
                                        )
                                    }
                                    Text(
                                        text = formatMoney(chargeSummary.grandTotalToCharge),
                                        style = MaterialTheme.typography.headlineSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = RiskGreen,
                                        modifier = Modifier.testTag("multi_draw_grand_total_value")
                                    )
                                }

                                // Payment Method Selector
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PaymentMethod.entries.forEach { method ->
                                        FilterChip(
                                            selected = paymentMethod == method,
                                            onClick = { paymentMethod = method },
                                            label = {
                                                Text(
                                                    text = method.labelEs,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("multi_draw_pay_${method.name}")
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Friendly Empty Queue Hint
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ShoppingCartCheckout,
                                    contentDescription = null,
                                    tint = ImperialTeal,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "Marque uno o varios sorteos (hoy o fechas futuras) y agregue números para armar sus facturas y cobrar el total junto.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Bottom Pinned Checkout Bar
                HorizontalDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isInternetConnected) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.WifiOff, contentDescription = null, tint = RiskRed, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.internet_sale_blocked_msg),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    } else if (chargeSummary.invalidInvoicesCount > 0) {
                        Text(
                            text = "Corrija o quite las ${chargeSummary.invalidInvoicesCount} factura(s) con error antes de cobrar el total.",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val canChargeAll = isInternetConnected && chargeSummary.allValid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 50.dp)
                                .testTag("multi_draw_future_cancel_btn")
                        ) {
                            Text("Cerrar")
                        }
                        Button(
                            enabled = canChargeAll,
                            onClick = {
                                val orderedRequests = chargeSummary.evaluatedInvoices.mapNotNull { eval ->
                                    draftInvoicesByKey[eval.selectionKey]
                                }
                                if (orderedRequests.isNotEmpty()) {
                                    onConfirmMultiInvoices(orderedRequests, paymentMethod)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isInternetConnected) RiskGreen else RiskRed
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("multi_draw_charge_all_btn")
                        ) {
                            Icon(
                                imageVector = if (isInternetConnected) Icons.Default.ReceiptLong else Icons.Default.WifiOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    !isInternetConnected -> "Sin Internet"
                                    chargeSummary.totalInvoicesCount > 1 ->
                                        "Cobrar Total (${chargeSummary.totalInvoicesCount}) • ${formatMoney(chargeSummary.grandTotalToCharge)}"
                                    chargeSummary.totalInvoicesCount == 1 ->
                                        "Cobrar Factura • ${formatMoney(chargeSummary.grandTotalToCharge)}"
                                    else -> "Cobrar Todas las Facturas"
                                },
                                fontWeight = FontWeight.Bold,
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
        val todayUtcMillis = remember(todayStartMillis) {
            SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(todayStartMillis)
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(
                customDateMillis ?: tomorrowStartMillis
            ),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    return utcTimeMillis >= todayUtcMillis
                }
            }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            val pickedLocal = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            val pickedKey = DailyDrawRegistryBuilder.dayKeyOf(pickedLocal, timeZone)
                            if (pickedKey >= todayKey) {
                                if (pickedKey != todayKey && pickedKey != tomorrowKey) {
                                    customDateMillis = pickedLocal
                                }
                                activeDateMillis = pickedLocal
                            }
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("multi_draw_date_picker_ok")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = "Seleccionar fecha de sorteo (hoy o futura)",
                        modifier = Modifier.padding(start = 24.dp, top = 16.dp)
                    )
                }
            )
        }
    }
}
