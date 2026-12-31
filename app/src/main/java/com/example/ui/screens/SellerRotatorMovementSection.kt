package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Seller dropdown module ("Rotador") allowing the booth's titular Seller to inspect strictly
 * per-day Rotator movement in their assigned booth, inspect winning tickets paid by the Rotator,
 * preview & print the official daily handover report (Total Sales - Prizes Paid by Rotator),
 * review the full action audit log (sales, prize payouts, deleted tickets), and browse the
 * internal historical registry of dates & draws worked by Rotators.
 */
fun LazyListScope.sellerRotatorMovementItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    user: UserEntity,
    myBooth: BoothEntity?,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    item(key = "seller_rotator_movement_root") {
        val context = LocalContext.current
        if (myBooth == null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_rotator_no_booth_notice")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "No tienes un puesto asignado para consultar movimientos de rotador.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } else {
            RotatorDailyReportSectionContent(
                booth = myBooth,
                uiState = uiState,
                requestedByLabel = "${user.fullName} (${user.roleEnum.labelEs})",
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                onPrintDocument = { doc ->
                    viewModel.printGeneralReport(
                        printContext = context,
                        title = doc.title,
                        subtitle = doc.subtitle,
                        lines = doc.lines,
                        footer = doc.footer
                    )
                }
            )
        }
    }
}

/**
 * Full-screen modal wrapper used by the Administrator (and Executive) from the Booths management
 * screen to view and print the exact same per-day Rotator handover report for any booth.
 */
@Composable
fun AdminRotatorDailyReportDialog(
    booth: BoothEntity,
    uiState: MainUiState,
    actor: UserEntity,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onPrintDocument: (PrintableDailyHandoverDocument) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.92f)
                .testTag("admin_rotator_daily_report_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = MidnightNavy, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Reporte Diario de Rotador",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = CrispWhiteSurface
                            )
                            Text(
                                text = "${booth.name} (${booth.displayBoothCode}) • Vista Administrativa",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrispWhiteSurface.copy(alpha = 0.85f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_admin_rotator_report_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar reporte de rotador",
                                tint = CrispWhiteSurface
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "admin_rotator_report_body") {
                        RotatorDailyReportSectionContent(
                            booth = booth,
                            uiState = uiState,
                            requestedByLabel = "${actor.fullName} (${actor.roleEnum.labelEs})",
                            serverNowMillis = serverNowMillis,
                            timeZone = timeZone,
                            onPrintDocument = onPrintDocument
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RotatorDailyReportSectionContent(
    booth: BoothEntity,
    uiState: MainUiState,
    requestedByLabel: String,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onPrintDocument: (PrintableDailyHandoverDocument) -> Unit
) {
    val context = LocalContext.current
    val todayKey = remember(serverNowMillis, timeZone.id) {
        RotatorMovementReportEngine.dayKeyOf(serverNowMillis, timeZone)
    }
    val yesterdayKey = remember(serverNowMillis, timeZone.id) {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            add(Calendar.DAY_OF_MONTH, -1)
        }
        RotatorMovementReportEngine.dayKeyOf(cal.timeInMillis, timeZone)
    }

    var selectedDateKey by remember(booth.id) { mutableStateOf(todayKey) }
    var selectedRotatorId by remember(booth.id, selectedDateKey) { mutableStateOf<String?>(null) }
    var showPrintPreviewDialog by remember { mutableStateOf(false) }
    var inspectingPaidTicket by remember { mutableStateOf<RotatorPaidWinningTicketDetail?>(null) }
    var showAllActions by remember { mutableStateOf(false) }

    val dayCandidates = remember(
        booth.id,
        selectedDateKey,
        uiState.tickets,
        uiState.winningNumberSales,
        uiState.deletedTicketReports,
        uiState.users,
        uiState.rotatorBoothAssignments,
        timeZone.id
    ) {
        RotatorMovementReportEngine.listRotatorsWithMovementOnDay(
            booth = booth,
            targetDateKey = selectedDateKey,
            tickets = uiState.tickets,
            winningNumberSales = uiState.winningNumberSales,
            deletedTicketReports = uiState.deletedTicketReports,
            users = uiState.users,
            assignments = uiState.rotatorBoothAssignments,
            timeZone = timeZone
        )
    }

    // Default automatically to the first rotator with movement on the selected day (if only 1, lock cleanly)
    val effectiveRotatorId = remember(selectedRotatorId, dayCandidates) {
        when {
            selectedRotatorId != null && dayCandidates.any { it.rotatorId == selectedRotatorId } -> selectedRotatorId
            dayCandidates.size == 1 -> dayCandidates.first().rotatorId
            else -> selectedRotatorId
        }
    }

    val dailyReport = remember(
        booth.id,
        selectedDateKey,
        effectiveRotatorId,
        uiState.tickets,
        uiState.winningNumberSales,
        uiState.deletedTicketReports,
        uiState.draws,
        uiState.users,
        uiState.rotatorBoothAssignments,
        timeZone.id
    ) {
        RotatorMovementReportEngine.buildDailyHandoverReport(
            booth = booth,
            targetDateKey = selectedDateKey,
            targetRotatorId = effectiveRotatorId,
            tickets = uiState.tickets,
            winningNumberSales = uiState.winningNumberSales,
            deletedTicketReports = uiState.deletedTicketReports,
            draws = uiState.draws,
            users = uiState.users,
            assignments = uiState.rotatorBoothAssignments,
            timeZone = timeZone
        )
    }

    val historicalShifts = remember(
        booth.id,
        uiState.tickets,
        uiState.winningNumberSales,
        uiState.draws,
        uiState.users,
        uiState.rotatorBoothAssignments,
        timeZone.id
    ) {
        RotatorMovementReportEngine.buildBoothRotatorHistoricalRegistry(
            booth = booth,
            tickets = uiState.tickets,
            winningNumberSales = uiState.winningNumberSales,
            draws = uiState.draws,
            users = uiState.users,
            assignments = uiState.rotatorBoothAssignments,
            timeZone = timeZone
        )
    }

    val printableDoc = remember(dailyReport, uiState.systemPrefs.customBrandName, requestedByLabel, timeZone.id) {
        RotatorMovementReportEngine.formatPrintableDailyHandoverReport(
            report = dailyReport,
            brandName = uiState.systemPrefs.customBrandName,
            requestedByLabel = requestedByLabel,
            timeZone = timeZone
        )
    }

    val openSingleDayPicker = {
        val parts = selectedDateKey.split("-")
        val initYear = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance(timeZone).get(Calendar.YEAR)
        val initMonth = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val initDay = parts.getOrNull(2)?.toIntOrNull() ?: 1
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                selectedDateKey = "%04d-%02d-%02d".format(Locale.US, year, month + 1, dayOfMonth)
                selectedRotatorId = null
            },
            initYear,
            initMonth,
            initDay
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rotator_daily_movement_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Movimiento de Rotador (Solo por Día)",
            subtitle = "${booth.name} (${booth.displayBoothCode}) • Control diario de ventas, premios pagados, entrega y auditoría"
        )

        // 1. Strict Single-Day Selector + Optional Rotator Filter
        SystemTitledPanel(
            title = "Seleccionar Día del Reporte",
            icon = Icons.Default.CalendarToday,
            headerColor = ImperialTeal,
            bodySpacing = 10.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedDateKey == todayKey,
                    onClick = {
                        selectedDateKey = todayKey
                        selectedRotatorId = null
                    },
                    label = { Text("Hoy (${RotatorMovementReportEngine.displayDateKey(todayKey)})") },
                    modifier = Modifier.testTag("rotator_day_today_chip")
                )
                FilterChip(
                    selected = selectedDateKey == yesterdayKey,
                    onClick = {
                        selectedDateKey = yesterdayKey
                        selectedRotatorId = null
                    },
                    label = { Text("Ayer") },
                    modifier = Modifier.testTag("rotator_day_yesterday_chip")
                )
                OutlinedButton(
                    onClick = openSingleDayPicker,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("rotator_pick_single_day_btn")
                ) {
                    Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Fecha: ${dailyReport.displayDate}",
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (dayCandidates.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Rotadores con actividad el ${dailyReport.displayDate}:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = effectiveRotatorId == null,
                            onClick = { selectedRotatorId = null },
                            label = { Text("Todos (${dayCandidates.size})") }
                        )
                        dayCandidates.forEach { cand ->
                            FilterChip(
                                selected = effectiveRotatorId == cand.rotatorId,
                                onClick = { selectedRotatorId = cand.rotatorId },
                                label = { Text(cand.rotatorName) },
                                modifier = Modifier.testTag("rotator_candidate_${cand.rotatorId}")
                            )
                        }
                    }
                }
            } else if (dayCandidates.size == 1) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ImperialTeal.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = ImperialTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Rotador del día: ${dayCandidates.first().rotatorName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = ImperialTeal
                        )
                    }
                }
            }
        }

        // 2. Daily Handover Summary Card ("Reporte de Entrega")
        SystemTitledPanel(
            title = "Reporte de Entrega • ${dailyReport.displayDate}",
            icon = Icons.Default.ReceiptLong,
            headerColor = MidnightNavy,
            bodySpacing = 12.dp
        ) {
            if (!dailyReport.hasAnyMovement) {
                Text(
                    text = "No se registran ventas, pagos de premios ni eliminaciones de boletos por usuarios rotadores en '${booth.name}' para el ${dailyReport.displayDate}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("rotator_day_empty_state")
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RotatorMetricTile(
                        label = "Total Vendido",
                        value = com.example.data.repository.formatNetCordobas(dailyReport.totalSales),
                        subLabel = "${dailyReport.totalSoldTicketsCount} boletos • ${dailyReport.salesByDraw.size} sorteos",
                        accent = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    RotatorMetricTile(
                        label = "Premios Pagados",
                        value = "-${com.example.data.repository.formatNetCordobas(abs(dailyReport.totalPrizesPaid))}",
                        subLabel = "${dailyReport.paidWinningTickets.size} boleto(s) pagado(s)",
                        accent = RiskRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Highlighted Net Handover Amount = Total Sales - Prizes Paid
                val isPositiveHandover = dailyReport.netDeliverable >= 0.0
                val netColor = if (isPositiveHandover) MidnightNavy else RiskAmber
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = netColor.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotator_net_handover_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isPositiveHandover) {
                                    "NETO A ENTREGAR (VENTA − PREMIOS)"
                                } else {
                                    "SALDO A FAVOR DEL ROTADOR"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = netColor
                            )
                            Text(
                                text = "Rotador: ${dailyReport.rotatorName} • Día ${dailyReport.displayDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = com.example.data.repository.formatNetCordobas(abs(dailyReport.netDeliverable)),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = netColor
                        )
                    }
                }

                // Actions: Preview & Print Daily Handover Report
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showPrintPreviewDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_preview_handover_btn")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ver Reporte", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = { onPrintDocument(printableDoc) },
                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_print_handover_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Imprimir Entrega", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }

        // 3. Sales Breakdown by Draw (Venta por Sorteo)
        if (dailyReport.salesByDraw.isNotEmpty()) {
            SystemTitledPanel(
                title = "Venta por Sorteo (${dailyReport.salesByDraw.size})",
                icon = Icons.Default.ConfirmationNumber,
                headerColor = MaterialTheme.colorScheme.primary,
                bodySpacing = 8.dp
            ) {
                dailyReport.salesByDraw.forEachIndexed { idx, drawRow ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(drawRow.drawColorHex))
                            )
                            Column {
                                Text(
                                    text = drawRow.drawName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${drawRow.ticketCount} boleto(s) • ${drawRow.playCount} jugada(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = com.example.data.repository.formatNetCordobas(drawRow.totalSold),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TOTAL VENTA DEL DÍA",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = com.example.data.repository.formatNetCordobas(dailyReport.totalSales),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskGreen
                    )
                }
            }
        }

        // 4. Winning Tickets Paid by the Rotator on this Day (Clickable to inspect details!)
        SystemTitledPanel(
            title = "Boletos Pagados por el Rotador (${dailyReport.paidWinningTickets.size})",
            icon = Icons.Default.EmojiEvents,
            headerColor = RiskAmber,
            bodySpacing = 8.dp
        ) {
            if (dailyReport.paidWinningTickets.isEmpty()) {
                Text(
                    text = "El rotador no registró pagos de boletos ganadores el ${dailyReport.displayDate}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Pulsa sobre cualquier boleto para ver su detalle completo. Cada premio pagado se deduce automáticamente de la venta diaria del rotador.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                dailyReport.paidWinningTickets.forEachIndexed { idx, paid ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { inspectingPaidTicket = paid }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .testTag("rotator_paid_ticket_${paid.shortFolio}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "#${paid.shortFolio} • ${paid.drawName} (Nº ${paid.winningNumber})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Pagado ${RotatorMovementReportEngine.formatTimeOfDay(paid.paidAt, timeZone)} • Apostado ${com.example.data.repository.formatNetCordobas(paid.betAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "-${com.example.data.repository.formatNetCordobas(abs(paid.prizePaidAmount))}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Ver detalle del boleto pagado",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "TOTAL PREMIOS PAGADOS (${dailyReport.paidWinningTickets.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "-${com.example.data.repository.formatNetCordobas(abs(dailyReport.totalPrizesPaid))}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            }
        }

        // 5. Complete Daily Action Audit Log (Sales, Prize Payouts, Deleted/Voided Tickets)
        if (dailyReport.activityLog.isNotEmpty()) {
            val visibleLog = if (showAllActions) dailyReport.activityLog else dailyReport.activityLog.take(12)
            SystemTitledPanel(
                title = "Auditoría de Acciones del Rotador (${dailyReport.activityLog.size})",
                icon = Icons.Default.History,
                headerColor = Color(0xFF455A64),
                bodySpacing = 8.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = {},
                        label = { Text("Ventas: ${dailyReport.totalSoldTicketsCount}") }
                    )
                    AssistChip(
                        onClick = {},
                        label = { Text("Pagos: ${dailyReport.paidWinningTickets.size}") }
                    )
                    AssistChip(
                        onClick = {},
                        label = { Text("Eliminados: ${dailyReport.voidedTicketsCount}") }
                    )
                }

                visibleLog.forEachIndexed { idx, entry ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val badgeColor = when (entry.type) {
                        RotatorActivityType.SALE -> RiskGreen
                        RotatorActivityType.PRIZE_PAYOUT -> RiskAmber
                        RotatorActivityType.TICKET_VOID -> RiskRed
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = entry.type.labelEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "${entry.drawName} • #${entry.folioShort}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = entry.summary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "${RotatorMovementReportEngine.formatTimeOfDay(entry.timestamp, timeZone)}${if (entry.detailNote.isNotBlank()) " • ${entry.detailNote}" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (entry.type) {
                                RotatorActivityType.SALE -> "+${com.example.data.repository.formatNetCordobas(abs(entry.amount))}"
                                RotatorActivityType.PRIZE_PAYOUT -> "-${com.example.data.repository.formatNetCordobas(abs(entry.amount))}"
                                RotatorActivityType.TICKET_VOID -> com.example.data.repository.formatNetCordobas(entry.amount)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = badgeColor
                        )
                    }
                }

                if (dailyReport.activityLog.size > 12) {
                    TextButton(
                        onClick = { showAllActions = !showAllActions },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            if (showAllActions) "Mostrar menos" else "Ver todas las acciones (${dailyReport.activityLog.size})"
                        )
                    }
                }
            }
        }

        // 6. Internal Historical Registry of Dates & Draws Sold by Rotators in This Booth
        SystemTitledPanel(
            title = "Registro Interno: Sorteos y Fechas del Rotador (${historicalShifts.size})",
            icon = Icons.Default.EventNote,
            headerColor = Color(0xFF5C6BC0),
            bodySpacing = 8.dp
        ) {
            if (historicalShifts.isEmpty()) {
                Text(
                    text = "Aún no existen sorteos registrados por un usuario rotador en este puesto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Toca cualquier registro para abrir el reporte diario de entrega de esa fecha.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                historicalShifts.take(30).forEachIndexed { idx, row ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedDateKey = row.dateKey
                                selectedRotatorId = row.rotatorId
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                            .testTag("rotator_history_row_${row.dateKey}_${row.drawId}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(row.drawColorHex))
                                )
                                Text(
                                    text = "${row.displayDate} • ${row.drawName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Rotador: ${row.rotatorName} • ${row.ticketCount} bol.${if (row.prizesPaidCount > 0) " • ${row.prizesPaidCount} premio(s) pagado(s)" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = com.example.data.repository.formatNetCordobas(row.totalSold),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            if (row.prizesPaidAmount > 0.0) {
                                Text(
                                    text = "Pagó -${com.example.data.repository.formatNetCordobas(abs(row.prizesPaidAmount))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Paid Winning Ticket Detail Dialog
    val detailTicket = inspectingPaidTicket
    if (detailTicket != null) {
        AlertDialog(
            onDismissRequest = { inspectingPaidTicket = null },
            icon = { Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = RiskAmber) },
            title = { Text("Boleto Pagado #${detailTicket.shortFolio}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sorteo: ${detailTicket.drawName}", fontWeight = FontWeight.Bold)
                    Text("Fecha del sorteo: ${detailTicket.drawDateDisplay}")
                    Text("Número ganador: ${detailTicket.winningNumber}", color = RiskGreen, fontWeight = FontWeight.ExtraBold)
                    Text("Números jugados: ${detailTicket.numbersSummary}")
                    Text("Monto apostado: ${com.example.data.repository.formatNetCordobas(detailTicket.betAmount)}")
                    HorizontalDivider()
                    Text(
                        text = "Premio pagado por rotador: ${com.example.data.repository.formatNetCordobas(detailTicket.prizePaidAmount)}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                    Text("Hora del pago: ${RotatorMovementReportEngine.formatTimeOfDay(detailTicket.paidAt, timeZone)}")
                    Text("Vendedor original del boleto: ${detailTicket.originalSellerName}")
                    if (detailTicket.paidNote.isNotBlank()) {
                        Text("Nota: ${detailTicket.paidNote}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { inspectingPaidTicket = null }) {
                    Text("Cerrar")
                }
            }
        )
    }

    // Printable Daily Handover Preview Dialog
    if (showPrintPreviewDialog) {
        AlertDialog(
            onDismissRequest = { showPrintPreviewDialog = false },
            icon = { Icon(Icons.Default.Print, contentDescription = null, tint = ImperialTeal) },
            title = { Text("Vista Previa • Entrega Diaria", fontWeight = FontWeight.Bold) },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = printableDoc.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = printableDoc.subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.height(6.dp))
                        printableDoc.lines.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrintPreviewDialog = false
                        onPrintDocument(printableDoc)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Imprimir Ahora")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPrintPreviewDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun RotatorMetricTile(
    label: String,
    value: String,
    subLabel: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.10f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
