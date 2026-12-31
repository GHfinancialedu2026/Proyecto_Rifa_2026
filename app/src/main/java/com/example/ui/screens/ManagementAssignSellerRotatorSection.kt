package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlin.math.roundToLong

/**
 * Management / Owner dedicated menu: Create a Seller or Rotator (Fixed Salary or Commission)
 * and assign them to an Administrator ONLY when that Administrator has not reached their max user quota.
 */
fun LazyListScope.managementCreateAssignSellerRotatorItems(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    item(key = "mgmt_create_assign_seller_rotator_root") {
        ManagementCreateAssignSellerRotatorCard(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
private fun ManagementCreateAssignSellerRotatorCard(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val activeAdmins = remember(uiState.users) {
        uiState.users
            .filter { it.roleEnum == UserRole.ADMINISTRATOR && it.isActive && !it.isLiquidated }
            .sortedBy { it.fullName.lowercase() }
    }

    var selectedRole by remember { mutableStateOf(UserRole.SELLER) }
    var selectedAdminId by remember { mutableStateOf("") }

    // Count active (non-liquidated) Sellers (including booth-assigned sellers) and occupied booths per Administrator
    val occupiedBoothsByAdmin = remember(uiState.booths, activeAdmins) {
        activeAdmins.associate { adm ->
            val occupied = uiState.booths.count { b ->
                b.adminId == adm.id && b.assignedSellerId.isNotBlank()
            }
            adm.id to occupied
        }
    }
    val sellerCountByAdmin = remember(uiState.users, uiState.booths, activeAdmins) {
        activeAdmins.associate { adm ->
            val boothSellerIds = uiState.booths
                .filter { it.adminId == adm.id && it.assignedSellerId.isNotBlank() }
                .map { it.assignedSellerId }
                .toSet()
            val linkedSellers = uiState.users.count { u ->
                !u.isLiquidated && u.roleEnum == UserRole.SELLER &&
                    (u.administratorId == adm.id || u.createdByUserId == adm.id || u.id in boothSellerIds)
            }
            adm.id to maxOf(linkedSellers, boothSellerIds.size)
        }
    }
    val rotatorCountByAdmin = remember(uiState.users, activeAdmins) {
        activeAdmins.associate { adm ->
            adm.id to uiState.users.count { u ->
                !u.isLiquidated && u.roleEnum == UserRole.ROTATOR &&
                    (u.administratorId == adm.id || u.createdByUserId == adm.id)
            }
        }
    }

    var blockedAdminNotice by remember { mutableStateOf<String?>(null) }

    fun isAdminAtMaxForRole(adm: UserEntity, role: UserRole): Boolean {
        return when (role) {
            UserRole.SELLER -> adm.maxBoothQuota <= 0 || (sellerCountByAdmin[adm.id] ?: 0) >= adm.maxBoothQuota
            UserRole.ROTATOR -> adm.maxRotatorsQuota <= 0 || (rotatorCountByAdmin[adm.id] ?: 0) >= adm.maxRotatorsQuota
            else -> false
        }
    }

    fun remainingForRole(adm: UserEntity, role: UserRole): Int {
        return when (role) {
            UserRole.SELLER -> (adm.maxBoothQuota - (sellerCountByAdmin[adm.id] ?: 0)).coerceAtLeast(0)
            UserRole.ROTATOR -> (adm.maxRotatorsQuota - (rotatorCountByAdmin[adm.id] ?: 0)).coerceAtLeast(0)
            else -> 0
        }
    }

    val eligibleAdmins = remember(activeAdmins, selectedRole, sellerCountByAdmin, rotatorCountByAdmin) {
        activeAdmins.filter { !isAdminAtMaxForRole(it, selectedRole) }
    }

    // Automatically select the first available administrator with free quota when switching role or loading
    val resolvedAdmin = remember(selectedAdminId, activeAdmins, eligibleAdmins, selectedRole) {
        val current = activeAdmins.firstOrNull { it.id == selectedAdminId }
        if (current != null && !isAdminAtMaxForRole(current, selectedRole)) {
            current
        } else {
            eligibleAdmins.firstOrNull()
        }
    }
    LaunchedEffect(resolvedAdmin?.id) {
        if (resolvedAdmin != null && selectedAdminId != resolvedAdmin.id) {
            selectedAdminId = resolvedAdmin.id
        } else if (resolvedAdmin == null && selectedAdminId.isNotBlank()) {
            selectedAdminId = ""
        }
    }

    // Form state
    var fullName by remember { mutableStateOf("") }
    var idNumber by remember { mutableStateOf("") }
    var whatsappContact by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var compType by remember { mutableStateOf(CompensationType.FIXED) }
    var fixedPeriod by remember { mutableStateOf(FixedSalaryPeriod.STANDARD) }
    var commPctTxt by remember { mutableStateOf("10") }
    var biweeklySalaryTxt by remember { mutableStateOf("3000") }
    var dailySalaryTxt by remember { mutableStateOf("400") }
    var s1Txt by remember { mutableStateOf("120") }
    var s2Txt by remember { mutableStateOf("120") }
    var s3Txt by remember { mutableStateOf("160") }
    var bonusTxt by remember { mutableStateOf("0") }
    var isOffline by remember { mutableStateOf(false) }
    var facialBio by remember { mutableStateOf(false) }

    fun applyDailySalary(raw: String) {
        val clean = sanitizeDecimalInput(raw)
        dailySalaryTxt = clean
        val total = clean.toDoubleOrNull() ?: 0.0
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

    fun applyBiweekly(raw: String) {
        val clean = sanitizeDecimalInput(raw)
        biweeklySalaryTxt = clean
        val total = clean.toDoubleOrNull() ?: 0.0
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

    fun syncFromShifts(nextS1: String, nextS2: String, nextS3: String) {
        val sum = (nextS1.toDoubleOrNull() ?: 0.0) + (nextS2.toDoubleOrNull() ?: 0.0) + (nextS3.toDoubleOrNull() ?: 0.0)
        if (fixedPeriod == FixedSalaryPeriod.BIWEEKLY) {
            biweeklySalaryTxt = if (sum > 0.0) formatSalaryFieldValue(sum * 15.0) else ""
        } else {
            dailySalaryTxt = if (sum > 0.0) formatSalaryFieldValue(sum) else ""
        }
    }

    val isPct = compType == CompensationType.PERCENTAGE
    val isFixed = compType == CompensationType.FIXED
    val isBiweekly = isFixed && fixedPeriod == FixedSalaryPeriod.BIWEEKLY
    val parsedComm = commPctTxt.toDoubleOrNull() ?: 0.0
    val parsedBiweekly = biweeklySalaryTxt.toDoubleOrNull() ?: 0.0
    val parsedShiftSum = (s1Txt.toDoubleOrNull() ?: 0.0) + (s2Txt.toDoubleOrNull() ?: 0.0) + (s3Txt.toDoubleOrNull() ?: 0.0)
    val isCompValid = when {
        isPct -> parsedComm > 0.0 && parsedComm <= 50.0
        isBiweekly -> parsedBiweekly > 0.0
        else -> parsedShiftSum > 0.0
    }
    val canSubmit = resolvedAdmin != null &&
        !isAdminAtMaxForRole(resolvedAdmin, selectedRole) &&
        fullName.trim().length >= 2 &&
        idNumber.trim().length >= 4 &&
        username.trim().length >= 3 &&
        password.length >= 6 &&
        isCompValid

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mgmt_create_assign_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Highlighted Header Banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MidnightNavy,
            border = BorderStroke(1.5.dp, BurnishedGold),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(MidnightNavy, InfoBlue)))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = BurnishedGold.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, BurnishedGoldLight)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonAddAlt1,
                        contentDescription = null,
                        tint = BurnishedGoldLight,
                        modifier = Modifier.padding(8.dp).size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Alta de Vendedor / Rotador (Gerencia)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Crea usuarios de Salario Fijo o Comisión y asígnalos a un Administrador con cupo disponible.",
                        style = MaterialTheme.typography.labelSmall,
                        color = BurnishedGoldLight
                    )
                }
            }
        }

        // Step 1: Role Selection
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "1. Tipo de Usuario a Crear",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedRole == UserRole.SELLER,
                        onClick = { selectedRole = UserRole.SELLER },
                        leadingIcon = {
                            Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        label = { Text("Vendedor", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_assign_role_seller")
                    )
                    FilterChip(
                        selected = selectedRole == UserRole.ROTATOR,
                        onClick = { selectedRole = UserRole.ROTATOR },
                        leadingIcon = {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        label = { Text("Rotador", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_assign_role_rotator")
                    )
                }
            }
        }

        // Step 2: Select Administrator (Quota strictly enforced)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                        text = "2. Asignar a Administrador",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Surface(
                        color = if (eligibleAdmins.isNotEmpty()) RiskGreen.copy(alpha = 0.14f) else RiskRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${eligibleAdmins.size}/${activeAdmins.size} con cupo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (eligibleAdmins.isNotEmpty()) RiskGreen else RiskRed,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (activeAdmins.isEmpty()) {
                    Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No existen Administradores activos registrados. Cree primero un Administrador en la pestaña 'Admins'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    if (eligibleAdmins.isEmpty()) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.5.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mgmt_assign_fixed_seller_denied_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Block, contentDescription = null, tint = RiskRed, modifier = Modifier.size(22.dp))
                                Text(
                                    text = if (selectedRole == UserRole.SELLER) {
                                        "Registro denegado: Ningún administrador tiene espacio disponible para asignar un vendedor. No se permite agregar vendedores (especialmente de pago fijo) para evitar incluirlos en nómina sin asignación activa."
                                    } else {
                                        "Todos los administradores alcanzaron su tope máximo de rotadores. Amplíe la cuota en 'Admins' para asignar nuevos rotadores."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    }

                    blockedAdminNotice?.let { notice ->
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mgmt_assign_blocked_admin_notice")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = notice,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RiskRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    activeAdmins.forEach { adm ->
                        val usedSellers = sellerCountByAdmin[adm.id] ?: 0
                        val occupiedBooths = occupiedBoothsByAdmin[adm.id] ?: 0
                        val usedRotators = rotatorCountByAdmin[adm.id] ?: 0
                        val atLimit = isAdminAtMaxForRole(adm, selectedRole)
                        val remaining = remainingForRole(adm, selectedRole)
                        val isSelected = resolvedAdmin?.id == adm.id && !atLimit

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                atLimit -> RiskRedContainer.copy(alpha = 0.45f)
                                isSelected -> InfoBlue.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = when {
                                    atLimit -> RiskRed.copy(alpha = 0.5f)
                                    isSelected -> InfoBlue
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable {
                                    if (atLimit) {
                                        blockedAdminNotice = if (selectedRole == UserRole.SELLER) {
                                            "Denegado: ${adm.fullName} no tiene espacio disponible para asignar un vendedor ($usedSellers/${adm.maxBoothQuota} ocupados). No se puede agregar un vendedor de pago fijo sin cupo activo."
                                        } else {
                                            "Denegado: ${adm.fullName} alcanzó su tope máximo de rotadores ($usedRotators/${adm.maxRotatorsQuota})."
                                        }
                                    } else {
                                        blockedAdminNotice = null
                                        selectedAdminId = adm.id
                                    }
                                }
                                .testTag("mgmt_assign_admin_row_${adm.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (atLimit) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = "Sin espacio disponible",
                                        tint = RiskRed,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = {
                                            blockedAdminNotice = null
                                            selectedAdminId = adm.id
                                        }
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = adm.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (atLimit) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        ClassificationBadge(isExternal = adm.isExternalRental)
                                    }
                                    Text(
                                        text = "@${adm.username}${if (adm.assignedRaffleName.isNotBlank()) " • Rifa: ${adm.assignedRaffleName}" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Vendedores: $usedSellers/${adm.maxBoothQuota} (Puestos: $occupiedBooths/${adm.maxBoothQuota}) • Rotadores: $usedRotators/${adm.maxRotatorsQuota}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (atLimit) RiskRed else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Surface(
                                    color = if (atLimit) RiskRed else RiskGreen.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (atLimit) "SIN ESPACIO" else "$remaining disp.",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (atLimit) Color.White else RiskGreen,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Step 3: User Credentials & Compensation Form (strictly blocked if no Administrator has available space)
        val hasAvailableSpaceForCreation = resolvedAdmin != null && !isAdminAtMaxForRole(resolvedAdmin, selectedRole)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "3. Datos del ${selectedRole.labelEs} y Modalidad de Pago",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!hasAvailableSpaceForCreation) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_assign_form_locked_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = RiskRed, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "Creación de ${selectedRole.labelEs} Bloqueada",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                            }
                            Text(
                                text = if (selectedRole == UserRole.SELLER) {
                                    "Ningún administrador tiene espacio disponible para asignar un vendedor. Se deniega el alta para evitar registrar vendedores de pago fijo en nómina sin un espacio activo asignado."
                                } else {
                                    "Ningún administrador tiene espacio disponible para asignar un rotador."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed
                            )
                        }
                    }
                } else {
                    val activeTarget = resolvedAdmin!!
                    val freeSlots = remainingForRole(activeTarget, selectedRole)
                    val usedSlots = if (selectedRole == UserRole.SELLER) (sellerCountByAdmin[activeTarget.id] ?: 0) else (rotatorCountByAdmin[activeTarget.id] ?: 0)
                    val maxSlots = if (selectedRole == UserRole.SELLER) activeTarget.maxBoothQuota else activeTarget.maxRotatorsQuota
                    Surface(
                        color = RiskGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_assign_space_verified_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(18.dp))
                            Text(
                                text = "Espacio verificado en ${activeTarget.fullName}: $freeSlots disponible(s) ($usedSlots/$maxSlots ocupados)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskGreen
                            )
                        }
                    }
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Nombre Completo *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("mgmt_assign_fullname_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = idNumber,
                        onValueChange = { idNumber = it },
                        label = { Text("Cédula *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("mgmt_assign_id_input")
                    )
                    OutlinedTextField(
                        value = whatsappContact,
                        onValueChange = { whatsappContact = sanitizeWhatsappContactInput(it) },
                        label = { Text("WhatsApp") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("mgmt_assign_whatsapp_input")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Usuario (mín. 3) *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("mgmt_assign_username_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Contraseña (mín. 6) *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("mgmt_assign_password_input")
                    )
                }

                HorizontalDivider()
                Text(
                    text = "Modalidad de Pago *",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = isFixed && !isBiweekly,
                        onClick = {
                            compType = CompensationType.FIXED
                            fixedPeriod = FixedSalaryPeriod.STANDARD
                            if (dailySalaryTxt.isBlank()) applyDailySalary("400")
                        },
                        label = { Text("Salario Fijo", maxLines = 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mgmt_assign_comp_fixed")
                    )
                    FilterChip(
                        selected = isBiweekly,
                        onClick = {
                            compType = CompensationType.FIXED
                            fixedPeriod = FixedSalaryPeriod.BIWEEKLY
                            if (biweeklySalaryTxt.isBlank()) applyBiweekly("3000") else applyBiweekly(biweeklySalaryTxt)
                        },
                        label = { Text("Fijo Quinc.", maxLines = 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mgmt_assign_comp_biweekly")
                    )
                    FilterChip(
                        selected = isPct,
                        onClick = {
                            compType = CompensationType.PERCENTAGE
                            fixedPeriod = FixedSalaryPeriod.STANDARD
                            if (commPctTxt.isBlank()) commPctTxt = "10"
                        },
                        label = { Text("Comisión %", maxLines = 1) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("mgmt_assign_comp_commission")
                    )
                }

                if (isPct) {
                    OutlinedTextField(
                        value = commPctTxt,
                        onValueChange = { commPctTxt = sanitizeDecimalInput(it) },
                        label = { Text("Porcentaje de Comisión (%) *") },
                        supportingText = { Text("Mayor a 0% y hasta 50%") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("mgmt_assign_comm_input")
                    )
                } else {
                    if (isBiweekly) {
                        val dailyEq = if (parsedBiweekly > 0.0) ((parsedBiweekly / 15.0) * 100.0).roundToLong() / 100.0 else 0.0
                        OutlinedTextField(
                            value = biweeklySalaryTxt,
                            onValueChange = { applyBiweekly(it) },
                            label = { Text("Salario Fijo Quincenal (C$) *") },
                            supportingText = { Text("Equiv. diario: ${formatMoney(dailyEq)} • Turnos 30% / 30% / 40%") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mgmt_assign_biweekly_input")
                        )
                    } else {
                        OutlinedTextField(
                            value = dailySalaryTxt,
                            onValueChange = { applyDailySalary(it) },
                            label = { Text("Salario Fijo por Día (C$) *") },
                            supportingText = { Text("Distribución automática: S1 30% • S2 30% • S3 40%") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("mgmt_assign_daily_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = s1Txt,
                            onValueChange = {
                                val v = sanitizeDecimalInput(it)
                                s1Txt = v
                                syncFromShifts(v, s2Txt, s3Txt)
                            },
                            label = { Text("Mañana (S1)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = s2Txt,
                            onValueChange = {
                                val v = sanitizeDecimalInput(it)
                                s2Txt = v
                                syncFromShifts(s1Txt, v, s3Txt)
                            },
                            label = { Text("Tarde (S2)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = s3Txt,
                            onValueChange = {
                                val v = sanitizeDecimalInput(it)
                                s3Txt = v
                                syncFromShifts(s1Txt, s2Txt, v)
                            },
                            label = { Text("Noche (S3)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = bonusTxt,
                        onValueChange = { bonusTxt = sanitizeDecimalInput(it) },
                        label = { Text("Bono Meta (C$, opcional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Modo Exclusivamente Offline", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isOffline, onCheckedChange = { isOffline = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Habilitar Biometría Facial", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = facialBio, onCheckedChange = { facialBio = it })
                }

                Button(
                    enabled = canSubmit,
                    onClick = {
                        val targetAdmin = resolvedAdmin ?: return@Button
                        if (isAdminAtMaxForRole(targetAdmin, selectedRole)) {
                            blockedAdminNotice = "Registro denegado: ${targetAdmin.fullName} ya no tiene espacio disponible para asignar un ${selectedRole.labelEs.lowercase()}."
                            return@Button
                        }
                        val s1 = if (isFixed) (s1Txt.toDoubleOrNull() ?: 0.0) else 0.0
                        val s2 = if (isFixed) (s2Txt.toDoubleOrNull() ?: 0.0) else 0.0
                        val s3 = if (isFixed) (s3Txt.toDoubleOrNull() ?: 0.0) else 0.0
                        val biweeklyVal = if (isBiweekly) parsedBiweekly else 0.0
                        val effDaily = when {
                            isBiweekly -> ((biweeklyVal / 15.0) * 100.0).roundToLong() / 100.0
                            isFixed -> s1 + s2 + s3
                            else -> 0.0
                        }
                        viewModel.createUser(
                            username = username.trim(),
                            fullName = fullName.trim(),
                            idNumber = idNumber.trim(),
                            whatsappContact = sanitizeWhatsappContactInput(whatsappContact),
                            password = password,
                            role = selectedRole,
                            isExternalRental = targetAdmin.isExternalRental,
                            externalTenantName = targetAdmin.externalCompanyName,
                            maxBoothQuota = 1,
                            maxRotatorsQuota = 0,
                            operationalExpensePct = 0.0,
                            isOfflineMode = isOffline,
                            compensationType = compType,
                            fixedSalaryPeriod = if (isFixed) fixedPeriod else FixedSalaryPeriod.STANDARD,
                            commissionPct = if (isPct) parsedComm else 0.0,
                            monthlyFixedSalary = 0.0,
                            biweeklyFixedSalary = biweeklyVal,
                            dailyWage = effDaily,
                            shift1Wage = s1,
                            shift2Wage = s2,
                            shift3Wage = s3,
                            goalBonusAmount = if (isFixed) (bonusTxt.toDoubleOrNull() ?: 0.0) else 0.0,
                            facialBiometricEnabled = facialBio,
                            assignedAdministratorId = targetAdmin.id,
                            assignedRaffleId = targetAdmin.assignedRaffleId
                        )
                        // Reset identity fields for next user creation
                        fullName = ""
                        idNumber = ""
                        whatsappContact = ""
                        username = ""
                        password = ""
                    },
                    colors = com.example.ui.components.createActionButtonColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("mgmt_create_assign_submit_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (resolvedAdmin != null) {
                            "Crear ${selectedRole.labelEs} y Asignar a ${resolvedAdmin.fullName}"
                        } else {
                            "Sin Administrador con Cupo Disponible"
                        },
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }
        }

        // Live preview of Sellers & Rotators assigned to the currently selected Administrator
        if (resolvedAdmin != null) {
            val assignedTeam = remember(uiState.users, resolvedAdmin.id) {
                uiState.users
                    .filter {
                        !it.isLiquidated &&
                            it.roleEnum.isStandardSeller &&
                            (it.administratorId == resolvedAdmin.id || it.createdByUserId == resolvedAdmin.id)
                    }
                    .sortedByDescending { it.effectiveStartDateMillis }
            }
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Equipo Actual de ${resolvedAdmin.fullName} (${assignedTeam.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (assignedTeam.isEmpty()) {
                        Text(
                            text = "Aún no tiene vendedores ni rotadores asignados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        assignedTeam.forEach { member ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${member.fullName} (@${member.username})",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = member.compensationDisplayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                RoleChip(role = member.roleEnum)
                            }
                        }
                    }
                }
            }
        }
    }
}
