package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AdminPayrollVerificationEntity
import com.example.data.local.AdminPayrollVerificationStatus
import com.example.data.local.UserRole
import com.example.ui.components.createActionButtonColors
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Global interactive overlay mounted for Sellers & Rotators so that whenever their assigned
 * Administrator sends a Payroll Verification message, the employee immediately sees their
 * payment breakdown and can confirm if the amount/data is correct (marking it "Desembolsado"
 * in the Administrator's Nómina) or report an observation (keeping it "Pendiente por pagar").
 */
@Composable
fun GlobalSellerPayrollVerificationHost(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val user = uiState.currentUser ?: return
    if (user.roleEnum != UserRole.SELLER && user.roleEnum != UserRole.ROTATOR) return

    val pendingList = uiState.pendingSellerPayrollVerifications
    // Track deferred items by "id_updatedAt" so if Admin resends, the modal reappears immediately
    val deferredKeys = remember(user.id) { mutableStateListOf<String>() }
    val activeVerif = pendingList.firstOrNull { "${it.id}_${it.updatedAt}" !in deferredKeys } ?: return

    val haptic = LocalHapticFeedback.current
    LaunchedEffect(activeVerif.id, activeVerif.updatedAt) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    SellerPayrollVerificationModal(
        verification = activeVerif,
        pendingCount = pendingList.size,
        timeZone = effectiveTimeZone,
        onConfirmCorrect = { note ->
            viewModel.confirmSellerPayrollVerification(
                verificationId = activeVerif.id,
                confirmationNote = note
            )
        },
        onReportObservation = { obs ->
            viewModel.reportSellerPayrollObservation(
                verificationId = activeVerif.id,
                observationNote = obs
            )
        },
        onDeferForLater = {
            deferredKeys.add("${activeVerif.id}_${activeVerif.updatedAt}")
        }
    )
}

@Composable
fun SellerPayrollVerificationModal(
    verification: AdminPayrollVerificationEntity,
    pendingCount: Int = 1,
    timeZone: TimeZone,
    onConfirmCorrect: (note: String) -> Unit,
    onReportObservation: (observation: String) -> Unit,
    onDeferForLater: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }
    var showObservationInput by remember(verification.id) { mutableStateOf(false) }
    var observationText by remember(verification.id) { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDeferForLater,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surface,
            border = BorderStroke(2.dp, ActionCreateGreen),
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("seller_payroll_verification_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ActionCreateGreen)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = "Verificación de pago de nómina",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "VERIFICACIÓN DE PAGO • NÓMINA",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (pendingCount > 1) {
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "1 de $pendingCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "De: ${verification.administratorName} (Administrador) • ${verification.folioNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 430.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Amount Banner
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
                                text = "CANTIDAD A PAGAR (${verification.periodLabel})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ActionCreateGreen
                            )
                            Text(
                                text = formatMoney(verification.netPayAmount),
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = ActionCreateGreen,
                                modifier = Modifier.testTag("seller_payroll_verif_amount")
                            )
                            Text(
                                text = "${if (verification.employeeRoleEnum == UserRole.ROTATOR) "Rotador" else "Vendedor"} • ${verification.boothLabel} • ${verification.frequencyEnum.labelEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }

                    // Breakdown Box
                    Surface(
                        color = scheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "Detalle de tu Pago",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold
                            )
                            NominaDetailKeyValueRow("Turnos laborados", "${verification.workedDrawsCount}")
                            if (verification.nonWorkedDrawsCount > 0) {
                                NominaDetailKeyValueRow("Turnos no laborados", "${verification.nonWorkedDrawsCount}")
                            }
                            NominaDetailKeyValueRow("Salario devengado", formatMoney(verification.grossSalary), isMono = true)
                            if (verification.holidayBonus > 0.0) {
                                NominaDetailKeyValueRow("Pago feriados", "+${formatMoney(verification.holidayBonus)}", isMono = true, valueColor = ActionCreateGreen)
                            }
                            if (verification.nonWorkedDeductions > 0.0) {
                                NominaDetailKeyValueRow("Deducciones ausencias", "-${formatMoney(verification.nonWorkedDeductions)}", isMono = true, valueColor = RiskRed)
                            }
                            if (verification.loanDeduction > 0.0) {
                                NominaDetailKeyValueRow("Deducción préstamo", "-${formatMoney(verification.loanDeduction)}", isMono = true, valueColor = RiskRed)
                            }
                            HorizontalDivider(color = scheme.outlineVariant)
                            NominaDetailKeyValueRow(
                                label = "Total Neto a Recibir",
                                value = formatMoney(verification.netPayAmount),
                                isMono = true,
                                bold = true,
                                valueColor = ActionCreateGreen
                            )
                        }
                    }

                    if (verification.adminMessageNote.isNotBlank()) {
                        Surface(
                            color = scheme.primaryContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Mensaje del Administrador:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.primary
                                )
                                Text(
                                    text = verification.adminMessageNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurface
                                )
                            }
                        }
                    }

                    Text(
                        text = "Enviado el ${fmt.format(Date(verification.updatedAt))}. Confirma si el dato y monto están correctos para actualizar el estado a Desembolsado.",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )

                    if (showObservationInput) {
                        OutlinedTextField(
                            value = observationText,
                            onValueChange = { observationText = it },
                            label = { Text("Describe la diferencia o consulta") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("seller_payroll_observation_input")
                        )
                    }
                }

                HorizontalDivider(color = scheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showObservationInput) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showObservationInput = false },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Volver", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onReportObservation(observationText) },
                                enabled = observationText.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_payroll_send_obs_btn")
                            ) {
                                Text("Enviar Observación", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    } else {
                        Button(
                            onClick = { onConfirmCorrect("Dato confirmado por el colaborador") },
                            colors = createActionButtonColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("seller_payroll_confirm_ok_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sí, el dato está bien • Confirmar Pago", fontWeight = FontWeight.ExtraBold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showObservationInput = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_payroll_report_diff_btn")
                            ) {
                                Text("Reportar Diferencia", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            TextButton(
                                onClick = onDeferForLater,
                                modifier = Modifier
                                    .weight(0.85f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_payroll_later_btn")
                            ) {
                                Text("Ver después", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Embedded cards inside the Seller/Rotator Messages tab so employees can review and confirm
 * any payroll verification messages even if they previously tapped "Ver después".
 */
fun LazyListScope.sellerPayrollVerificationSectionItems(
    verifications: List<AdminPayrollVerificationEntity>,
    timeZone: TimeZone,
    onConfirmPayment: (AdminPayrollVerificationEntity) -> Unit,
    onReportObservation: (AdminPayrollVerificationEntity, String) -> Unit
) {
    if (verifications.isEmpty()) return

    item(key = "seller_payroll_verif_section_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Payments,
                contentDescription = null,
                tint = ActionCreateGreen,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Verificaciones de Pago de Nómina (${verifications.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }

    items(verifications, key = { "seller_pverif_${it.id}" }) { verif ->
        SellerPayrollVerificationHistoryCard(
            verification = verif,
            timeZone = timeZone,
            onConfirmPayment = { onConfirmPayment(verif) },
            onReportObservation = { note -> onReportObservation(verif, note) }
        )
    }
}

@Composable
private fun SellerPayrollVerificationHistoryCard(
    verification: AdminPayrollVerificationEntity,
    timeZone: TimeZone,
    onConfirmPayment: () -> Unit,
    onReportObservation: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var showDetailDialog by remember(verification.id) { mutableStateOf(false) }
    val statusColor = when (verification.statusEnum) {
        AdminPayrollVerificationStatus.DISBURSED -> ActionCreateGreen
        AdminPayrollVerificationStatus.OBSERVATION_REPORTED -> RiskRed
        AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION -> Color(0xFFD97706)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.3.dp, statusColor.copy(alpha = 0.55f)),
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_msg_payroll_verif_card_${verification.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pago de Nómina • ${verification.periodLabel}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "De: ${verification.administratorName} • ${verification.folioNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatMoney(verification.netPayAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusColor
                )
            }

            Surface(
                shape = RoundedCornerShape(6.dp),
                color = statusColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = verification.statusEnum.labelEs,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            if (verification.adminMessageNote.isNotBlank()) {
                Text(
                    text = verification.adminMessageNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            if (!verification.isDisbursed) {
                Button(
                    onClick = { showDetailDialog = true },
                    colors = createActionButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("seller_msg_payroll_review_btn_${verification.id}")
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Revisar Detalle y Confirmar Pago", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }

    if (showDetailDialog) {
        SellerPayrollVerificationModal(
            verification = verification,
            pendingCount = 1,
            timeZone = timeZone,
            onConfirmCorrect = {
                showDetailDialog = false
                onConfirmPayment()
            },
            onReportObservation = { obs ->
                showDetailDialog = false
                onReportObservation(obs)
            },
            onDeferForLater = { showDetailDialog = false }
        )
    }
}
