package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AuditLogEntity
import com.example.data.local.BoothEntity
import com.example.data.local.CollectionInvoiceDiscountEntity
import com.example.data.local.CompensationType
import com.example.data.local.InvoiceDiscountType
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.CajaAdminCollectionEngine
import com.example.data.repository.FixedDiscountModificationReport
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Inner submenu switcher inside Departamento de Caja -> Descuentos. */
enum class CajaDescuentosInnerTab(val labelEs: String, val icon: ImageVector) {
    DESCUENTOS("Descuentos", Icons.Default.Percent),
    DESCUENTOS_FIJOS("Descuentos Fijos", Icons.Default.HomeWork)
}

/** Sub-views inside Descuentos Fijos. */
private enum class DescuentosFijosSubView(val labelEs: String, val icon: ImageVector) {
    FIJOS("Descuentos", Icons.Default.ReceiptLong),
    PAGAR_MENSUAL("Pagar Mes", Icons.Default.Payments),
    ESTADO_PAGOS("Estado Pagos", Icons.Default.FactCheck),
    PUESTOS("Puestos", Icons.Default.Storefront),
    AUDITORIA("Auditoría", Icons.Default.HistoryEdu)
}

private enum class FixedPaymentStatusFilter(val labelEs: String, val icon: ImageVector) {
    ALL("Todos", Icons.Default.ListAlt),
    PAID("Pagados", Icons.Default.CheckCircle),
    PENDING("Pendientes", Icons.Default.Schedule)
}

/**
 * Top submenu bar inside Departamento de Caja -> Descuentos allowing quick navigation
 * between declared invoice discounts (`Descuentos`) and booth fixed discounts (`Descuentos Fijos`).
 */
@Composable
fun CajaDescuentosInnerTabBar(
    selectedTab: CajaDescuentosInnerTab,
    fixedDiscountsCount: Int,
    onSelectTab: (CajaDescuentosInnerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("caja_descuentos_inner_tab_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CajaDescuentosInnerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val label = if (tab == CajaDescuentosInnerTab.DESCUENTOS_FIJOS && fixedDiscountsCount > 0) {
                    "Descuentos Fijos ($fixedDiscountsCount)"
                } else {
                    tab.labelEs
                }
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_descuentos_inner_tab_${tab.name.lowercase(Locale.ROOT)}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = label,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Main `Descuentos Fijos` submenu content inside Departamento de Caja -> Descuentos.
 * Enforces congruence with existing Fixed-Pay booths (at most 1 Alquiler + 1 Energía per booth),
 * supports monthly payment recording (Tipo, Cantidad, Puesto, Fecha), payment status tracking
 * by bi-monthly intervals (01-15 and 16-30/31), viewing all booths (Fixed-Pay & Commission),
 * and permanent modification/payment audit logs.
 */
fun LazyListScope.cajaDescuentosFijosMenuItems(
    allDiscounts: List<CollectionInvoiceDiscountEntity>,
    booths: List<BoothEntity>,
    users: List<UserEntity>,
    auditLogs: List<AuditLogEntity>,
    canManageFixedDiscounts: Boolean,
    timeZone: TimeZone,
    nowMillis: Long,
    decryptAuditDetails: (String) -> String,
    onCreateFixedDiscount: (
        booth: BoothEntity,
        admin: UserEntity,
        type: InvoiceDiscountType,
        amount: Double,
        detail: String
    ) -> Unit,
    onModifyFixedDiscountAmount: (
        discountId: String,
        newAmount: Double,
        reason: String,
        onModified: (FixedDiscountModificationReport) -> Unit
    ) -> Unit,
    onPayFixedDiscountMonthly: (
        fixedDiscountId: String,
        yearMonthKey: String,
        paymentDateMillis: Long,
        note: String
    ) -> Unit,
    onPrintModificationReport: (FixedDiscountModificationReport) -> Unit,
    onPrintAuditLog: (AuditLogEntity, String) -> Unit
) {
    item(key = "caja_descuentos_fijos_root") {
        CajaDescuentosFijosContent(
            allDiscounts = allDiscounts,
            booths = booths,
            users = users,
            auditLogs = auditLogs,
            canManageFixedDiscounts = canManageFixedDiscounts,
            timeZone = timeZone,
            nowMillis = nowMillis,
            decryptAuditDetails = decryptAuditDetails,
            onCreateFixedDiscount = onCreateFixedDiscount,
            onModifyFixedDiscountAmount = onModifyFixedDiscountAmount,
            onPayFixedDiscountMonthly = onPayFixedDiscountMonthly,
            onPrintModificationReport = onPrintModificationReport,
            onPrintAuditLog = onPrintAuditLog
        )
    }
}

private fun formatYearMonthKey(year: Int, monthZeroBased: Int): String =
    String.format(Locale.US, "%04d-%02d", year, monthZeroBased + 1)

private fun shiftMonth(year: Int, monthZeroBased: Int, delta: Int): Pair<Int, Int> {
    val total = year * 12 + monthZeroBased + delta
    return Math.floorDiv(total, 12) to Math.floorMod(total, 12)
}

@Composable
private fun CajaDescuentosFijosContent(
    allDiscounts: List<CollectionInvoiceDiscountEntity>,
    booths: List<BoothEntity>,
    users: List<UserEntity>,
    auditLogs: List<AuditLogEntity>,
    canManageFixedDiscounts: Boolean,
    timeZone: TimeZone,
    nowMillis: Long,
    decryptAuditDetails: (String) -> String,
    onCreateFixedDiscount: (
        booth: BoothEntity,
        admin: UserEntity,
        type: InvoiceDiscountType,
        amount: Double,
        detail: String
    ) -> Unit,
    onModifyFixedDiscountAmount: (
        discountId: String,
        newAmount: Double,
        reason: String,
        onModified: (FixedDiscountModificationReport) -> Unit
    ) -> Unit,
    onPayFixedDiscountMonthly: (
        fixedDiscountId: String,
        yearMonthKey: String,
        paymentDateMillis: Long,
        note: String
    ) -> Unit,
    onPrintModificationReport: (FixedDiscountModificationReport) -> Unit,
    onPrintAuditLog: (AuditLogEntity, String) -> Unit
) {
    var activeSubView by remember { mutableStateOf(DescuentosFijosSubView.FIJOS) }
    var typeFilter by remember { mutableStateOf("ALL") } // ALL, ALQUILER, ENERGIA
    var boothCompFilter by remember { mutableStateOf("ALL") } // ALL, FIXED, PERCENTAGE
    var paymentStatusFilter by remember { mutableStateOf(FixedPaymentStatusFilter.ALL) }
    var showAddDialogForBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var showAddDialogGeneral by remember { mutableStateOf(false) }
    var modifyingDiscount by remember { mutableStateOf<CollectionInvoiceDiscountEntity?>(null) }
    var payingDiscountTarget by remember { mutableStateOf<Pair<CollectionInvoiceDiscountEntity, String>?>(null) }
    var latestModificationReport by remember { mutableStateOf<FixedDiscountModificationReport?>(null) }

    val initialInterval = remember(nowMillis / 60_000L, timeZone.id) {
        currentBiMonthlyInterval(nowMillis, timeZone)
    }
    var selectedPayYearMonth by remember(timeZone.id) {
        mutableStateOf(initialInterval.year to initialInterval.month)
    }
    var selectedStatusInterval by remember(timeZone.id) {
        mutableStateOf(initialInterval)
    }

    val usersById = remember(users) { users.associateBy { it.id } }

    // All existing booths assigned to an Administrator (Fixed-Pay or Commission)
    val adminAssignedBooths = remember(booths, usersById) {
        booths
            .mapNotNull { booth ->
                val admin = usersById[booth.adminId] ?: return@mapNotNull null
                if (admin.roleEnum != UserRole.ADMINISTRATOR) return@mapNotNull null
                booth to admin
            }
            .sortedWith(
                compareBy<Pair<BoothEntity, UserEntity>> {
                    if (it.second.compEnum == CompensationType.FIXED) 0 else 1
                }
                    .thenBy { it.second.fullName.lowercase(Locale.ROOT) }
                    .thenBy { it.first.name.lowercase(Locale.ROOT) }
            )
    }
    val fixedAdminBooths = remember(adminAssignedBooths) {
        adminAssignedBooths.filter { it.second.compEnum == CompensationType.FIXED }
    }
    val commissionAdminBooths = remember(adminAssignedBooths) {
        adminAssignedBooths.filter { it.second.compEnum == CompensationType.PERCENTAGE }
    }
    val fixedBoothIds = remember(fixedAdminBooths) { fixedAdminBooths.map { it.first.id }.toSet() }

    // Strictly congruent fixed discounts: ONLY existing Fixed-Pay booths, max 1 Alquiler + 1 Energía per booth
    val fixedDiscounts = remember(allDiscounts, fixedBoothIds) {
        allDiscounts
            .filter {
                it.invoiceId == CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID &&
                    it.boothId in fixedBoothIds
            }
            .sortedByDescending { it.evaluatedAt ?: it.createdAt }
            .distinctBy { "${it.boothId}|${it.discountType}" }
            .sortedWith(
                compareBy<CollectionInvoiceDiscountEntity> { it.boothName.lowercase(Locale.ROOT) }
                    .thenBy { it.discountType }
            )
    }
    val fixedDiscountsByBoothId = remember(fixedDiscounts) {
        fixedDiscounts.groupBy { it.boothId }
    }
    val existingTypesByBoothId = remember(fixedDiscountsByBoothId) {
        fixedDiscountsByBoothId.mapValues { (_, list) -> list.map { it.discountTypeEnum }.toSet() }
    }

    // All monthly payment records across months
    val allFixedPayments = remember(allDiscounts) {
        allDiscounts.filter {
            it.invoiceId == CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_PAYMENT_INVOICE_ID
        }
    }
    val paymentById = remember(allFixedPayments) { allFixedPayments.associateBy { it.id } }

    val alquilerCount = remember(fixedDiscounts) {
        fixedDiscounts.count { it.discountTypeEnum == InvoiceDiscountType.ALQUILER }
    }
    val energiaCount = remember(fixedDiscounts) {
        fixedDiscounts.count { it.discountTypeEnum == InvoiceDiscountType.ENERGIA }
    }
    val totalAlquiler = remember(fixedDiscounts) {
        fixedDiscounts.filter { it.discountTypeEnum == InvoiceDiscountType.ALQUILER }.sumOf { it.amount }
    }
    val totalEnergia = remember(fixedDiscounts) {
        fixedDiscounts.filter { it.discountTypeEnum == InvoiceDiscountType.ENERGIA }.sumOf { it.amount }
    }
    val totalFixedAmount = totalAlquiler + totalEnergia

    val visibleBooths = remember(adminAssignedBooths, boothCompFilter) {
        when (boothCompFilter) {
            "FIXED" -> fixedAdminBooths
            "PERCENTAGE" -> commissionAdminBooths
            else -> adminAssignedBooths
        }
    }
    val visibleFixedDiscounts = remember(fixedDiscounts, typeFilter) {
        when (typeFilter) {
            InvoiceDiscountType.ALQUILER.name -> fixedDiscounts.filter { it.discountTypeEnum == InvoiceDiscountType.ALQUILER }
            InvoiceDiscountType.ENERGIA.name -> fixedDiscounts.filter { it.discountTypeEnum == InvoiceDiscountType.ENERGIA }
            else -> fixedDiscounts
        }
    }

    val fixedAuditLogs = remember(auditLogs) {
        auditLogs
            .filter {
                it.action == CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_MODIFIED ||
                    it.action == CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_CREATED ||
                    it.action == CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_PAID
            }
            .sortedByDescending { it.createdAt }
    }
    val dateFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    // Selected month for "Pagar Mes"
    val payMonthKey = remember(selectedPayYearMonth) {
        formatYearMonthKey(selectedPayYearMonth.first, selectedPayYearMonth.second)
    }
    val payMonthLabel = remember(selectedPayYearMonth, timeZone.id) {
        monthYearLabelEs(selectedPayYearMonth.first, selectedPayYearMonth.second, timeZone)
    }
    val paidThisMonthTotal = remember(fixedDiscounts, paymentById, payMonthKey) {
        fixedDiscounts.mapNotNull { paymentById[CajaAdminCollectionEngine.fixedDiscountPaymentId(it.id, payMonthKey)] }
            .sumOf { it.amount }
    }
    val pendingThisMonthTotal = remember(fixedDiscounts, paymentById, payMonthKey) {
        fixedDiscounts.filter { paymentById[CajaAdminCollectionEngine.fixedDiscountPaymentId(it.id, payMonthKey)] == null }
            .sumOf { it.amount }
    }

    // Selected bi-monthly interval (01-15 / 16-30/31) for "Estado Pagos"
    val statusMonthKey = remember(selectedStatusInterval) {
        formatYearMonthKey(selectedStatusInterval.year, selectedStatusInterval.month)
    }
    val statusMonthLabel = remember(selectedStatusInterval.year, selectedStatusInterval.month, timeZone.id) {
        monthYearLabelEs(selectedStatusInterval.year, selectedStatusInterval.month, timeZone)
    }
    val statusMonthLastDay = remember(selectedStatusInterval.year, selectedStatusInterval.month, timeZone.id) {
        lastDayOfMonth(selectedStatusInterval.year, selectedStatusInterval.month, timeZone)
    }
    val intervalBounds = remember(selectedStatusInterval, timeZone.id) {
        val startDay = if (selectedStatusInterval.isFirstHalf) 1 else 16
        val endDay = if (selectedStatusInterval.isFirstHalf) 15 else lastDayOfMonth(selectedStatusInterval.year, selectedStatusInterval.month, timeZone)
        val startCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, selectedStatusInterval.year)
            set(Calendar.MONTH, selectedStatusInterval.month)
            set(Calendar.DAY_OF_MONTH, startDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val endCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, selectedStatusInterval.year)
            set(Calendar.MONTH, selectedStatusInterval.month)
            set(Calendar.DAY_OF_MONTH, endDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        startCal.timeInMillis to endCal.timeInMillis
    }
    val paidInInterval = remember(allFixedPayments, intervalBounds) {
        allFixedPayments
            .filter { it.discountDateMillis in intervalBounds.first..intervalBounds.second }
            .sortedByDescending { it.discountDateMillis }
    }
    val pendingForStatusMonth = remember(fixedDiscounts, paymentById, statusMonthKey) {
        fixedDiscounts.filter {
            paymentById[CajaAdminCollectionEngine.fixedDiscountPaymentId(it.id, statusMonthKey)] == null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_descuentos_fijos_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Highlighted Header KPI Panel + Congruence Strip
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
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
                        Icon(
                            imageVector = Icons.Default.HomeWork,
                            contentDescription = "Descuentos Fijos",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Column {
                            Text(
                                text = "Descuentos Fijos",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Puestos Pago Fijo: ${fixedAdminBooths.size} • Alq. $alquilerCount/${fixedAdminBooths.size} • Ener. $energiaCount/${fixedAdminBooths.size}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RiskRedContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier.testTag("caja_descuentos_fijos_total_highlight")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "TOTAL FIJOS",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.4.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                            Text(
                                text = formatMoney(totalFixedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 16.sp
                                ),
                                fontWeight = FontWeight.Black,
                                color = RiskRed
                            )
                        }
                    }
                }

                // Alquiler / Energía quick totals row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FixedSummaryMiniTile(
                        label = "Alquiler ($alquilerCount/${fixedAdminBooths.size})",
                        icon = Icons.Default.HomeWork,
                        amount = totalAlquiler,
                        accent = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                    FixedSummaryMiniTile(
                        label = "Energía ($energiaCount/${fixedAdminBooths.size})",
                        icon = Icons.Default.Bolt,
                        amount = totalEnergia,
                        accent = BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Compact sub-view switcher (with icons)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("caja_descuentos_fijos_subview_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DescuentosFijosSubView.entries.forEach { view ->
                        val count = when (view) {
                            DescuentosFijosSubView.FIJOS -> fixedDiscounts.size
                            DescuentosFijosSubView.PAGAR_MENSUAL -> fixedDiscounts.size
                            DescuentosFijosSubView.ESTADO_PAGOS -> paidInInterval.size + pendingForStatusMonth.size
                            DescuentosFijosSubView.PUESTOS -> adminAssignedBooths.size
                            DescuentosFijosSubView.AUDITORIA -> fixedAuditLogs.size
                        }
                        val selected = activeSubView == view
                        val accent = MaterialTheme.colorScheme.primary
                        Surface(
                            onClick = { activeSubView = view },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 38.dp)
                                .testTag("caja_df_subview_${view.name.lowercase(Locale.ROOT)}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = view.icon,
                                    contentDescription = view.labelEs,
                                    tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "${view.labelEs} ($count)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Active Sub-View Content
        when (activeSubView) {
            DescuentosFijosSubView.FIJOS -> {
                val hasAnySlotAvailable = fixedAdminBooths.any { (booth, _) ->
                    val types = existingTypesByBoothId[booth.id].orEmpty()
                    types.size < 2
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState())
                    ) {
                        CompactFilterPill(
                            label = "Todos (${fixedDiscounts.size})",
                            selected = typeFilter == "ALL",
                            onClick = { typeFilter = "ALL" }
                        )
                        CompactFilterPill(
                            label = "Alquiler ($alquilerCount)",
                            selected = typeFilter == InvoiceDiscountType.ALQUILER.name,
                            onClick = { typeFilter = InvoiceDiscountType.ALQUILER.name }
                        )
                        CompactFilterPill(
                            label = "Energía ($energiaCount)",
                            selected = typeFilter == InvoiceDiscountType.ENERGIA.name,
                            onClick = { typeFilter = InvoiceDiscountType.ENERGIA.name }
                        )
                    }
                    if (canManageFixedDiscounts) {
                        Spacer(Modifier.width(6.dp))
                        Button(
                            onClick = { showAddDialogGeneral = true },
                            enabled = fixedAdminBooths.isNotEmpty() && hasAnySlotAvailable,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("caja_df_add_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (hasAnySlotAvailable) "Agregar" else "Completo", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                if (visibleFixedDiscounts.isEmpty()) {
                    FixedEmptyStateCard(
                        icon = Icons.Default.HomeWork,
                        title = "Sin descuentos fijos registrados",
                        subtitle = if (fixedAdminBooths.isEmpty()) {
                            "No hay puestos asignados a Administradores de tipo Pago Fijo."
                        } else {
                            "Pulse «Agregar» para registrar Alquiler o Energía (máximo 1 de cada tipo por puesto)."
                        }
                    )
                } else {
                    visibleFixedDiscounts.forEach { item ->
                        CajaFixedDiscountCard(
                            item = item,
                            formattedDate = dateFmt.format(Date(item.evaluatedAt ?: item.createdAt)),
                            canModify = canManageFixedDiscounts,
                            onModifyClick = { modifyingDiscount = item }
                        )
                    }
                }
            }

            DescuentosFijosSubView.PAGAR_MENSUAL -> {
                // Month Selector + Monthly Totals
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_pay_month_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = { selectedPayYearMonth = shiftMonth(selectedPayYearMonth.first, selectedPayYearMonth.second, -1) },
                                modifier = Modifier.testTag("caja_df_pay_month_prev")
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Mes anterior")
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Pago Mensual • $payMonthLabel",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Clave mes: $payMonthKey",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { selectedPayYearMonth = shiftMonth(selectedPayYearMonth.first, selectedPayYearMonth.second, 1) },
                                modifier = Modifier.testTag("caja_df_pay_month_next")
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Mes siguiente")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FixedSummaryMiniTile(
                                label = "Pagado ($payMonthLabel)",
                                icon = Icons.Default.CheckCircle,
                                amount = paidThisMonthTotal,
                                accent = RiskGreen,
                                modifier = Modifier.weight(1f)
                            )
                            FixedSummaryMiniTile(
                                label = "Pendiente",
                                icon = Icons.Default.Schedule,
                                amount = pendingThisMonthTotal,
                                accent = RiskRed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (fixedDiscounts.isEmpty()) {
                    FixedEmptyStateCard(
                        icon = Icons.Default.Payments,
                        title = "Sin descuentos fijos para pagar",
                        subtitle = "Registre primero los descuentos de Alquiler o Energía en puestos de Pago Fijo."
                    )
                } else {
                    fixedDiscounts.forEach { item ->
                        val paymentRecord = paymentById[CajaAdminCollectionEngine.fixedDiscountPaymentId(item.id, payMonthKey)]
                        CajaMonthlyFixedPaymentRowCard(
                            item = item,
                            paymentRecord = paymentRecord,
                            monthLabel = payMonthLabel,
                            canPay = canManageFixedDiscounts,
                            onPayClick = { payingDiscountTarget = item to payMonthKey }
                        )
                    }
                }
            }

            DescuentosFijosSubView.ESTADO_PAGOS -> {
                // Compact Bi-Monthly Interval Bar (01-15 / 16-30/31)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_status_interval_bar")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { selectedStatusInterval = shiftBiMonthlyInterval(selectedStatusInterval, -1) },
                                modifier = Modifier.testTag("caja_df_status_prev")
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = "Quincena anterior")
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = statusMonthLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CompactFilterPill(
                                        label = "01–15",
                                        selected = selectedStatusInterval.isFirstHalf,
                                        onClick = { selectedStatusInterval = selectedStatusInterval.copy(isFirstHalf = true) },
                                        modifier = Modifier.testTag("caja_df_status_first_half")
                                    )
                                    CompactFilterPill(
                                        label = "16–$statusMonthLastDay",
                                        selected = !selectedStatusInterval.isFirstHalf,
                                        onClick = { selectedStatusInterval = selectedStatusInterval.copy(isFirstHalf = false) },
                                        modifier = Modifier.testTag("caja_df_status_second_half")
                                    )
                                }
                            }
                            IconButton(
                                onClick = { selectedStatusInterval = shiftBiMonthlyInterval(selectedStatusInterval, 1) },
                                modifier = Modifier.testTag("caja_df_status_next")
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = "Quincena siguiente")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FixedSummaryMiniTile(
                                label = "Pagados (${paidInInterval.size})",
                                icon = Icons.Default.CheckCircle,
                                amount = paidInInterval.sumOf { it.amount },
                                accent = RiskGreen,
                                modifier = Modifier.weight(1f)
                            )
                            FixedSummaryMiniTile(
                                label = "Pendientes (${pendingForStatusMonth.size})",
                                icon = Icons.Default.Schedule,
                                amount = pendingForStatusMonth.sumOf { it.amount },
                                accent = RiskRed,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FixedPaymentStatusFilter.entries.forEach { st ->
                                val selected = paymentStatusFilter == st
                                val accent = when (st) {
                                    FixedPaymentStatusFilter.ALL -> MaterialTheme.colorScheme.primary
                                    FixedPaymentStatusFilter.PAID -> RiskGreen
                                    FixedPaymentStatusFilter.PENDING -> RiskRed
                                }
                                Surface(
                                    onClick = { paymentStatusFilter = st },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) accent.copy(alpha = 0.2f) else accent.copy(alpha = 0.08f),
                                    border = BorderStroke(if (selected) 1.5.dp else 1.dp, accent.copy(alpha = if (selected) 1f else 0.45f)),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 36.dp)
                                        .testTag("caja_df_status_filter_${st.name.lowercase(Locale.ROOT)}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Icon(st.icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                                        Text(st.labelEs, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = accent)
                                    }
                                }
                            }
                        }
                    }
                }

                val showPaid = paymentStatusFilter == FixedPaymentStatusFilter.ALL || paymentStatusFilter == FixedPaymentStatusFilter.PAID
                val showPending = paymentStatusFilter == FixedPaymentStatusFilter.ALL || paymentStatusFilter == FixedPaymentStatusFilter.PENDING
                val hasAnyResult = (showPaid && paidInInterval.isNotEmpty()) || (showPending && pendingForStatusMonth.isNotEmpty())

                if (!hasAnyResult) {
                    val halfLabel = if (selectedStatusInterval.isFirstHalf) "01–15" else "16–$statusMonthLastDay"
                    FixedEmptyStateCard(
                        icon = Icons.Default.FactCheck,
                        title = "Sin registros en $halfLabel $statusMonthLabel",
                        subtitle = "No hay descuentos con el estado seleccionado para este intervalo de fechas."
                    )
                } else {
                    if (showPaid) {
                        paidInInterval.forEach { pay ->
                            CajaPaidIntervalStatusCard(payment = pay)
                        }
                    }
                    if (showPending) {
                        pendingForStatusMonth.forEach { pendingItem ->
                            CajaMonthlyFixedPaymentRowCard(
                                item = pendingItem,
                                paymentRecord = null,
                                monthLabel = statusMonthLabel,
                                canPay = canManageFixedDiscounts,
                                onPayClick = { payingDiscountTarget = pendingItem to statusMonthKey }
                            )
                        }
                    }
                }
            }

            DescuentosFijosSubView.PUESTOS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CompactFilterPill(
                        label = "Todos (${adminAssignedBooths.size})",
                        selected = boothCompFilter == "ALL",
                        onClick = { boothCompFilter = "ALL" },
                        modifier = Modifier.testTag("caja_df_booths_filter_all")
                    )
                    CompactFilterPill(
                        label = "Pago Fijo (${fixedAdminBooths.size})",
                        selected = boothCompFilter == "FIXED",
                        onClick = { boothCompFilter = "FIXED" },
                        modifier = Modifier.testTag("caja_df_booths_filter_fixed")
                    )
                    CompactFilterPill(
                        label = "Comisión (${commissionAdminBooths.size})",
                        selected = boothCompFilter == "PERCENTAGE",
                        onClick = { boothCompFilter = "PERCENTAGE" },
                        modifier = Modifier.testTag("caja_df_booths_filter_commission")
                    )
                }

                if (visibleBooths.isEmpty()) {
                    FixedEmptyStateCard(
                        icon = Icons.Default.Storefront,
                        title = "Sin puestos en esta categoría",
                        subtitle = "No hay puestos asignados en el filtro seleccionado."
                    )
                } else {
                    visibleBooths.forEach { (booth, admin) ->
                        val isFixedAdmin = admin.compEnum == CompensationType.FIXED
                        val boothFixedList = fixedDiscountsByBoothId[booth.id].orEmpty()
                        CajaBoothCompensationCard(
                            booth = booth,
                            admin = admin,
                            isFixedAdmin = isFixedAdmin,
                            boothDiscounts = boothFixedList,
                            canManageFixedDiscounts = canManageFixedDiscounts,
                            onAddDiscount = { showAddDialogForBooth = booth },
                            onModifyDiscount = { modifyingDiscount = it }
                        )
                    }
                }
            }

            DescuentosFijosSubView.AUDITORIA -> {
                if (fixedAuditLogs.isEmpty()) {
                    FixedEmptyStateCard(
                        icon = Icons.Default.HistoryEdu,
                        title = "Sin reportes de auditoría aún",
                        subtitle = "Cada creación, modificación o pago mensual de un descuento fijo queda registrado aquí."
                    )
                } else {
                    fixedAuditLogs.forEach { log ->
                        val (badgeText, accent) = when (log.action) {
                            CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_MODIFIED -> "MODIFICACIÓN AUDITADA" to RiskAmber
                            CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_PAID -> "PAGO MENSUAL REGISTRADO" to RiskGreen
                            else -> "DESCUENTO CREADO" to ImperialTeal
                        }
                        val decrypted = remember(log.id, log.detailsEnc) { decryptAuditDetails(log.detailsEnc) }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("caja_df_audit_card_${log.id.take(8)}")
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = accent.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accent,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = dateFmt.format(Date(log.createdAt)),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = decrypted,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Por: ${log.actorName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { onPrintAuditLog(log, decrypted) },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = "Imprimir reporte", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Imprimir", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Fixed Discount Dialog (enforces max 1 Alquiler + 1 Energía per existing Fixed-Pay booth)
    if (showAddDialogGeneral || showAddDialogForBooth != null) {
        AddCajaFixedDiscountDialog(
            fixedAdminBooths = fixedAdminBooths,
            existingTypesByBoothId = existingTypesByBoothId,
            preselectedBooth = showAddDialogForBooth,
            onConfirm = { booth, admin, type, amount, note ->
                onCreateFixedDiscount(booth, admin, type, amount, note)
                showAddDialogGeneral = false
                showAddDialogForBooth = null
            },
            onDismiss = {
                showAddDialogGeneral = false
                showAddDialogForBooth = null
            }
        )
    }

    // Pay Fixed Discount Monthly Dialog (shows Tipo, Cantidad, Puesto, Fecha)
    payingDiscountTarget?.let { (target, targetMonthKey) ->
        PayFixedDiscountMonthlyDialog(
            item = target,
            yearMonthKey = targetMonthKey,
            defaultNowMillis = nowMillis,
            timeZone = timeZone,
            onConfirm = { payMillis, note ->
                onPayFixedDiscountMonthly(target.id, targetMonthKey, payMillis, note)
                payingDiscountTarget = null
            },
            onDismiss = { payingDiscountTarget = null }
        )
    }

    // Modify Amount Dialog (requires reason -> creates audit report)
    modifyingDiscount?.let { target ->
        ModifyCajaFixedDiscountAmountDialog(
            item = target,
            onConfirm = { newAmount, reason ->
                onModifyFixedDiscountAmount(target.id, newAmount, reason) { report ->
                    latestModificationReport = report
                }
                modifyingDiscount = null
            },
            onDismiss = { modifyingDiscount = null }
        )
    }

    // Printable Audit Report Dialog shown immediately after modifying
    latestModificationReport?.let { report ->
        FixedDiscountModificationReportDialog(
            report = report,
            timeZone = timeZone,
            onPrint = { onPrintModificationReport(report) },
            onDismiss = { latestModificationReport = null }
        )
    }
}

@Composable
private fun FixedEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FixedSummaryMiniTile(
    label: String,
    icon: ImageVector,
    amount: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatMoney(amount),
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CajaMonthlyFixedPaymentRowCard(
    item: CollectionInvoiceDiscountEntity,
    paymentRecord: CollectionInvoiceDiscountEntity?,
    monthLabel: String,
    canPay: Boolean,
    onPayClick: () -> Unit
) {
    val isPaid = paymentRecord != null
    val statusColor = if (isPaid) RiskGreen else RiskRed
    val boothLabel = if (item.boothCode.isNotBlank()) "${item.boothName} (${item.boothCode})" else item.boothName
    val displayDate = if (isPaid) {
        AdminFactGenPendEngine.formatDisplayDate(paymentRecord!!.discountDateKey)
    } else {
        "Mes $monthLabel"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_df_monthly_card_${item.id.take(8)}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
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
                    Icon(
                        imageVector = if (item.discountTypeEnum == InvoiceDiscountType.ENERGIA) Icons.Default.Bolt else Icons.Default.HomeWork,
                        contentDescription = item.discountTypeLabel,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = item.discountTypeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (isPaid) "Pagado" else "Pendiente",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FixedFieldRow("Tipo:", item.discountTypeLabel)
                    FixedFieldRow("Cantidad:", formatMoney(paymentRecord?.amount ?: item.amount), valueColor = RiskRed)
                    FixedFieldRow("Puesto:", boothLabel)
                    FixedFieldRow("Fecha:", displayDate)
                }
            }

            if (isPaid) {
                Text(
                    text = paymentRecord!!.evaluationNote.ifBlank { "Pago registrado (${paymentRecord.invoiceFolio})" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = RiskGreen
                )
            } else if (canPay) {
                Button(
                    onClick = onPayClick,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_df_pay_btn_${item.id.take(8)}")
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pagar ${item.discountTypeLabel} (${formatMoney(item.amount)})", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun CajaPaidIntervalStatusCard(payment: CollectionInvoiceDiscountEntity) {
    val boothLabel = if (payment.boothCode.isNotBlank()) "${payment.boothName} (${payment.boothCode})" else payment.boothName
    val displayDate = AdminFactGenPendEngine.formatDisplayDate(payment.discountDateKey)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, RiskGreen.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_df_paid_interval_card_${payment.id.take(12)}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = payment.discountTypeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskGreen.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = "Pagado",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = RiskGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    FixedFieldRow("Tipo:", payment.discountTypeLabel)
                    FixedFieldRow("Cantidad:", formatMoney(payment.amount), valueColor = RiskGreen)
                    FixedFieldRow("Puesto:", boothLabel)
                    FixedFieldRow("Fecha:", displayDate)
                }
            }
            Text(
                text = "${payment.invoiceFolio} • ${payment.evaluatedByName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FixedFieldRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(66.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.ExtraBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CajaFixedDiscountCard(
    item: CollectionInvoiceDiscountEntity,
    formattedDate: String,
    canModify: Boolean,
    onModifyClick: () -> Unit
) {
    val isEnergia = item.discountTypeEnum == InvoiceDiscountType.ENERGIA
    val accent = if (isEnergia) BurnishedGold else ImperialTeal
    val boothLabel = if (item.boothCode.isNotBlank()) "${item.boothName} (${item.boothCode})" else item.boothName

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_df_card_${item.id.take(8)}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isEnergia) Icons.Default.Bolt else Icons.Default.HomeWork,
                        contentDescription = item.discountTypeLabel,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.discountTypeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent
                    )
                    Text(
                        text = boothLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Admin (Pago Fijo): ${item.adminName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMoney(item.amount),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Black,
                        color = RiskRed
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (item.evaluationNote.isNotBlank()) {
                Text(
                    text = item.evaluationNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canModify) {
                OutlinedButton(
                    onClick = onModifyClick,
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_df_modify_btn_${item.id.take(8)}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Modificar cantidad", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Modificar Cantidad (Crea Reporte Auditoría)", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun CajaBoothCompensationCard(
    booth: BoothEntity,
    admin: UserEntity,
    isFixedAdmin: Boolean,
    boothDiscounts: List<CollectionInvoiceDiscountEntity>,
    canManageFixedDiscounts: Boolean,
    onAddDiscount: () -> Unit,
    onModifyDiscount: (CollectionInvoiceDiscountEntity) -> Unit
) {
    val badgeColor = if (isFixedAdmin) RiskGreen else BurnishedGold
    val boothLabel = if (booth.boothCode.isNotBlank()) "${booth.name} (${booth.boothCode})" else booth.name
    val boothTotal = boothDiscounts.sumOf { it.amount }
    val hasBothTypes = boothDiscounts.any { it.discountTypeEnum == InvoiceDiscountType.ALQUILER } &&
        boothDiscounts.any { it.discountTypeEnum == InvoiceDiscountType.ENERGIA }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (isFixedAdmin) badgeColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_df_booth_card_${booth.id.take(8)}")
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = boothLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Admin: ${admin.fullName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (isFixedAdmin) "Pago Fijo" else "Comisión",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (isFixedAdmin) {
                if (boothDiscounts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        boothDiscounts.forEach { d ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${d.discountTypeLabel}: ${formatMoney(d.amount)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (canManageFixedDiscounts) {
                                    TextButton(
                                        onClick = { onModifyDiscount(d) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Modificar", fontWeight = FontWeight.ExtraBold)
                                    }
                                }
                            }
                        }
                        Text(
                            text = "Total Fijo Puesto: ${formatMoney(boothTotal)} (${boothDiscounts.size}/2)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                }
                if (canManageFixedDiscounts) {
                    if (hasBothTypes) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RiskGreen.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Completo (2/2): Alquiler y Energía registrados",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                            }
                        }
                    } else {
                        Button(
                            onClick = onAddDiscount,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("caja_df_booth_add_${booth.id.take(8)}")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Agregar Descuento Fijo", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Solo lectura",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "No aplica descuento fijo (Administrador por Comisión)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCajaFixedDiscountDialog(
    fixedAdminBooths: List<Pair<BoothEntity, UserEntity>>,
    existingTypesByBoothId: Map<String, Set<InvoiceDiscountType>>,
    preselectedBooth: BoothEntity?,
    onConfirm: (BoothEntity, UserEntity, InvoiceDiscountType, Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialPair = remember(preselectedBooth, fixedAdminBooths, existingTypesByBoothId) {
        preselectedBooth?.let { target -> fixedAdminBooths.firstOrNull { it.first.id == target.id } }
            ?: fixedAdminBooths.firstOrNull { existingTypesByBoothId[it.first.id].orEmpty().size < 2 }
            ?: fixedAdminBooths.firstOrNull()
    }
    var selectedBoothId by remember(initialPair) { mutableStateOf(initialPair?.first?.id.orEmpty()) }
    val takenTypes = existingTypesByBoothId[selectedBoothId].orEmpty()
    val availableTypes = remember(takenTypes) {
        listOf(InvoiceDiscountType.ALQUILER, InvoiceDiscountType.ENERGIA).filter { it !in takenTypes }
    }
    var selectedType by remember(selectedBoothId, availableTypes) {
        mutableStateOf(availableTypes.firstOrNull() ?: InvoiceDiscountType.ALQUILER)
    }
    var amountText by remember { mutableStateOf("") }
    var detailText by remember { mutableStateOf("") }

    val activePair = fixedAdminBooths.firstOrNull { it.first.id == selectedBoothId }
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val canSave = activePair != null && selectedType in availableTypes && parsedAmount > 0.005

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.HomeWork, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Agregar Descuento Fijo", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = "Puesto (Máx. 1 Alquiler y 1 Energía por puesto):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    fixedAdminBooths.forEach { (booth, _) ->
                        val count = existingTypesByBoothId[booth.id].orEmpty().size
                        val label = "${booth.boothCode.ifBlank { booth.name }} ($count/2)"
                        CompactFilterPill(
                            label = label,
                            selected = selectedBoothId == booth.id,
                            onClick = { selectedBoothId = booth.id }
                        )
                    }
                }
                if (activePair != null) {
                    Text(
                        text = "${activePair.first.name} — Admin: ${activePair.second.fullName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Tipo de descuento:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(InvoiceDiscountType.ALQUILER, InvoiceDiscountType.ENERGIA).forEach { type ->
                        val alreadyExists = type in takenTypes
                        val selected = selectedType == type && !alreadyExists
                        Surface(
                            onClick = { if (!alreadyExists) selectedType = type },
                            enabled = !alreadyExists,
                            shape = RoundedCornerShape(9.dp),
                            color = when {
                                alreadyExists -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                                selected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = when {
                                    alreadyExists -> MaterialTheme.colorScheme.outlineVariant
                                    selected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("caja_df_type_${type.name.lowercase(Locale.ROOT)}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = when {
                                        alreadyExists -> Icons.Default.CheckCircle
                                        type == InvoiceDiscountType.ENERGIA -> Icons.Default.Bolt
                                        else -> Icons.Default.HomeWork
                                    },
                                    contentDescription = type.labelEs,
                                    tint = if (alreadyExists) RiskGreen else if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (alreadyExists) "${type.labelEs} ✓" else type.labelEs,
                                    fontWeight = FontWeight.ExtraBold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (alreadyExists) RiskGreen else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (availableTypes.isEmpty()) {
                    Text(
                        text = "Este puesto ya tiene Alquiler y Energía registrados. Use «Modificar Cantidad» para cambiar sus montos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskGreen,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> amountText = raw.filter { it.isDigit() || it == '.' } },
                    label = { Text("Cantidad (C$)") },
                    enabled = availableTypes.isNotEmpty(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_amount_input")
                )

                OutlinedTextField(
                    value = detailText,
                    onValueChange = { detailText = it },
                    label = { Text("Detalle / observación (opcional)") },
                    enabled = availableTypes.isNotEmpty(),
                    minLines = 1,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_detail_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    activePair?.let { (booth, admin) ->
                        onConfirm(booth, admin, selectedType, parsedAmount, detailText)
                    }
                },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_df_save_btn")
            ) {
                Text("Guardar", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun PayFixedDiscountMonthlyDialog(
    item: CollectionInvoiceDiscountEntity,
    yearMonthKey: String,
    defaultNowMillis: Long,
    timeZone: TimeZone,
    onConfirm: (paymentDateMillis: Long, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val parts = yearMonthKey.split("-")
    val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val monthZero = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
    val maxDay = remember(year, monthZero, timeZone.id) { lastDayOfMonth(year, monthZero, timeZone) }
    val defaultDay = remember(defaultNowMillis, year, monthZero, maxDay, timeZone.id) {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = defaultNowMillis }
        if (cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == monthZero) {
            cal.get(Calendar.DAY_OF_MONTH)
        } else {
            1
        }.coerceIn(1, maxDay)
    }
    var selectedDay by remember(yearMonthKey, item.id) { mutableIntStateOf(defaultDay) }
    var noteText by remember(yearMonthKey, item.id) { mutableStateOf("") }

    val payDateMillis = remember(year, monthZero, selectedDay, timeZone.id) {
        Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZero)
            set(Calendar.DAY_OF_MONTH, selectedDay)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val displayDate = AdminFactGenPendEngine.formatDisplayDate(
        String.format(Locale.US, "%04d-%02d-%02d", year, monthZero + 1, selectedDay)
    )
    val intervalTag = if (selectedDay <= 15) "Intervalo 01–15" else "Intervalo 16–$maxDay"

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Payments, contentDescription = null, tint = RiskGreen) },
        title = { Text("Registrar Pago Mensual", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FixedFieldRow("Tipo:", item.discountTypeLabel)
                        FixedFieldRow("Cantidad:", formatMoney(item.amount), valueColor = RiskRed)
                        FixedFieldRow("Puesto:", if (item.boothCode.isNotBlank()) "${item.boothName} (${item.boothCode})" else item.boothName)
                        FixedFieldRow("Fecha:", "$displayDate ($intervalTag)", valueColor = RiskGreen)
                    }
                }

                Text(
                    text = "Día de pago en $yearMonthKey:",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (selectedDay > 1) selectedDay -= 1 },
                        enabled = selectedDay > 1
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Día anterior")
                    }
                    Text(
                        text = displayDate,
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { if (selectedDay < maxDay) selectedDay += 1 },
                        enabled = selectedDay < maxDay
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Día siguiente")
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Referencia / comprobante (opcional)") },
                    minLines = 1,
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_pay_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(payDateMillis, noteText.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_df_pay_confirm_btn")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Confirmar Pago", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModifyCajaFixedDiscountAmountDialog(
    item: CollectionInvoiceDiscountEntity,
    onConfirm: (Double, String) -> Unit,
    onDismiss: () -> Unit
) {
    var amountText by remember(item.id) { mutableStateOf(String.format(Locale.US, "%.2f", item.amount)) }
    var reasonText by remember(item.id) { mutableStateOf("") }
    val newAmount = amountText.toDoubleOrNull() ?: 0.0
    val changed = kotlin.math.abs(newAmount - item.amount) >= 0.005
    val canSave = newAmount > 0.005 && changed && reasonText.trim().length >= 3
    val delta = newAmount - item.amount

    val quickReasons = listOf(
        "Ajuste tarifa alquiler",
        "Variación recibo luz",
        "Corrección de monto",
        "Acuerdo administración"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Modificar Descuento Fijo", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${item.discountTypeLabel} • ${item.boothName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Cantidad actual: ${formatMoney(item.amount)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw -> amountText = raw.filter { it.isDigit() || it == '.' } },
                    label = { Text("Nueva cantidad (C$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_modify_amount_input")
                )
                if (newAmount > 0.005 && changed) {
                    val sign = if (delta >= 0.0) "+" else "-"
                    Text(
                        text = "Diferencia: $sign${formatMoney(kotlin.math.abs(delta))}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (delta >= 0.0) RiskRed else RiskGreen
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickReasons.forEach { reason ->
                        CompactFilterPill(
                            label = reason,
                            selected = reasonText.trim() == reason,
                            onClick = { reasonText = reason }
                        )
                    }
                }
                OutlinedTextField(
                    value = reasonText,
                    onValueChange = { reasonText = it },
                    label = { Text("Motivo para auditoría (obligatorio)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_df_modify_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(newAmount, reasonText.trim()) },
                enabled = canSave,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_df_modify_confirm_btn")
            ) {
                Text("Guardar y Auditar", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun FixedDiscountModificationReportDialog(
    report: FixedDiscountModificationReport,
    timeZone: TimeZone,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }
    val diffPrefix = if (report.deltaAmount >= 0.0) "+" else "-"
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Reporte de Auditoría Generado", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Folio: ${report.reportFolio}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                HorizontalDivider()
                Text("Tipo: ${report.discountTypeLabel}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                Text("Puesto: ${report.boothName} ${if (report.boothCode.isNotBlank()) "(${report.boothCode})" else ""}", style = MaterialTheme.typography.bodySmall)
                Text("Admin (Pago Fijo): ${report.adminName}", style = MaterialTheme.typography.bodySmall)
                HorizontalDivider()
                Text("Anterior: ${formatMoney(report.previousAmount)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Nueva: ${formatMoney(report.newAmount)} ($diffPrefix${formatMoney(kotlin.math.abs(report.deltaAmount))})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Black,
                    color = RiskRed
                )
                HorizontalDivider()
                Text("Motivo: ${report.reason}", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Modificado por ${report.modifiedByName} • ${dateFmt.format(Date(report.modifiedAtMillis))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onPrint,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_df_report_print_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Imprimir Reporte", fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cerrar")
            }
        }
    )
}
