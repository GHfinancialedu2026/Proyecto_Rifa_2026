package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.*
import kotlin.math.roundToLong

enum class EarningsTimeBlock(val labelEs: String, val durationMs: Long?) {
    TODAY("Hoy (24h)", 24L * 60L * 60L * 1000L),
    DAYS_7("7 Días", 7L * 24L * 60L * 60L * 1000L),
    DAYS_15("15 Días", 15L * 24L * 60L * 60L * 1000L),
    DAYS_30("30 Días", 30L * 24L * 60L * 60L * 1000L),
    ALL("Todo", null)
}

data class UserEarningsMetrics(
    val user: UserEntity,
    val grossSales: Double,
    val estimatedEarnings: Double,
    val netContribution: Double,
    val ticketCount: Int
)

fun computeUserEarningsInBlock(
    user: UserEntity,
    allUsers: List<UserEntity>,
    allBooths: List<BoothEntity>,
    allTickets: List<TicketSaleEntity>,
    allDraws: List<DrawEntity>,
    block: EarningsTimeBlock,
    nowMs: Long = System.currentTimeMillis()
): UserEarningsMetrics {
    val cutoff = block.durationMs?.let { nowMs - it } ?: 0L
    val drawsById = allDraws.associateBy { it.id }

    val relevantTickets = when (user.roleEnum) {
        UserRole.SELLER, UserRole.ROTATOR -> allTickets.filter {
            !it.isVoided && it.sellerId == user.id && it.createdAt >= cutoff
        }
        UserRole.ADMINISTRATOR -> {
            val adminBoothIds = allBooths.filter { it.adminId == user.id }.map { it.id }.toSet()
            val adminSellerIds = allUsers.filter {
                it.administratorId == user.id || it.createdByUserId == user.id
            }.map { it.id }.toSet()
            allTickets.filter {
                !it.isVoided && it.createdAt >= cutoff &&
                    (it.boothId in adminBoothIds || it.sellerId in adminSellerIds)
            }
        }
        else -> allTickets.filter {
            !it.isVoided && it.tenantId == user.tenantId && it.createdAt >= cutoff
        }
    }

    val gross = relevantTickets.sumOf { it.amount }
    val prizes = relevantTickets.sumOf { t ->
        val d = drawsById[t.drawId]
        if (d != null && d.winningNumber == t.number) t.amount * d.payoutMultiplier else 0.0
    }
    val estEarnings = when (user.compEnum) {
        CompensationType.PERCENTAGE -> gross * (user.commissionPct / 100.0)
        CompensationType.FIXED -> {
            val activeDays = relevantTickets.map { it.createdAt / (24L * 60L * 60L * 1000L) }.distinct().size
            (activeDays * user.dailyWage) + if (gross >= user.salesGoalTarget && activeDays > 0) user.goalBonusAmount else 0.0
        }
    }
    val netContrib = gross - prizes - estEarnings
    return UserEarningsMetrics(
        user = user,
        grossSales = gross,
        estimatedEarnings = estEarnings,
        netContribution = netContrib,
        ticketCount = relevantTickets.size
    )
}

/**
 * Centralized Administration Panel: Time-Blocked Earnings Summary for Management & Owner.
 */
@Composable
fun TimeBlockedEarningsCard(
    filteredUsers: List<UserEntity>,
    allUsers: List<UserEntity>,
    allBooths: List<BoothEntity>,
    allTickets: List<TicketSaleEntity>,
    allDraws: List<DrawEntity>,
    selectedBlock: EarningsTimeBlock,
    onSelectBlock: (EarningsTimeBlock) -> Unit,
    onInspectUser: (UserEntity) -> Unit
) {
    val nowMs = remember(selectedBlock, allTickets.size) { System.currentTimeMillis() }
    val perUserMetrics = remember(filteredUsers, allTickets, allBooths, allDraws, selectedBlock, nowMs) {
        filteredUsers.map { u ->
            computeUserEarningsInBlock(u, allUsers, allBooths, allTickets, allDraws, selectedBlock, nowMs)
        }.sortedByDescending { it.grossSales }
    }

    // Avoid double counting across Admin + Seller when computing aggregate for the filtered selection
    val cutoff = selectedBlock.durationMs?.let { nowMs - it } ?: 0L
    val filteredUserIds = remember(filteredUsers) { filteredUsers.map { it.id }.toSet() }
    val filteredBoothIds = remember(filteredUsers, allBooths) {
        allBooths.filter { it.adminId in filteredUserIds || it.assignedSellerId in filteredUserIds }.map { it.id }.toSet()
    }
    val aggregateTickets = remember(allTickets, filteredUserIds, filteredBoothIds, cutoff) {
        allTickets.filter {
            !it.isVoided && it.createdAt >= cutoff &&
                (it.sellerId in filteredUserIds || it.boothId in filteredBoothIds)
        }
    }
    val drawsById = remember(allDraws) { allDraws.associateBy { it.id } }
    val totalGross = aggregateTickets.sumOf { it.amount }
    val totalPrizes = aggregateTickets.sumOf { t ->
        val d = drawsById[t.drawId]
        if (d != null && d.winningNumber == t.number) t.amount * d.payoutMultiplier else 0.0
    }
    val sellerCommissions = perUserMetrics
        .filter { it.user.roleEnum.isStandardSeller }
        .sumOf { it.estimatedEarnings }
    val totalNet = totalGross - totalPrizes - sellerCommissions

    SystemTitledPanel(
        title = "Ganancias por Bloque de Tiempo",
        subtitle = "Consulta ejecutiva en Córdobas (C$) sobre los ${filteredUsers.size} usuarios filtrados",
        icon = Icons.Default.QueryStats,
        headerColor = MaterialTheme.colorScheme.primary,
        shape = MaterialTheme.shapes.large,
        bodySpacing = 10.dp,
        modifier = Modifier.testTag("central_time_blocked_earnings_card")
    ) {

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(EarningsTimeBlock.entries) { block ->
                    FilterChip(
                        selected = selectedBlock == block,
                        onClick = { onSelectBlock(block) },
                        label = { Text(block.labelEs) },
                        modifier = Modifier.testTag("earnings_block_${block.name.lowercase()}")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Ventas Brutas", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(totalGross), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = BurnishedGold.copy(alpha = 0.14f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Comis./Salarios", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                        Text(formatMoney(sellerCommissions), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = BurnishedGold)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = MaterialTheme.shapes.small,
                    color = if (totalNet >= 0) RiskGreenContainer else RiskRedContainer
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Ganancia Neta", style = MaterialTheme.typography.labelSmall, color = if (totalNet >= 0) RiskGreen else RiskRed)
                        Text(
                            formatMoney(totalNet),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (totalNet >= 0) RiskGreen else RiskRed
                        )
                    }
                }
            }

            val topContributors = perUserMetrics.filter { it.grossSales > 0.0 || it.estimatedEarnings > 0.0 }.take(4)
            if (topContributors.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Desglose por Usuario (${selectedBlock.labelEs}):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                topContributors.forEach { m ->
                    Surface(
                        onClick = { onInspectUser(m.user) },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(m.user.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    ClassificationBadge(isExternal = m.user.isExternalRental)
                                }
                                Text(
                                    "${m.user.roleEnum.labelEs} • ${m.ticketCount} líneas • Pago est: ${formatMoney(m.estimatedEarnings)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatMoney(m.grossSales), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Neto ${formatMoney(m.netContribution)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (m.netContribution >= 0) RiskGreen else RiskRed
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "Sin ventas registradas en el bloque '${selectedBlock.labelEs}' para esta selección.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
}

/**
 * Detailed User Profile Inspector Modal for Centralized Administration Panel.
 * Displays creation date, personal ID information, inherited Internal/External badge,
 * payment scheme, and individual time-blocked earnings.
 * Editing is strictly exposed to Business Owner (Dueño) with mandatory 2FA.
 */
@Composable
fun UserProfileDetailDialog(
    actor: UserEntity,
    user: UserEntity,
    allUsers: List<UserEntity>,
    allBooths: List<BoothEntity>,
    allTickets: List<TicketSaleEntity>,
    allDraws: List<DrawEntity>,
    onDismiss: () -> Unit,
    onRequestOwnerEdit: (UserEntity) -> Unit
) {
    val isOwner = actor.roleEnum == UserRole.OWNER
    var selectedBlock by remember { mutableStateOf(EarningsTimeBlock.DAYS_7) }
    val metrics = remember(user, allTickets, allBooths, allDraws, selectedBlock) {
        computeUserEarningsInBlock(user, allUsers, allBooths, allTickets, allDraws, selectedBlock)
    }
    val linkedAdmin = remember(user, allUsers) {
        allUsers.firstOrNull { it.id == user.administratorId }
    }
    val createdByUser = remember(user, allUsers) {
        allUsers.firstOrNull { it.id == user.createdByUserId }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Perfil Detallado de Usuario", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RoleChip(role = user.roleEnum, isExternal = user.isExternalRental)
                    ClassificationBadge(isExternal = user.isExternalRental, companyName = user.externalCompanyName)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Personal & Account Information Card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Información Personal y de Cuenta", style = MaterialTheme.typography.labelLarge, color = ImperialTeal)
                        ProfileInfoRow("Nombre Completo", user.fullName)
                        ProfileInfoRow("Cédula / Identificación", user.idNumber.ifBlank { "No registrada" })
                        ProfileInfoRow("Contacto WhatsApp", user.whatsappContact.ifBlank { "No registrado" })
                        ProfileInfoRow("Usuario", "@${user.username}")
                        ProfileInfoRow("Fecha de Creación", formatTimestampEs(user.createdAt))
                        ProfileInfoRow("Estado", if (user.isActive) "Activo" else "SUSPENDIDO")
                        ProfileInfoRow(
                            "Clasificación",
                            if (user.isExternalRental) {
                                "Externo / Renta${if (user.externalCompanyName.isNotBlank()) " (${user.externalCompanyName})" else ""}"
                            } else "Interno (Operación Corporativa)"
                        )
                        if (user.assignedRaffleName.isNotBlank()) {
                            ProfileInfoRow("Rifa Oficial Asignada", user.assignedRaffleName)
                        }
                        if (user.roleEnum.isStandardSeller) {
                            val resolvedBoothName = user.assignedBoothName.ifBlank {
                                allBooths.firstOrNull { it.assignedSellerId == user.id }?.name.orEmpty()
                            }
                            ProfileInfoRow(
                                "Puesto Asignado (RRHH)",
                                resolvedBoothName.ifBlank { "Sin puesto asignado" }
                            )
                        }
                        if (createdByUser != null) {
                            ProfileInfoRow("Creado por", "${createdByUser.fullName} (${createdByUser.roleEnum.labelEs})")
                        }
                        if (linkedAdmin != null) {
                            ProfileInfoRow("Administrador Asignado", "${linkedAdmin.fullName} (ID ${linkedAdmin.id.take(8).uppercase()})")
                        }
                    }
                }

                // Compensation & Operational Config
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Esquema de Pago y Operación", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                        ProfileInfoRow("Tipo de Pago", user.compensationDisplayLabel)
                        if (user.compEnum == CompensationType.PERCENTAGE) {
                            ProfileInfoRow("Comisión Activa", "${user.commissionPct}%")
                            ProfileInfoRow(
                                if (user.roleEnum.isStandardSeller) "Salario Fijo / Sorteos" else "Salario Mensual Fijo",
                                "Deshabilitado (Exclusivo Comisión %)"
                            )
                        } else if (user.isBiweeklyFixedSalary) {
                            ProfileInfoRow("Comisión", "Deshabilitada (Exclusivo Salario Fijo)")
                            ProfileInfoRow("Salario Fijo Quincenal", formatMoney(user.biweeklyFixedSalary))
                            if (user.roleEnum.isStandardSeller) {
                                ProfileInfoRow(
                                    "Equiv. Diario / Sorteos",
                                    "${formatMoney(user.dailyWage)} (S1:${formatSalaryFieldValue(user.shift1Wage)} / S2:${formatSalaryFieldValue(user.shift2Wage)} / S3:${formatSalaryFieldValue(user.shift3Wage)})"
                                )
                            }
                            ProfileInfoRow("Bono por Meta", formatMoney(user.goalBonusAmount))
                        } else {
                            ProfileInfoRow("Comisión", "Deshabilitada (Exclusivo Salario Fijo)")
                            if (user.roleEnum.isStandardSeller) {
                                ProfileInfoRow(
                                    "Salario Diario / Sorteos",
                                    "${formatMoney(user.dailyWage)} (S1:${user.shift1Wage.toInt()} / S2:${user.shift2Wage.toInt()} / S3:${user.shift3Wage.toInt()})"
                                )
                            } else {
                                val monthlyVal = if (user.monthlyFixedSalary > 0.0) user.monthlyFixedSalary else (user.dailyWage * 30.0)
                                ProfileInfoRow("Salario Mensual Fijo", formatMoney(monthlyVal))
                            }
                            ProfileInfoRow("Bono por Meta", formatMoney(user.goalBonusAmount))
                        }
                        if (user.roleEnum == UserRole.ADMINISTRATOR) {
                            val usedBooths = allBooths.count { it.adminId == user.id }
                            val usedRotators = allUsers.count { (it.administratorId == user.id || it.createdByUserId == user.id) && it.roleEnum == UserRole.ROTATOR }
                            ProfileInfoRow("Cuota de Puestos / Vendedores", "$usedBooths / ${user.maxBoothQuota}")
                            ProfileInfoRow("Cuota de Rotadores", "$usedRotators / ${user.maxRotatorsQuota}")
                            ProfileInfoRow("Gastos Operativos", "${user.operationalExpensePct}%")
                        }
                        if (user.isOfflineMode) {
                            ProfileInfoRow(
                                "Modo Offline",
                                "${if (user.offlineActiveAllowed) "ACTIVO" else "BLOQUEADO"} • Dispositivo: ${user.boundDeviceId.ifBlank { "Pendiente" }}"
                            )
                        }
                        ProfileInfoRow("Biometría Facial", if (user.facialBiometricEnabled) "Habilitada" else "Deshabilitada")
                    }
                }

                // Time-Blocked Earnings for this User
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = ImperialTeal.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Ganancias por Bloque de Tiempo", style = MaterialTheme.typography.labelLarge, color = ImperialTeal)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(EarningsTimeBlock.entries) { block ->
                                FilterChip(
                                    selected = selectedBlock == block,
                                    onClick = { selectedBlock = block },
                                    label = { Text(block.labelEs) }
                                )
                            }
                        }
                        ProfileInfoRow("Ventas Brutas (${selectedBlock.labelEs})", formatMoney(metrics.grossSales))
                        ProfileInfoRow("Boletos / Líneas", "${metrics.ticketCount}")
                        ProfileInfoRow("Pago / Comisión Estimada", formatMoney(metrics.estimatedEarnings))
                        ProfileInfoRow("Contribución Neta", formatMoney(metrics.netContribution))
                    }
                }

                if (!isOwner && actor.roleEnum == UserRole.MANAGEMENT) {
                    Surface(
                        color = RiskAmberContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Normativa Gerencia: Puede crear y consultar perfiles de usuarios. La modificación de información existente es facultad exclusiva del Dueño con 2FA obligatorio.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (isOwner) {
                Button(
                    onClick = { onRequestOwnerEdit(user) },
                    modifier = Modifier.testTag("profile_owner_edit_btn_${user.username}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Editar (Dueño 2FA)")
                }
            } else {
                Button(onClick = onDismiss) { Text("Cerrar") }
            }
        },
        dismissButton = {
            if (isOwner) {
                TextButton(onClick = onDismiss) { Text("Cerrar") }
            }
        }
    )
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(0.55f)
        )
    }
}

/**
 * Strictly Owner-Only User Modification Dialog requiring Mandatory Owner 2FA.
 */
@Composable
fun OwnerEditUserDialog(
    target: UserEntity,
    raffleNames: List<RaffleNameEntity>,
    onDismiss: () -> Unit,
    onSave: (
        fullName: String,
        idNumber: String,
        whatsappContact: String,
        role: UserRole,
        compType: CompensationType,
        fixedSalaryPeriod: FixedSalaryPeriod,
        commPct: Double,
        monthlyFixedSalary: Double,
        biweeklyFixedSalary: Double,
        s1: Double,
        s2: Double,
        s3: Double,
        bonus: Double,
        newPassword: String,
        facialBio: Boolean,
        assignedRaffleId: String,
        maxRotatorsQuota: Int,
        twoFactorCode: String
    ) -> Unit
) {
    var fullName by remember(target) { mutableStateOf(target.fullName) }
    var idNumber by remember(target) { mutableStateOf(target.idNumber) }
    var whatsappContact by remember(target) { mutableStateOf(sanitizeWhatsappContactInput(target.whatsappContact)) }
    var selectedRole by remember(target) { mutableStateOf(target.roleEnum) }
    var compType by remember(target) { mutableStateOf(target.compEnum) }
    var fixedSalaryPeriod by remember(target) { mutableStateOf(target.fixedSalaryPeriodEnum) }
    var commPctTxt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.PERCENTAGE) target.commissionPct.toString() else "")
    }
    var monthlySalaryTxt by remember(target) {
        val initialMonthly = when {
            target.compEnum != CompensationType.FIXED || target.isBiweeklyFixedSalary || target.roleEnum.isStandardSeller -> ""
            target.monthlyFixedSalary > 0.0 -> target.monthlyFixedSalary.toString()
            target.dailyWage > 0.0 -> (target.dailyWage * 30.0).toInt().toString()
            else -> ""
        }
        mutableStateOf(initialMonthly)
    }
    var biweeklySalaryTxt by remember(target) {
        val initialBiweekly = if (target.isBiweeklyFixedSalary && target.biweeklyFixedSalary > 0.0) {
            formatSalaryFieldValue(target.biweeklyFixedSalary)
        } else ""
        mutableStateOf(initialBiweekly)
    }
    var sellerFixedSalaryTxt by remember(target) {
        val initialTotal = if (target.compEnum == CompensationType.FIXED && !target.isBiweeklyFixedSalary && target.roleEnum.isStandardSeller) {
            target.shift1Wage + target.shift2Wage + target.shift3Wage
        } else 0.0
        mutableStateOf(if (initialTotal > 0.0) formatSalaryFieldValue(initialTotal) else "")
    }
    var s1Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED && target.roleEnum.isStandardSeller) formatSalaryFieldValue(target.shift1Wage) else "")
    }
    var s2Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED && target.roleEnum.isStandardSeller) formatSalaryFieldValue(target.shift2Wage) else "")
    }
    var s3Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED && target.roleEnum.isStandardSeller) formatSalaryFieldValue(target.shift3Wage) else "")
    }
    var bonusTxt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED) target.goalBonusAmount.toString() else "")
    }
    var rotatorsQuotaTxt by remember(target) {
        mutableStateOf(target.maxRotatorsQuota.toString())
    }
    var assignedRaffleId by remember(target, raffleNames) {
        mutableStateOf(
            target.assignedRaffleId.ifBlank { raffleNames.firstOrNull()?.id ?: "" }
        )
    }
    var newPassword by remember(target) { mutableStateOf("") }
    var facialBio by remember(target) { mutableStateOf(target.facialBiometricEnabled) }
    var twoFactorCode by remember(target) { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val editableRoles = when (target.roleEnum) {
        UserRole.OWNER -> listOf(UserRole.OWNER)
        UserRole.MANAGEMENT -> listOf(UserRole.MANAGEMENT, UserRole.ADMINISTRATOR, UserRole.CASHIER, UserRole.HR, UserRole.SELLER, UserRole.ROTATOR)
        else -> listOf(UserRole.ADMINISTRATOR, UserRole.CASHIER, UserRole.HR, UserRole.SELLER, UserRole.ROTATOR)
    }
    val usesPerDrawShifts = selectedRole.isStandardSeller

    fun applySellerFixedSalary(rawInput: String) {
        val sanitized = sanitizeDecimalInput(rawInput)
        sellerFixedSalaryTxt = sanitized
        localError = null
        val total = sanitized.toDoubleOrNull() ?: 0.0
        if (total > 0.0) {
            val dist = distributeSellerFixedSalaryByDraw(total)
            s1Txt = formatSalaryFieldValue(dist.shift1)
            s2Txt = formatSalaryFieldValue(dist.shift2)
            s3Txt = formatSalaryFieldValue(dist.shift3)
        } else {
            s1Txt = ""
            s2Txt = ""
            s3Txt = ""
        }
    }

    fun applyBiweeklyFixedSalary(rawInput: String, roleForComp: UserRole = selectedRole) {
        val sanitized = sanitizeDecimalInput(rawInput)
        biweeklySalaryTxt = sanitized
        localError = null
        val total = sanitized.toDoubleOrNull() ?: 0.0
        if (roleForComp.isStandardSeller) {
            if (total > 0.0) {
                val dailyEquiv = ((total / 15.0) * 100.0).roundToLong() / 100.0
                val dist = distributeSellerFixedSalaryByDraw(dailyEquiv)
                s1Txt = formatSalaryFieldValue(dist.shift1)
                s2Txt = formatSalaryFieldValue(dist.shift2)
                s3Txt = formatSalaryFieldValue(dist.shift3)
            } else {
                s1Txt = ""
                s2Txt = ""
                s3Txt = ""
            }
        }
    }

    fun syncSellerFixedSalaryFromShifts(s1: String, s2: String, s3: String) {
        val sum = (s1.toDoubleOrNull() ?: 0.0) + (s2.toDoubleOrNull() ?: 0.0) + (s3.toDoubleOrNull() ?: 0.0)
        if (fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY) {
            biweeklySalaryTxt = if (sum > 0.0) formatSalaryFieldValue(sum * 15.0) else ""
        } else {
            sellerFixedSalaryTxt = if (sum > 0.0) formatSalaryFieldValue(sum) else ""
        }
    }

    fun switchCompType(
        next: CompensationType,
        nextPeriod: FixedSalaryPeriod = fixedSalaryPeriod,
        roleForComp: UserRole = selectedRole
    ) {
        compType = next
        localError = null
        if (next == CompensationType.FIXED) {
            fixedSalaryPeriod = nextPeriod
            commPctTxt = ""
            if (nextPeriod == FixedSalaryPeriod.BIWEEKLY) {
                monthlySalaryTxt = ""
                sellerFixedSalaryTxt = ""
                val defaultBiweekly = if (roleForComp.isStandardSeller) "3000" else "7500"
                applyBiweeklyFixedSalary(biweeklySalaryTxt.ifBlank { defaultBiweekly }, roleForComp)
                if (!roleForComp.isStandardSeller) {
                    s1Txt = ""
                    s2Txt = ""
                    s3Txt = ""
                } else if (bonusTxt.isBlank()) {
                    bonusTxt = "25"
                }
            } else if (roleForComp.isStandardSeller) {
                monthlySalaryTxt = ""
                biweeklySalaryTxt = ""
                if (sellerFixedSalaryTxt.isBlank() && s1Txt.isBlank() && s2Txt.isBlank() && s3Txt.isBlank()) {
                    applySellerFixedSalary("40")
                    bonusTxt = "25"
                } else if (sellerFixedSalaryTxt.isNotBlank()) {
                    applySellerFixedSalary(sellerFixedSalaryTxt)
                } else {
                    syncSellerFixedSalaryFromShifts(s1Txt, s2Txt, s3Txt)
                }
            } else {
                sellerFixedSalaryTxt = ""
                biweeklySalaryTxt = ""
                s1Txt = ""
                s2Txt = ""
                s3Txt = ""
                if (monthlySalaryTxt.isBlank()) {
                    monthlySalaryTxt = "15000"
                }
            }
        } else {
            fixedSalaryPeriod = FixedSalaryPeriod.STANDARD
            monthlySalaryTxt = ""
            biweeklySalaryTxt = ""
            sellerFixedSalaryTxt = ""
            s1Txt = ""
            s2Txt = ""
            s3Txt = ""
            bonusTxt = ""
            if (commPctTxt.isBlank()) commPctTxt = "10"
        }
    }

    fun trySubmit() {
        val commVal = commPctTxt.toDoubleOrNull() ?: 0.0
        val monthlyVal = monthlySalaryTxt.toDoubleOrNull() ?: 0.0
        val biweeklyVal = biweeklySalaryTxt.toDoubleOrNull() ?: 0.0
        val s1Val = s1Txt.toDoubleOrNull() ?: 0.0
        val s2Val = s2Txt.toDoubleOrNull() ?: 0.0
        val s3Val = s3Txt.toDoubleOrNull() ?: 0.0
        val bonusVal = bonusTxt.toDoubleOrNull() ?: 0.0
        val rotatorsVal = rotatorsQuotaTxt.toIntOrNull() ?: target.maxRotatorsQuota
        val isBiweeklyMode = compType == CompensationType.FIXED && fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY
        when {
            fullName.trim().length < 2 -> localError = "El nombre completo es obligatorio."
            idNumber.trim().length < 4 -> localError = "El número de cédula/identificación es obligatorio (mín. 4 caracteres)."
            compType == CompensationType.PERCENTAGE && (commVal <= 0.0 || commVal > 50.0) ->
                localError = "Comisión % activa: ingrese un porcentaje mayor a 0% y hasta 50%."
            isBiweeklyMode && biweeklyVal <= 0.0 ->
                localError = "Salario Fijo Quincenal activo: ingrese un monto quincenal mayor a C$ 0."
            compType == CompensationType.FIXED && !isBiweeklyMode && usesPerDrawShifts && (s1Val + s2Val + s3Val <= 0.0) ->
                localError = "Salario Fijo activo: ingrese al menos un monto de sorteo mayor a C$ 0."
            compType == CompensationType.FIXED && !isBiweeklyMode && !usesPerDrawShifts && monthlyVal <= 0.0 ->
                localError = "Salario Mensual Fijo activo: ingrese un monto mensual mayor a C$ 0."
            selectedRole == UserRole.ADMINISTRATOR && assignedRaffleId.isBlank() ->
                localError = "Debe asignar un Nombre de Rifa oficial al Administrador."
            newPassword.isNotBlank() && newPassword.length < 6 -> localError = "La nueva contraseña debe tener al menos 6 caracteres."
            twoFactorCode.trim().length < 4 -> localError = "Ingrese el código 2FA obligatorio del Dueño."
            else -> {
                onSave(
                    fullName,
                    idNumber,
                    sanitizeWhatsappContactInput(whatsappContact),
                    selectedRole,
                    compType,
                    if (compType == CompensationType.FIXED) fixedSalaryPeriod else FixedSalaryPeriod.STANDARD,
                    if (compType == CompensationType.PERCENTAGE) commVal else 0.0,
                    if (compType == CompensationType.FIXED && !isBiweeklyMode && !usesPerDrawShifts) monthlyVal else 0.0,
                    if (isBiweeklyMode) biweeklyVal else 0.0,
                    if (compType == CompensationType.FIXED && usesPerDrawShifts) s1Val else 0.0,
                    if (compType == CompensationType.FIXED && usesPerDrawShifts) s2Val else 0.0,
                    if (compType == CompensationType.FIXED && usesPerDrawShifts) s3Val else 0.0,
                    if (compType == CompensationType.FIXED) bonusVal else 0.0,
                    newPassword,
                    facialBio,
                    assignedRaffleId,
                    rotatorsVal,
                    twoFactorCode.trim()
                )
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Editar Usuario (Exclusivo Dueño)", style = MaterialTheme.typography.titleLarge)
                Text(
                    "@${target.username} • Creado: ${formatTimestampEs(target.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (localError != null) {
                    Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(localError!!, color = RiskRed, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp))
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it; localError = null },
                    label = { Text("Nombre Completo *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_fullname_input")
                )
                OutlinedTextField(
                    value = idNumber,
                    onValueChange = { idNumber = it; localError = null },
                    label = { Text("Número de Cédula / Identificación *") },
                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_id_number_input")
                )
                OutlinedTextField(
                    value = whatsappContact,
                    onValueChange = { whatsappContact = sanitizeWhatsappContactInput(it); localError = null },
                    label = { Text("Contacto WhatsApp (solo números)") },
                    placeholder = { Text("Ej: 50588881234") },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_whatsapp_input")
                )

                if (target.roleEnum != UserRole.OWNER) {
                    Text("Rol del Usuario:", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(editableRoles) { r ->
                            FilterChip(
                                selected = selectedRole == r,
                                onClick = {
                                    selectedRole = r
                                    if (compType == CompensationType.FIXED) {
                                        switchCompType(CompensationType.FIXED, fixedSalaryPeriod, r)
                                    }
                                },
                                label = { Text(r.labelEs) }
                            )
                        }
                    }
                }

                if (selectedRole == UserRole.ADMINISTRATOR) {
                    Text("Nombre de Rifa Oficial Asignado *:", style = MaterialTheme.typography.labelLarge)
                    if (raffleNames.isEmpty()) {
                        Text("Agregue Nombres de Rifa oficiales en la pestaña Rifas primero.", color = RiskRed, style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(raffleNames, key = { it.id }) { rf ->
                                FilterChip(
                                    selected = assignedRaffleId == rf.id,
                                    onClick = { assignedRaffleId = rf.id; localError = null },
                                    label = { Text(rf.name) },
                                    modifier = Modifier.testTag("owner_edit_raffle_${rf.id}")
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = rotatorsQuotaTxt,
                        onValueChange = { rotatorsQuotaTxt = it.filter { c -> c.isDigit() }; localError = null },
                        label = { Text("Cantidad Máxima de Usuarios Rotadores") },
                        supportingText = { Text("Separado de la cuota de puestos/vendedores") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_edit_admin_rotators_input")
                    )
                }

                val isPctActive = compType == CompensationType.PERCENTAGE
                val isFixedActive = compType == CompensationType.FIXED
                val isBiweeklyActive = isFixedActive && fixedSalaryPeriod == FixedSalaryPeriod.BIWEEKLY

                Text("Tipo de Pago (Mutuamente Excluyente) *:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = isPctActive,
                            onClick = { switchCompType(CompensationType.PERCENTAGE, FixedSalaryPeriod.STANDARD) },
                            label = { Text(CompensationType.PERCENTAGE.labelEs) },
                            modifier = Modifier.testTag("owner_edit_comp_percentage")
                        )
                    }
                    item {
                        FilterChip(
                            selected = isFixedActive && !isBiweeklyActive,
                            onClick = { switchCompType(CompensationType.FIXED, FixedSalaryPeriod.STANDARD) },
                            label = {
                                Text(
                                    if (!usesPerDrawShifts) "Salario Fijo Mensual" else CompensationType.FIXED.labelEs
                                )
                            },
                            modifier = Modifier.testTag("owner_edit_comp_fixed")
                        )
                    }
                    item {
                        FilterChip(
                            selected = isBiweeklyActive,
                            onClick = { switchCompType(CompensationType.FIXED, FixedSalaryPeriod.BIWEEKLY) },
                            label = { Text(FixedSalaryPeriod.BIWEEKLY.labelEs) },
                            modifier = Modifier.testTag("owner_edit_comp_biweekly")
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = commPctTxt,
                        onValueChange = { commPctTxt = it.filter { c -> c.isDigit() || c == '.' }; localError = null },
                        enabled = isPctActive,
                        label = { Text("Comisión %") },
                        supportingText = { Text(if (isPctActive) "Obligatorio (> 0%)" else "Bloqueado (Fijo)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("owner_edit_commission_input")
                    )
                    OutlinedTextField(
                        value = bonusTxt,
                        onValueChange = { bonusTxt = it.filter { c -> c.isDigit() || c == '.' }; localError = null },
                        enabled = isFixedActive,
                        label = { Text("Bono Meta (C$)") },
                        supportingText = { Text(if (isFixedActive) "Opcional C$" else "Bloqueado (%)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("owner_edit_bonus_input")
                    )
                }

                if (isBiweeklyActive) {
                    val parsedBiweekly = biweeklySalaryTxt.toDoubleOrNull() ?: 0.0
                    val dailyEquivPreview = if (parsedBiweekly > 0.0) {
                        ((parsedBiweekly / 15.0) * 100.0).roundToLong() / 100.0
                    } else 0.0
                    OutlinedTextField(
                        value = biweeklySalaryTxt,
                        onValueChange = { applyBiweeklyFixedSalary(it) },
                        enabled = true,
                        label = { Text("Salario Fijo Quincenal (C$) *") },
                        leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                        supportingText = {
                            Text(
                                if (usesPerDrawShifts) {
                                    "Quincenal (15 días) • Equiv. diario: ${formatMoney(dailyEquivPreview)} • S1 30% / S2 30% / S3 40%"
                                } else {
                                    "Obligatorio (> C$ 0) • Monto quincenal (15 días) asignado al ${selectedRole.labelEs}"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_edit_biweekly_salary_input")
                    )
                    if (usesPerDrawShifts) {
                        Text(
                            text = "Jornada por Sorteo Equivalente (C$) — 30% / 30% / 40%:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = s1Txt,
                                onValueChange = {
                                    val next = sanitizeDecimalInput(it)
                                    s1Txt = next
                                    syncSellerFixedSalaryFromShifts(next, s2Txt, s3Txt)
                                    localError = null
                                },
                                label = { Text("S1 (30%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("owner_edit_s1_input"),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = s2Txt,
                                onValueChange = {
                                    val next = sanitizeDecimalInput(it)
                                    s2Txt = next
                                    syncSellerFixedSalaryFromShifts(s1Txt, next, s3Txt)
                                    localError = null
                                },
                                label = { Text("S2 (30%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("owner_edit_s2_input"),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = s3Txt,
                                onValueChange = {
                                    val next = sanitizeDecimalInput(it)
                                    s3Txt = next
                                    syncSellerFixedSalaryFromShifts(s1Txt, s2Txt, next)
                                    localError = null
                                },
                                label = { Text("S3 (40%)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f).testTag("owner_edit_s3_input"),
                                singleLine = true
                            )
                        }
                    }
                } else if (usesPerDrawShifts) {
                    OutlinedTextField(
                        value = sellerFixedSalaryTxt,
                        onValueChange = { applySellerFixedSalary(it) },
                        enabled = isFixedActive,
                        label = { Text("Salario Fijo (C$) *") },
                        leadingIcon = { Icon(Icons.Default.Payments, contentDescription = null) },
                        supportingText = {
                            Text(
                                if (isFixedActive) {
                                    "Distribución automática: S1 30% • S2 30% • S3 40%"
                                } else {
                                    "Bloqueado por Comisión %"
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_edit_seller_fixed_salary_input")
                    )
                    Text(
                        text = if (isFixedActive) "Jornada por Sorteo (C$) — 30% / 30% / 40% *:" else "Salario Fijo por Sorteo (Bloqueado por Comisión %):",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFixedActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = s1Txt,
                            onValueChange = {
                                val next = sanitizeDecimalInput(it)
                                s1Txt = next
                                syncSellerFixedSalaryFromShifts(next, s2Txt, s3Txt)
                                localError = null
                            },
                            enabled = isFixedActive,
                            label = { Text("S1 (30%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("owner_edit_s1_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = s2Txt,
                            onValueChange = {
                                val next = sanitizeDecimalInput(it)
                                s2Txt = next
                                syncSellerFixedSalaryFromShifts(s1Txt, next, s3Txt)
                                localError = null
                            },
                            enabled = isFixedActive,
                            label = { Text("S2 (30%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("owner_edit_s2_input"),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = s3Txt,
                            onValueChange = {
                                val next = sanitizeDecimalInput(it)
                                s3Txt = next
                                syncSellerFixedSalaryFromShifts(s1Txt, s2Txt, next)
                                localError = null
                            },
                            enabled = isFixedActive,
                            label = { Text("S3 (40%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("owner_edit_s3_input"),
                            singleLine = true
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = monthlySalaryTxt,
                        onValueChange = { monthlySalaryTxt = it.filter { c -> c.isDigit() || c == '.' }; localError = null },
                        enabled = isFixedActive,
                        label = { Text("Salario Mensual Fijo (C$) *") },
                        supportingText = {
                            Text(if (isFixedActive) "Obligatorio (> C$ 0) • Monto mensual" else "Bloqueado por Comisión %")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("owner_edit_monthly_salary_input")
                    )
                }

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; localError = null },
                    label = { Text("Nueva Contraseña (opcional, mín. 6)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_password_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Biometría Facial Habilitada", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = facialBio, onCheckedChange = { facialBio = it })
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = twoFactorCode,
                    onValueChange = { twoFactorCode = it.filter { c -> c.isDigit() }.take(6); localError = null },
                    label = { Text("Código 2FA Obligatorio del Dueño *") },
                    leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, tint = BurnishedGold) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_2fa_input")
                )

                SwipeToConfirmBar(
                    label = "Deslizar para Autorizar Edición (2FA)",
                    confirmColor = BurnishedGold,
                    onConfirmed = { trySubmit() },
                    testTagPrefix = "owner_edit_user_swipe"
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { trySubmit() },
                modifier = Modifier.testTag("owner_edit_user_confirm_btn")
            ) {
                Text("Guardar (2FA)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
