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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.*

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

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("central_time_blocked_earnings_card"),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.QueryStats, contentDescription = null, tint = ImperialTeal)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ganancias por Bloque de Tiempo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Consulta ejecutiva en Córdobas (C$) sobre los ${filteredUsers.size} usuarios filtrados",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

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
                        ProfileInfoRow("Tipo de Pago", user.compEnum.labelEs)
                        if (user.compEnum == CompensationType.PERCENTAGE) {
                            ProfileInfoRow("Comisión Activa", "${user.commissionPct}%")
                            ProfileInfoRow("Salario Fijo / Sorteos", "Deshabilitado (Exclusivo Comisión %)")
                        } else {
                            ProfileInfoRow("Comisión", "Deshabilitada (Exclusivo Salario Fijo)")
                            ProfileInfoRow(
                                "Salario Diario / Sorteos",
                                "${formatMoney(user.dailyWage)} (S1:${user.shift1Wage.toInt()} / S2:${user.shift2Wage.toInt()} / S3:${user.shift3Wage.toInt()})"
                            )
                            ProfileInfoRow("Bono por Meta", formatMoney(user.goalBonusAmount))
                        }
                        if (user.roleEnum == UserRole.ADMINISTRATOR) {
                            val usedBooths = allBooths.count { it.adminId == user.id }
                            ProfileInfoRow("Cuota de Puestos", "$usedBooths / ${user.maxBoothQuota}")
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
        role: UserRole,
        compType: CompensationType,
        commPct: Double,
        s1: Double,
        s2: Double,
        s3: Double,
        bonus: Double,
        newPassword: String,
        facialBio: Boolean,
        assignedRaffleId: String,
        twoFactorCode: String
    ) -> Unit
) {
    var fullName by remember(target) { mutableStateOf(target.fullName) }
    var idNumber by remember(target) { mutableStateOf(target.idNumber) }
    var selectedRole by remember(target) { mutableStateOf(target.roleEnum) }
    var compType by remember(target) { mutableStateOf(target.compEnum) }
    var commPctTxt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.PERCENTAGE) target.commissionPct.toString() else "")
    }
    var s1Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED) target.shift1Wage.toString() else "")
    }
    var s2Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED) target.shift2Wage.toString() else "")
    }
    var s3Txt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED) target.shift3Wage.toString() else "")
    }
    var bonusTxt by remember(target) {
        mutableStateOf(if (target.compEnum == CompensationType.FIXED) target.goalBonusAmount.toString() else "")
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

    val editableRoles = if (target.roleEnum == UserRole.OWNER) {
        listOf(UserRole.OWNER)
    } else {
        listOf(UserRole.MANAGEMENT, UserRole.ADMINISTRATOR, UserRole.CASHIER, UserRole.HR, UserRole.SELLER, UserRole.ROTATOR)
    }

    fun switchCompType(next: CompensationType) {
        compType = next
        localError = null
        if (next == CompensationType.FIXED) {
            commPctTxt = ""
            if (s1Txt.isBlank() && s2Txt.isBlank() && s3Txt.isBlank()) {
                s1Txt = "12"
                s2Txt = "12"
                s3Txt = "16"
                bonusTxt = "25"
            }
        } else {
            s1Txt = ""
            s2Txt = ""
            s3Txt = ""
            bonusTxt = ""
            if (commPctTxt.isBlank()) commPctTxt = "10"
        }
    }

    fun trySubmit() {
        val commVal = commPctTxt.toDoubleOrNull() ?: 0.0
        val s1Val = s1Txt.toDoubleOrNull() ?: 0.0
        val s2Val = s2Txt.toDoubleOrNull() ?: 0.0
        val s3Val = s3Txt.toDoubleOrNull() ?: 0.0
        val bonusVal = bonusTxt.toDoubleOrNull() ?: 0.0
        when {
            fullName.trim().length < 2 -> localError = "El nombre completo es obligatorio."
            idNumber.trim().length < 4 -> localError = "El número de cédula/identificación es obligatorio (mín. 4 caracteres)."
            compType == CompensationType.PERCENTAGE && (commVal <= 0.0 || commVal > 50.0) ->
                localError = "Comisión % activa: ingrese un porcentaje mayor a 0% y hasta 50%."
            compType == CompensationType.FIXED && (s1Val + s2Val + s3Val <= 0.0) ->
                localError = "Salario Fijo activo: ingrese al menos un monto de sorteo mayor a C$ 0."
            selectedRole == UserRole.ADMINISTRATOR && assignedRaffleId.isBlank() ->
                localError = "Debe asignar un Nombre de Rifa oficial al Administrador."
            newPassword.isNotBlank() && newPassword.length < 6 -> localError = "La nueva contraseña debe tener al menos 6 caracteres."
            twoFactorCode.trim().length < 4 -> localError = "Ingrese el código 2FA obligatorio del Dueño."
            else -> {
                onSave(
                    fullName,
                    idNumber,
                    selectedRole,
                    compType,
                    if (compType == CompensationType.PERCENTAGE) commVal else 0.0,
                    if (compType == CompensationType.FIXED) s1Val else 0.0,
                    if (compType == CompensationType.FIXED) s2Val else 0.0,
                    if (compType == CompensationType.FIXED) s3Val else 0.0,
                    if (compType == CompensationType.FIXED) bonusVal else 0.0,
                    newPassword,
                    facialBio,
                    assignedRaffleId,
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
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("owner_edit_id_number_input")
                )

                if (target.roleEnum != UserRole.OWNER) {
                    Text("Rol del Usuario:", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(editableRoles) { r ->
                            FilterChip(
                                selected = selectedRole == r,
                                onClick = { selectedRole = r },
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
                }

                Text("Tipo de Pago (Mutuamente Excluyente) *:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompensationType.entries.forEach { ct ->
                        FilterChip(
                            selected = compType == ct,
                            onClick = { switchCompType(ct) },
                            label = { Text(ct.labelEs) },
                            modifier = Modifier.testTag("owner_edit_comp_${ct.name.lowercase()}")
                        )
                    }
                }

                val isPctActive = compType == CompensationType.PERCENTAGE
                val isFixedActive = compType == CompensationType.FIXED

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

                Text(
                    text = if (isFixedActive) "Salario Fijo por Sorteo (C$) *:" else "Salario Fijo por Sorteo (Bloqueado por Comisión %):",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isFixedActive) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = s1Txt, onValueChange = { s1Txt = it.filter { c -> c.isDigit() || c == '.' }; localError = null }, enabled = isFixedActive, label = { Text("S1") }, modifier = Modifier.weight(1f).testTag("owner_edit_s1_input"), singleLine = true)
                    OutlinedTextField(value = s2Txt, onValueChange = { s2Txt = it.filter { c -> c.isDigit() || c == '.' }; localError = null }, enabled = isFixedActive, label = { Text("S2") }, modifier = Modifier.weight(1f).testTag("owner_edit_s2_input"), singleLine = true)
                    OutlinedTextField(value = s3Txt, onValueChange = { s3Txt = it.filter { c -> c.isDigit() || c == '.' }; localError = null }, enabled = isFixedActive, label = { Text("S3") }, modifier = Modifier.weight(1f).testTag("owner_edit_s3_input"), singleLine = true)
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
