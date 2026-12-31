package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// =========================================================================
// TAB 1: RESUMEN RRHH (KPIs + Ficha Completa + Prestaciones + Asist./Eval.)
// =========================================================================
fun LazyListScope.hrRotatorOverviewTabItems(
    report: HrRotatorFullDetailReport,
    timeZone: TimeZone,
    onJumpToTab: (HrRotatorDetailTab) -> Unit
) {
    val rot = report.rotator
    val pay = report.payBreakdown
    val ben = report.benefitsAccrual

    // 2x3 Executive KPI Grid
    item {
        SystemTitledPanel(
            title = "Resumen Operativo y Financiero (${report.dateRangeDisplayLabel})",
            headerColor = MaterialTheme.colorScheme.primary
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorDetailKpiTile(
                        label = "Puestos Pendientes",
                        value = "${report.pendingAssignments.size}",
                        accent = if (report.pendingAssignments.isNotEmpty()) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { onJumpToTab(HrRotatorDetailTab.ASSIGNMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                    RotatorDetailKpiTile(
                        label = "Puestos Finalizados",
                        value = "${report.completedAssignments.size}",
                        accent = RiskGreen,
                        onClick = { onJumpToTab(HrRotatorDetailTab.ASSIGNMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorDetailKpiTile(
                        label = "Sorteos Vendidos",
                        value = "${pay.drawsSoldCount} (${pay.workedDaysCount}d)",
                        accent = ImperialTeal,
                        onClick = { onJumpToTab(HrRotatorDetailTab.DRAWS) },
                        modifier = Modifier.weight(1f)
                    )
                    RotatorDetailKpiTile(
                        label = "Pago Generado",
                        value = formatMoney(pay.totalGrossPayGenerated),
                        accent = RiskGreen,
                        isMono = true,
                        onClick = { onJumpToTab(HrRotatorDetailTab.PAYMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorDetailKpiTile(
                        label = "Cuotas Préstamo",
                        value = if (pay.totalLoanInstallmentsToDeduct > 0.005) "-${formatMoney(pay.totalLoanInstallmentsToDeduct)}" else "C$ 0.00",
                        accent = if (pay.totalLoanInstallmentsToDeduct > 0.005) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        isMono = true,
                        onClick = { onJumpToTab(HrRotatorDetailTab.LOANS) },
                        modifier = Modifier.weight(1f)
                    )
                    RotatorDetailKpiTile(
                        label = "Neto Estimado",
                        value = formatMoney(pay.estimatedNetPayAfterLoans),
                        accent = MaterialTheme.colorScheme.primary,
                        isMono = true,
                        onClick = { onJumpToTab(HrRotatorDetailTab.PAYMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Complete HR Profile Card
    item {
        SystemTitledPanel(
            title = "Expediente RRHH del Rotador",
            headerColor = if (pay.isCommission) ImperialTeal else InfoBlue
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HrKeyValueRow("Nombre Completo", rot.fullName, boldValue = true)
                HrKeyValueRow("Usuario", "@${rot.username}")
                HrKeyValueRow("Cédula / ID", rot.idNumber.ifBlank { "No registrada" })
                HrKeyValueRow("WhatsApp", rot.whatsappContact.ifBlank { "No registrado" })
                HrKeyValueRow("Administrador Asignado", report.assignedAdminName, boldValue = true)
                if (rot.assignedRaffleName.isNotBlank()) {
                    HrKeyValueRow("Rifa Oficial", rot.assignedRaffleName)
                }
                HrKeyValueRow("Fecha de Ingreso", "${report.hireDateLabel} (${report.tenureLabel})")
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                HrKeyValueRow(
                    label = "Régimen Salarial",
                    value = pay.compensationSummaryLabel,
                    valueColor = if (pay.isCommission) ImperialTeal else InfoBlue,
                    boldValue = true
                )
                Text(
                    text = pay.configuredRateDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                HrKeyValueRow("Límite Efectivo en Mano", formatMoney(rot.cashHoldingLimit), isMono = true)
                HrKeyValueRow(
                    label = "Venta Offline / Biometría",
                    value = "${if (rot.offlineActiveAllowed) "Offline Sí" else "Offline No"} • ${if (rot.facialBiometricEnabled) "Biometría Activa" else "Biometría Inactiva"}"
                )
            }
        }
    }

    // Accrued Legal Benefits (Aguinaldo & Vacaciones)
    item {
        SystemTitledPanel(
            title = "Prestaciones Laborales Acumuladas al Día",
            headerColor = BurnishedGold
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = RiskGreen.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Aguinaldo Acumulado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMoney(ben.aguinaldoGeneratedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            Text(
                                text = "${"%.2f".format(Locale.US, ben.aguinaldoEquivalentDays)} días eq.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        color = InfoBlue.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Vacaciones Acumuladas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formatMoney(ben.vacacionesGeneratedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = InfoBlue
                            )
                            Text(
                                text = "${"%.2f".format(Locale.US, ben.vacacionesEquivalentDays)} días disp.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = "Base promedio: ${formatMoney(ben.averageMonthlyPay)}/mes (${formatMoney(ben.averageDailyPay)}/día) • ${ben.payAverageSourceLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    // Attendance & Performance Evaluations in Interval
    item {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
        SystemTitledPanel(
            title = "Asistencia Biométrica (${report.attendanceLogsInRange.size}) y Evaluaciones (${report.evaluationsInRange.size})",
            headerColor = MaterialTheme.colorScheme.secondary
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (report.attendanceLogsInRange.isEmpty()) {
                    Text(
                        text = "Sin registros biométricos de asistencia en el intervalo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    report.attendanceLogsInRange.take(5).forEach { log ->
                        val inStr = dtFmt.format(Date(log.checkInTs))
                        val outStr = log.checkOutTs?.let { dtFmt.format(Date(it)) } ?: "En jornada"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Entrada: $inStr • Salida: $outStr",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                color = if (log.punctualityStatus.contains("TIEMPO", ignoreCase = true)) {
                                    RiskGreen.copy(alpha = 0.14f)
                                } else {
                                    RiskAmber.copy(alpha = 0.14f)
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = log.punctualityStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (log.punctualityStatus.contains("TIEMPO", ignoreCase = true)) RiskGreen else RiskAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (report.evaluationsInRange.isNotEmpty()) {
                    HorizontalDivider()
                    report.evaluationsInRange.take(3).forEach { ev ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Evaluación ${dtFmt.format(Date(ev.createdAt))} por ${ev.evaluatedBy}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Productividad: ${ev.productivityScore}% • Puntualidad: ${ev.punctualityScore}% • Meta: ${ev.goalAttainmentPct}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal
                            )
                            if (ev.notes.isNotBlank()) {
                                Text(
                                    text = ev.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 2: PUESTOS ASIGNADOS (Pendientes por Cubrir vs Finalizados)
// =========================================================================
fun LazyListScope.hrRotatorAssignmentsTabItems(
    report: HrRotatorFullDetailReport
) {
    // Pending to Cover Section
    item {
        SystemTitledPanel(
            title = "Puestos Asignados Pendientes por Cubrir (${report.pendingAssignments.size})",
            headerColor = RiskAmber
        ) {
            if (report.pendingAssignments.isEmpty()) {
                Text(
                    text = "Este rotador no tiene puestos pendientes o en cobertura activa dentro del intervalo seleccionado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.pendingAssignments.forEach { row ->
                        HrRotatorAssignmentCard(row = row)
                    }
                }
            }
        }
    }

    // Completed Assignments Section
    item {
        SystemTitledPanel(
            title = "Puestos Asignados Finalizados (${report.completedAssignments.size})",
            headerColor = RiskGreen
        ) {
            if (report.completedAssignments.isEmpty()) {
                Text(
                    text = "No hay puestos asignados finalizados dentro de este intervalo de fechas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.completedAssignments.forEach { row ->
                        HrRotatorAssignmentCard(row = row)
                    }
                }
            }
        }
    }

    if (report.cancelledAssignments.isNotEmpty()) {
        item {
            SystemTitledPanel(
                title = "Asignaciones Canceladas (${report.cancelledAssignments.size})",
                headerColor = RiskRed
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.cancelledAssignments.forEach { row ->
                        HrRotatorAssignmentCard(row = row)
                    }
                }
            }
        }
    }
}

@Composable
private fun HrRotatorAssignmentCard(row: HrRotatorAssignmentDetailRow) {
    val badgeColor = when (row.bucket) {
        HrRotatorAssignmentBucket.PENDING_TO_COVER -> if (row.statusBadgeLabel == "EN CURSO") ImperialTeal else RiskAmber
        HrRotatorAssignmentBucket.COMPLETED -> RiskGreen
        HrRotatorAssignmentBucket.CANCELLED -> RiskRed
    }
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_rotator_assignment_${row.assignment.id}"),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = buildString {
                        append(row.boothDisplayName)
                        if (row.boothCode.isNotBlank()) append(" (${row.boothCode})")
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = row.statusBadgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "Vigencia: ${row.vigenciaLabel} • ${row.drawsSummaryLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Titular: ${row.titularSellerName} • Admin: ${row.adminName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Turnos c/venta: ${row.coveredWithSalesCount}" + if (row.scheduledShiftsCount > 0) " / ${row.scheduledShiftsCount}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Venta: ${formatMoney(row.salesInAssignment)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ImperialTeal,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Pago: +${formatMoney(row.earnedInAssignment)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = RiskGreen,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// =========================================================================
// TAB 3: SORTEOS VENDIDOS EN EL INTERVALO
// =========================================================================
fun LazyListScope.hrRotatorSoldDrawsTabItems(
    report: HrRotatorFullDetailReport
) {
    val pay = report.payBreakdown
    item {
        ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Sorteos / Días", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${pay.drawsSoldCount} / ${pay.workedDaysCount}d", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Boletos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${pay.totalTicketCount}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Venta Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatMoney(pay.totalSalesInRange),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = ImperialTeal
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Generado", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatMoney(pay.grossPayFromDrawsSold + pay.holidayBonusExtra),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskGreen
                    )
                }
            }
        }
    }

    if (report.soldDraws.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No se registran sorteos vendidos por este rotador en el intervalo seleccionado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(report.soldDraws, key = { "hr_rot_draw_${it.rowKey}" }) { row ->
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_rotator_sold_draw_${row.rowKey}"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(row.drawColorHex))
                            )
                            Text(
                                text = "${row.displayDate} • ${row.drawName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (row.cutoffTime.isNotBlank()) {
                                Text(
                                    text = "(${row.cutoffTime})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!row.winningNumber.isNullOrBlank()) {
                            Surface(
                                color = BurnishedGold.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "#${row.winningNumber}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BurnishedGold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Text(
                        text = buildString {
                            append("Puesto: ${row.boothName}")
                            if (row.boothCode.isNotBlank()) append(" (${row.boothCode})")
                            if (row.titularSellerName.isNotBlank()) append(" • Titular: ${row.titularSellerName}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${row.ticketCount} bol. • Vta ${formatMoney(row.totalSales)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ImperialTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (row.totalPrizesPaid > 0.005) {
                            Text(
                                text = "Prem. ${formatMoney(row.totalPrizesPaid)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = RiskRed
                            )
                        }
                        Text(
                            text = "+${formatMoney(row.earnedAmount)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Base: ${row.earningBasisLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (row.holidayName != null && row.holidayExtraPay > 0.005) {
                            Surface(
                                color = RiskAmber.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "Feriado ${row.holidayName}: +${formatMoney(row.holidayExtraPay)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskAmber,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 4: DETALLE DE PAGO GENERADO (Comisión % vs Pago Fijo + Entregas/Recibos)
// =========================================================================
fun LazyListScope.hrRotatorPaymentsTabItems(
    report: HrRotatorFullDetailReport,
    timeZone: TimeZone
) {
    val pay = report.payBreakdown
    val dtFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }

    item {
        SystemTitledPanel(
            title = if (pay.isCommission) {
                "Detalle Salarial — Rotador por Comisión %"
            } else {
                "Detalle Salarial — Rotador de Pago Fijo (${pay.fixedPeriodLabel})"
            },
            headerColor = if (pay.isCommission) ImperialTeal else InfoBlue
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Salary Configuration Box tailored to Commission % vs Pago Fijo
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = (if (pay.isCommission) ImperialTeal else InfoBlue).copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, (if (pay.isCommission) ImperialTeal else InfoBlue).copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (pay.isCommission) "ESQUEMA CONFIGURADO: COMISIÓN SOBRE VENTAS" else "ESQUEMA CONFIGURADO: SALARIO FIJO ${pay.fixedPeriodLabel.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (pay.isCommission) ImperialTeal else InfoBlue
                        )
                        if (pay.isCommission) {
                            HrKeyValueRow("Porcentaje de Comisión", "${"%.1f".format(Locale.US, report.rotator.commissionPct)}%", valueColor = ImperialTeal, boldValue = true)
                            if (pay.salesGoalTarget > 0.005) {
                                val pct = ((pay.totalSalesInRange / pay.salesGoalTarget) * 100.0).coerceAtMost(999.0)
                                HrKeyValueRow(
                                    label = "Meta de Ventas / Bono",
                                    value = "${formatMoney(pay.salesGoalTarget)} (Bono ${formatMoney(pay.goalBonusAmount)})",
                                    isMono = true
                                )
                                HrKeyValueRow(
                                    label = "Avance de Meta en Intervalo",
                                    value = "${"%.1f".format(Locale.US, pct)}% • ${if (pay.goalAchieved) "CUMPLIDA" else "En progreso"}",
                                    valueColor = if (pay.goalAchieved) RiskGreen else RiskAmber,
                                    boldValue = true
                                )
                            }
                        } else {
                            HrKeyValueRow("Salario Base ${pay.fixedPeriodLabel}", formatMoney(pay.configuredPeriodSalary), valueColor = InfoBlue, isMono = true, boldValue = true)
                            HrKeyValueRow("Tarifa Diaria", formatMoney(pay.configuredDailyWage), isMono = true)
                            HrKeyValueRow(
                                label = "Tarifas por Sorteo (S1 / S2 / S3)",
                                value = "${formatMoney(pay.configuredShift1Wage)} / ${formatMoney(pay.configuredShift2Wage)} / ${formatMoney(pay.configuredShift3Wage)}",
                                isMono = true
                            )
                            HrKeyValueRow(
                                label = "Ausencias Registradas en Intervalo",
                                value = "${pay.staffAbsencesCountInRange} ausencia(s)",
                                valueColor = if (pay.staffAbsencesCountInRange > 0) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                HrKeyValueRow("Sorteos Vendidos / Días", "${pay.drawsSoldCount} sorteos (${pay.workedDaysCount} días, ${pay.totalTicketCount} boletos)")
                HrKeyValueRow("Venta Total en el Intervalo", formatMoney(pay.totalSalesInRange), isMono = true)
                HrKeyValueRow("Premios Pagados por Rotador", formatMoney(pay.totalPrizesPaidInRange), isMono = true)
                HrKeyValueRow("Balance Operativo (Vta - Prem.)", formatMoney(pay.totalSalesInRange - pay.totalPrizesPaidInRange), isMono = true)
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                HrKeyValueRow(
                    label = if (pay.isCommission) "Comisión Generada por Sorteos" else "Pago Generado por Sorteos Cubiertos",
                    value = formatMoney(pay.grossPayFromDrawsSold),
                    valueColor = RiskGreen,
                    isMono = true,
                    boldValue = true
                )
                if (!pay.isCommission && pay.fixedPayrollGrossBase > 0.005) {
                    HrKeyValueRow(
                        label = "Ref. Salario Fijo del Periodo RRHH",
                        value = formatMoney(pay.fixedPayrollGrossBase),
                        valueColor = InfoBlue,
                        isMono = true
                    )
                }
                if (pay.isCommission && pay.goalAchieved && pay.goalBonusAmount > 0.005) {
                    HrKeyValueRow("Bono por Meta Cumplida", "+${formatMoney(pay.goalBonusAmount)}", valueColor = RiskGreen, isMono = true, boldValue = true)
                }
                if (pay.manualSubstituteCredits > 0.005) {
                    HrKeyValueRow("Créditos Manuales de Suplencia", "+${formatMoney(pay.manualSubstituteCredits)}", valueColor = RiskGreen, isMono = true)
                }
                if (!pay.isCommission && pay.holidayBonusExtra > 0.005) {
                    HrKeyValueRow("Extra Días Feriados (${pay.doubleDaysCount}d)", "+${formatMoney(pay.holidayBonusExtra)}", valueColor = RiskAmber, isMono = true)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                HrKeyValueRow(
                    label = "TOTAL BRUTO GENERADO",
                    value = formatMoney(pay.totalGrossPayGenerated),
                    valueColor = RiskGreen,
                    isMono = true,
                    boldValue = true
                )
                if (pay.isCommission) {
                    HrKeyValueRow(
                        label = "Comisión ya Retenida en Entregas",
                        value = formatMoney(pay.commissionRetainedInPaidCollections),
                        valueColor = ImperialTeal,
                        isMono = true
                    )
                    HrKeyValueRow(
                        label = "Comisión Pendiente de Liquidar",
                        value = formatMoney(pay.commissionPendingSettlement),
                        valueColor = if (pay.commissionPendingSettlement > 0.005) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        isMono = true,
                        boldValue = pay.commissionPendingSettlement > 0.005
                    )
                }
                if (!pay.isCommission && pay.hrNonWorkedDeductions > 0.005) {
                    HrKeyValueRow(
                        label = "(-) Deducciones por Ausencias / No Trabajado",
                        value = "-${formatMoney(pay.hrNonWorkedDeductions)}",
                        valueColor = RiskRed,
                        isMono = true
                    )
                }
                HrKeyValueRow(
                    label = "(-) Cuotas Préstamo a Deducir",
                    value = "-${formatMoney(pay.totalLoanInstallmentsToDeduct)}",
                    valueColor = if (pay.totalLoanInstallmentsToDeduct > 0.005) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    isMono = true,
                    boldValue = pay.totalLoanInstallmentsToDeduct > 0.005
                )
                if (pay.isCommission && pay.overdueLoanDueNowAmount > 0.005) {
                    val covers = pay.commissionCoversDueLoan
                    val noteColor = if (covers) RiskGreen else RiskAmber
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = noteColor.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, noteColor.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (covers) {
                                "Regla de cobro: La ganancia generada cubre la cuota vencida/del día (${formatMoney(pay.overdueLoanDueNowAmount)}) y procede deducción automática."
                            } else {
                                "Regla de cobro: La ganancia generada aún es menor a la cuota vencida/del día (${formatMoney(pay.overdueLoanDueNowAmount)}); no se deduce hasta cubrirla."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = noteColor,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NETO ESTIMADO RRHH",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = formatMoney(pay.estimatedNetPayAfterLoans),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                if (pay.totalLogisticalExpenses > 0.005) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = BurnishedGold.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Gastos Logísticos (Deducibles de Caja, NO afectan salario)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = BurnishedGold
                            )
                            Text(
                                text = "Comida: ${formatMoney(pay.logisticalExpensesFood)} • Viáticos: ${formatMoney(pay.logisticalExpensesViaticos)} • Transp.: ${formatMoney(pay.logisticalExpensesTransport)} (Total ${formatMoney(pay.totalLogisticalExpenses)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    // Rotator Cash Collections with Admin
    item {
        SystemTitledPanel(
            title = "Recaudaciones / Entregas al Administrador (${report.collectionsInRange.size})",
            headerColor = ImperialTeal
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HrKeyValueRow("Efectivo Entregado (Pagadas: ${pay.paidCollectionsCount})", formatMoney(pay.totalCashDeliveredToAdmin), valueColor = RiskGreen, isMono = true, boldValue = true)
                HrKeyValueRow("Efectivo Pendiente (${pay.pendingCollectionsCount})", formatMoney(pay.pendingCashDeliveryToAdmin), valueColor = if (pay.pendingCashDeliveryToAdmin > 0.005) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant, isMono = true)
                if (pay.commissionRetainedInPaidCollections > 0.005) {
                    HrKeyValueRow("Comisión Retenida en Entregas", formatMoney(pay.commissionRetainedInPaidCollections), valueColor = ImperialTeal, isMono = true)
                }
                if (pay.rotatorCollectionDiscountsTotal > 0.005) {
                    HrKeyValueRow("Descuentos / Gastos Reportados", formatMoney(pay.rotatorCollectionDiscountsTotal), valueColor = BurnishedGold, isMono = true)
                }
                if (report.collectionsInRange.isEmpty()) {
                    Text(
                        text = "Sin recaudaciones registradas en el intervalo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    HorizontalDivider()
                    report.collectionsInRange.take(10).forEach { col ->
                        val stColor = if (col.isPaid) RiskGreen else RiskAmber
                        val stLabel = if (col.isPaid) "PAGADA" else "PENDIENTE"
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(col.collectionFolio, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Surface(color = stColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                        Text(stLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = stColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text(
                                    text = "${dtFmt.format(Date(col.createdAt))} • Admin: ${col.adminName} • ${col.includedDrawsCount} sorteo(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Vta: ${formatMoney(col.totalSales)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                                    if (col.commissionDeductionAmount > 0.005) {
                                        Text("Com: -${formatMoney(col.commissionDeductionAmount)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = ImperialTeal)
                                    }
                                    Text("Neto: ${formatMoney(col.netCollectedAmount)}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.Bold, color = stColor)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Admin Payroll Verifications (especially for Pago Fijo)
    if (report.adminPayrollVerificationsInRange.isNotEmpty()) {
        item {
            SystemTitledPanel(
                title = "Verificaciones de Nómina con Administrador (${report.adminPayrollVerificationsInRange.size})",
                headerColor = InfoBlue
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.adminPayrollVerificationsInRange.forEach { v ->
                        val vColor = if (v.isDisbursed) RiskGreen else RiskAmber
                        val vLabel = if (v.isDisbursed) "DESEMBOLSADO" else "PENDIENTE CONFIRMAR"
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${v.folioNumber} • ${v.periodLabel}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Surface(color = vColor.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                        Text(vLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = vColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Text("Admin: ${v.administratorName} • Bruto: ${formatMoney(v.grossSalary)} • Préstamos: -${formatMoney(v.loanDeduction)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Neto a Pagar: ${formatMoney(v.netPayAmount)}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.Bold, color = vColor)
                            }
                        }
                    }
                }
            }
        }
    }

    // RRHH Payroll Receipts in range
    if (report.payrollReceiptsInRange.isNotEmpty()) {
        item {
            SystemTitledPanel(
                title = "Recibos de Planilla RRHH (${report.payrollReceiptsInRange.size})",
                headerColor = MaterialTheme.colorScheme.primary
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.payrollReceiptsInRange.forEach { rec ->
                        val loanDed = rec.loanCapitalDeduction + rec.loanInterestDeduction
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(8.dp)) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(rec.periodLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(formatMoney(rec.netPayable), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.ExtraBold, color = RiskGreen)
                                }
                                Text(
                                    text = "${dtFmt.format(Date(rec.createdAt))} • Base: ${formatMoney(rec.baseSalary)} • Com: ${formatMoney(rec.commissions)} • Prést.: -${formatMoney(loanDed)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// TAB 5: PRÉSTAMOS ACTIVOS Y CUOTAS A DEDUCIR EN EL INTERVALO
// =========================================================================
fun LazyListScope.hrRotatorLoansTabItems(
    report: HrRotatorFullDetailReport,
    onOpenLoanStatement: (InternalLoanEntity) -> Unit
) {
    val pay = report.payBreakdown
    item {
        SystemTitledPanel(
            title = "Resumen de Préstamos Activos y Cuotas a Deducir",
            headerColor = if (report.pendingLoanInstallmentsCount > 0) RiskRed else RiskGreen
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorDetailKpiTile(
                        label = "Préstamos Activos",
                        value = "${report.activeLoans.size}",
                        accent = if (report.activeLoans.isNotEmpty()) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    RotatorDetailKpiTile(
                        label = "Saldo Activo Total",
                        value = formatMoney(report.totalActiveLoanBalance),
                        accent = if (report.totalActiveLoanBalance > 0.005) RiskRed else RiskGreen,
                        isMono = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorDetailKpiTile(
                        label = "A Deducir (${report.pendingLoanInstallmentsCount})",
                        value = formatMoney(pay.totalLoanInstallmentsToDeduct),
                        accent = if (pay.totalLoanInstallmentsToDeduct > 0.005) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                        isMono = true,
                        modifier = Modifier.weight(1f)
                    )
                    RotatorDetailKpiTile(
                        label = "Canceladas (${report.paidLoanInstallmentsCount})",
                        value = formatMoney(pay.totalLoanInstallmentsAlreadyPaidInRange),
                        accent = RiskGreen,
                        isMono = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (report.overdueLoanInstallmentsCount > 0) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = RiskRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = RiskRed, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Atención RRHH: ${report.overdueLoanInstallmentsCount} cuota(s) vencida(s) pendiente(s) de deducción.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Loan Cards with quick button to Statement
    if (report.activeLoans.isNotEmpty()) {
        items(report.activeLoans, key = { "hr_rot_active_loan_${it.id}" }) { loan ->
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_rotator_active_loan_${loan.id}"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${loan.displayFolio} • ${loan.frequencyEnum.labelEs}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Capital: ${formatMoney(loan.principalAmount)} • Interés: ${"%.1f".format(Locale.US, loan.interestRatePct)}% • ${loan.effectiveDurationPeriods} cuotas",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onOpenLoanStatement(loan) },
                            modifier = Modifier.testTag("hr_rotator_loan_stmt_${loan.id}")
                        ) {
                            Text("Estado de Cuenta")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Cuota: ${formatMoney(loan.installmentCapital + loan.installmentInterest)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Saldo: ${formatMoney(loan.remainingBalance)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                }
            }
        }
    }

    // Itemized Installment Schedule in Interval + Overdue Prior
    item {
        Text(
            text = "Detalle de Cuotas en el Intervalo (${report.loanInstallments.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
    }

    if (report.loanInstallments.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (report.activeLoans.isEmpty()) {
                        "Este rotador no posee préstamos activos."
                    } else {
                        "No hay cuotas programadas o vencidas dentro del intervalo seleccionado."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(report.loanInstallments, key = { "hr_rot_inst_${it.loan.id}_${it.installmentNumber}" }) { inst ->
            val tone = if (inst.isPaid) RiskGreen else RiskRed
            OutlinedCard(
                onClick = { onOpenLoanStatement(inst.loan) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_rotator_loan_inst_${inst.loan.id}_${inst.installmentNumber}"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, tone.copy(alpha = 0.4f)),
                colors = CardDefaults.outlinedCardColors(containerColor = tone.copy(alpha = 0.05f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${inst.loan.displayFolio} • Cuota #${inst.installmentNumber}/${inst.totalInstallments}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = tone.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = inst.statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = tone,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Vence: ${inst.dueDateLabel}" + if (inst.paidDateLabel != null) " • Pagada: ${inst.paidDateLabel}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(inst.amount),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = tone
                        )
                    }
                    Text(
                        text = "Capital: ${formatMoney(inst.capitalAmount)} • Interés: ${formatMoney(inst.interestAmount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// =========================================================================
// SHARED HELPER UI COMPONENTS
// =========================================================================
@Composable
private fun RotatorDetailKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    isMono: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
            } else {
                MaterialTheme.typography.titleMedium
            },
            fontWeight = FontWeight.ExtraBold,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.heightIn(min = 56.dp),
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.heightIn(min = 56.dp),
            shape = RoundedCornerShape(10.dp),
            color = accent.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content
            )
        }
    }
}

@Composable
private fun HrKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    isMono: Boolean = false,
    boldValue: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
            } else {
                MaterialTheme.typography.bodySmall
            },
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium,
            color = valueColor
        )
    }
}
