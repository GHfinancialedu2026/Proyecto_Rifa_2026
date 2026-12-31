package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.HrPayrollRunLine
import com.example.ui.components.createActionButtonColors
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AdminNominaEmployeeRow(
    val indexNumber: Int,
    val line: HrPayrollRunLine,
    val verification: AdminPayrollVerificationEntity?
) {
    val user: UserEntity get() = line.user
    val roleTypeLabel: String
        get() = when (line.user.roleEnum) {
            UserRole.ROTATOR -> "Rotador"
            else -> "Vendedor"
        }
    val isDisbursed: Boolean get() = verification?.isDisbursed == true
    val effectiveNetPay: Double get() = verification?.netPayAmount ?: line.netPayable
    val hasObservation: Boolean
        get() = verification?.statusEnum == AdminPayrollVerificationStatus.OBSERVATION_REPORTED
    val hasPendingMessageSent: Boolean
        get() = verification?.statusEnum == AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION
    val statusLabel: String
        get() = when {
            isDisbursed -> "Desembolsado"
            hasObservation -> "Pendiente por pagar (Observación)"
            hasPendingMessageSent -> "Pendiente por pagar (Enviado)"
            else -> "Pendiente por pagar"
        }
}

fun buildAdminNominaBreakdownText(
    line: HrPayrollRunLine,
    periodLabel: String,
    frequency: HrPayrollFrequency
): String {
    return buildString {
        appendLine("Periodo: $periodLabel (${frequency.labelEs})")
        appendLine("Colaborador: ${line.user.fullName} (${line.user.roleEnum.labelEs})")
        appendLine("Puesto: ${line.boothLabel}")
        appendLine("Modalidad: ${line.user.compensationDisplayLabel}")
        appendLine("Turnos laborados: ${line.workedDrawsCount} • No laborados: ${line.nonWorkedDrawsCount}")
        appendLine("Salario devengado: ${formatMoney(line.grossSalaryOrCommission)}")
        if (line.holidayBonus > 0.0) {
            appendLine("Pago feriados: +${formatMoney(line.holidayBonus)}")
        }
        if (line.nonWorkedDeductions > 0.0) {
            appendLine("Deducciones turnos no laborados: -${formatMoney(line.nonWorkedDeductions)}")
        }
        if (line.loanDeduction > 0.0) {
            appendLine("Deducción préstamo interno: -${formatMoney(line.loanDeduction)}")
        }
        append("TOTAL NETO A PAGAR: ${formatMoney(line.netPayable)}")
    }
}

@Composable
fun AdminNominaSendVerificationDialog(
    row: AdminNominaEmployeeRow,
    frequency: HrPayrollFrequency,
    periodLabel: String,
    onDismiss: () -> Unit,
    onConfirmSend: (customNote: String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var messageNote by remember(row.user.id, row.verification?.id) {
        mutableStateOf(
            row.verification?.adminMessageNote?.ifBlank {
                "Por favor revisa el detalle de tu pago de nómina y confirma si la cantidad está correcta."
            } ?: "Por favor revisa el detalle de tu pago de nómina y confirma si la cantidad está correcta."
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surface,
            border = BorderStroke(1.5.dp, scheme.primary.copy(alpha = 0.55f)),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("admin_nomina_send_verification_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(scheme.primary)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Enviar verificación de pago",
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (row.verification != null) "Reenviar Verificación de Pago" else "Enviar Verificación de Pago",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary
                        )
                        Text(
                            text = "${row.user.fullName} • ${row.roleTypeLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimary.copy(alpha = 0.9f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("admin_nomina_send_dialog_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar",
                            tint = scheme.onPrimary
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (row.hasObservation && !row.verification?.sellerConfirmationNote.isNullOrBlank()) {
                        Surface(
                            color = RiskRed.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Observación reportada por ${row.user.fullName}:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                                Text(
                                    text = row.verification?.sellerConfirmationNote.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurface
                                )
                            }
                        }
                    }

                    // Highlighted Total Net Pay
                    Surface(
                        color = ActionCreateGreen.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, ActionCreateGreen.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "CANTIDAD A CONFIRMAR Y PAGAR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ActionCreateGreen
                            )
                            Text(
                                text = formatMoney(row.line.netPayable),
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = ActionCreateGreen
                            )
                            Text(
                                text = "Periodo: $periodLabel (${frequency.labelEs}) • ${row.line.boothLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    // Itemized Detail Card
                    Surface(
                        color = scheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Detalle del Pago que recibirá el ${row.roleTypeLabel}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface
                            )
                            NominaDetailKeyValueRow("Modalidad", row.user.compensationDisplayLabel)
                            NominaDetailKeyValueRow("Turnos laborados", "${row.line.workedDrawsCount}")
                            if (row.line.nonWorkedDrawsCount > 0) {
                                NominaDetailKeyValueRow("Turnos no laborados", "${row.line.nonWorkedDrawsCount}")
                            }
                            NominaDetailKeyValueRow("Salario devengado", formatMoney(row.line.grossSalaryOrCommission), isMono = true)
                            if (row.line.holidayBonus > 0.0) {
                                NominaDetailKeyValueRow("Pago feriados", "+${formatMoney(row.line.holidayBonus)}", isMono = true, valueColor = ActionCreateGreen)
                            }
                            if (row.line.nonWorkedDeductions > 0.0) {
                                NominaDetailKeyValueRow("Deducciones ausencias", "-${formatMoney(row.line.nonWorkedDeductions)}", isMono = true, valueColor = RiskRed)
                            }
                            if (row.line.loanDeduction > 0.0) {
                                NominaDetailKeyValueRow("Deducción préstamo", "-${formatMoney(row.line.loanDeduction)}", isMono = true, valueColor = RiskRed)
                            }
                            HorizontalDivider(color = scheme.outlineVariant)
                            NominaDetailKeyValueRow(
                                label = "Total Neto a Pagar",
                                value = formatMoney(row.line.netPayable),
                                isMono = true,
                                bold = true,
                                valueColor = scheme.primary
                            )
                        }
                    }

                    OutlinedTextField(
                        value = messageNote,
                        onValueChange = { messageNote = it },
                        label = { Text("Mensaje para el ${row.roleTypeLabel} (opcional)") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_nomina_send_note_input")
                    )

                    Surface(
                        color = BurnishedGold.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = BurnishedGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Mientras el ${row.roleTypeLabel.lowercase()} no confirme los datos, el estado permanecerá en Pendiente por pagar. Al confirmar, pasará automáticamente a Desembolsado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface
                            )
                        }
                    }
                }

                HorizontalDivider(color = scheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_nomina_send_cancel_btn")
                    ) {
                        Text("Cancelar", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onConfirmSend(messageNote) },
                        colors = createActionButtonColors(),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_nomina_send_confirm_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Enviar Mensaje", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminNominaEmployeeDetailDialog(
    row: AdminNominaEmployeeRow,
    frequency: HrPayrollFrequency,
    periodLabel: String,
    timeZone: TimeZone,
    onDismiss: () -> Unit,
    onSendVerification: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_nomina_detail_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.ReceiptLong,
                contentDescription = "Detalle de pago de nómina",
                tint = scheme.primary
            )
        },
        title = {
            Column {
                Text(
                    text = row.user.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${row.roleTypeLabel} • ${row.line.boothLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NominaDetailKeyValueRow("Periodo", "$periodLabel (${frequency.labelEs})")
                NominaDetailKeyValueRow("Modalidad", row.user.compensationDisplayLabel)
                NominaDetailKeyValueRow(
                    label = "Estado",
                    value = row.statusLabel,
                    bold = true,
                    valueColor = if (row.isDisbursed) ActionCreateGreen else Color(0xFFB45309)
                )
                HorizontalDivider(color = scheme.outlineVariant)
                NominaDetailKeyValueRow("Turnos laborados", "${row.line.workedDrawsCount}")
                NominaDetailKeyValueRow("Turnos no laborados", "${row.line.nonWorkedDrawsCount}")
                NominaDetailKeyValueRow("Salario devengado", formatMoney(row.line.grossSalaryOrCommission), isMono = true)
                NominaDetailKeyValueRow("Pago por feriados", formatMoney(row.line.holidayBonus), isMono = true)
                NominaDetailKeyValueRow("Deducciones ausencias", "-${formatMoney(row.line.nonWorkedDeductions)}", isMono = true)
                NominaDetailKeyValueRow("Deducción préstamos", "-${formatMoney(row.line.loanDeduction)}", isMono = true)
                HorizontalDivider(color = scheme.outlineVariant)
                NominaDetailKeyValueRow(
                    label = "Total Neto a Pagar",
                    value = formatMoney(row.effectiveNetPay),
                    isMono = true,
                    bold = true,
                    valueColor = if (row.isDisbursed) ActionCreateGreen else scheme.primary
                )

                row.verification?.let { v ->
                    HorizontalDivider(color = scheme.outlineVariant)
                    NominaDetailKeyValueRow("Folio Verificación", v.folioNumber, isMono = true)
                    NominaDetailKeyValueRow("Enviado", fmt.format(Date(v.createdAt)))
                    if (v.isDisbursed && v.sellerConfirmedAt > 0L) {
                        NominaDetailKeyValueRow(
                            label = "Confirmado por ${row.roleTypeLabel}",
                            value = fmt.format(Date(v.sellerConfirmedAt)),
                            valueColor = ActionCreateGreen,
                            bold = true
                        )
                    }
                    if (v.sellerConfirmationNote.isNotBlank()) {
                        NominaDetailKeyValueRow(
                            label = if (v.isDisbursed) "Nota confirmación" else "Observación",
                            value = v.sellerConfirmationNote,
                            valueColor = if (v.isDisbursed) scheme.onSurface else RiskRed
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!row.isDisbursed) {
                Button(
                    onClick = {
                        onDismiss()
                        onSendVerification()
                    },
                    colors = createActionButtonColors(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_nomina_detail_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (row.verification != null) "Reenviar Mensaje" else "Enviar Verificación")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_nomina_detail_close_btn")
            ) {
                Text("Cerrar", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
internal fun NominaDetailKeyValueRow(
    label: String,
    value: String,
    isMono: Boolean = false,
    bold: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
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
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontFamily = if (isMono) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}
