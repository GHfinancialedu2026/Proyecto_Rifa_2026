package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionInvoiceStatus
import com.example.data.local.CompensationType
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.repository.CollectionInvoiceEngine
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

private fun roundMoney2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

private data class AdminBalanceGrlSnapshot(
    val isCommissionAdmin: Boolean,
    // Hero total
    val balanceGeneralTotal: Double,
    // Dinero en mano
    val cashOnHand: Double,
    val pendingDeliveryInvoicesCount: Int,
    val pendingDeliveryInflow: Double,
    val pendingDeliveryOutflow: Double,
    // Facturas emitidas (activas por cobrar: excluye PAYMENT_RECEIVED para no duplicar con dinero en mano)
    val issuedInvoicesTotal: Double,
    val issuedInvoicesCount: Int,
    val pendingSellerPayCount: Int,
    val pendingSellerPayTotal: Double,
    val pendingAdminConfirmCount: Int,
    val pendingAdminConfirmTotal: Double,
    // Tickets retenidos de premios cobrados pero no pagados
    val retainedTicketsCount: Int,
    val retainedTicketsTotal: Double,
    val retainedHeldDirectlyCount: Int,
    val retainedInReturnFlowCount: Int,
    // Sorteos finalizados pero no cobrados
    val uncollectedBoothsCount: Int,
    val uncollectedDrawsCount: Int,
    val uncollectedSales: Double,
    val uncollectedPrizes: Double,
    val uncollectedSellerComm: Double,
    val adminCommPct: Double,
    val uncollectedAdminComm: Double,
    val adminOpExpPct: Double,
    val uncollectedOpExpComm: Double,
    val uncollectedNetFormulaTotal: Double
)

@Composable
fun AdminBalanceGrlScreen(
    uiState: MainUiState,
    onOpenAdminCaja: () -> Unit = {},
    onOpenCollections: () -> Unit = {}
) {
    val actor = uiState.currentUser ?: return
    val isCommissionAdmin = actor.compEnum == CompensationType.PERCENTAGE
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()

    val snapshot = remember(
        actor,
        uiState.activeTenantId,
        uiState.scopedBooths,
        uiState.users,
        uiState.scopedDraws,
        uiState.booths,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedCollectionInvoices,
        uiState.scopedRotatorCashCollections,
        uiState.winningNumberSales,
        uiState.scopedReclaimedPendingPrizes,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        val adminInvoices = uiState.scopedCollectionInvoices.filter { it.adminId == actor.id }
        val accounting = CollectionInvoiceEngine.computeAdminCajaAccounting(adminInvoices)
        val pendingDeliveryBreakdown = CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = actor,
            invoices = accounting.pendingDeliveryInvoices
        )
        val cashOnHand = roundMoney2(
            if (isCommissionAdmin) pendingDeliveryBreakdown.requiredByCajaAmount
            else accounting.pendingDeliveryNetCash.coerceAtLeast(0.0)
        )

        val pendingSellerPayList = accounting.pendingCollectionInvoices
        val pendingAdminConfirmList = accounting.pendingConfirmInvoices
        val pendingSellerPayTotal = roundMoney2(pendingSellerPayList.sumOf { it.finalPayableAmount })
        val pendingAdminConfirmTotal = roundMoney2(pendingAdminConfirmList.sumOf { it.finalPayableAmount })
        val issuedInvoicesTotal = roundMoney2(pendingSellerPayTotal + pendingAdminConfirmTotal)
        val issuedInvoicesCount = pendingSellerPayList.size + pendingAdminConfirmList.size

        // Strictly tickets retained by this Administrator (not handed to Caja, not returned/settled to Seller)
        val retainedStatuses = setOf(
            ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN,
            ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC,
            ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
        )
        val retainedTickets = uiState.scopedReclaimedPendingPrizes.filter {
            it.adminId == actor.id && it.statusEnum in retainedStatuses
        }
        val retainedInReturnFlowCount = retainedTickets.count {
            it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
        }
        val retainedHeldDirectlyCount = retainedTickets.size - retainedInReturnFlowCount
        val retainedTicketsTotal = roundMoney2(retainedTickets.sumOf { it.prizeAmount })

        // Uncollected finished draws across this Administrator's scoped booths
        val boothOverviews = uiState.scopedBooths.map { booth ->
            CollectionInvoiceEngine.buildBoothOverview(
                booth = booth,
                tenantId = uiState.activeTenantId,
                users = uiState.users,
                draws = uiState.scopedDraws,
                booths = uiState.booths,
                tickets = uiState.tickets,
                dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
                persistedFinishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
                invoices = uiState.scopedCollectionInvoices,
                rotatorCashCollections = uiState.scopedRotatorCashCollections,
                winningNumberSales = uiState.winningNumberSales,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
        val pendingSummary = CollectionInvoiceEngine.computeAdminPendingCollectionsSummary(boothOverviews)
        val uncollectedSales = roundMoney2(pendingSummary.totalPendingSales)
        val uncollectedPrizes = roundMoney2(pendingSummary.totalPendingPrizes)
        val uncollectedSellerComm = roundMoney2(pendingSummary.totalPendingSellerCommission)
        val adminCommPct = if (isCommissionAdmin) actor.commissionPct.coerceIn(0.0, 100.0) else 0.0
        val adminOpExpPct = if (isCommissionAdmin) actor.operationalExpensePct.coerceIn(0.0, 100.0) else 0.0
        val uncollectedAdminComm = if (isCommissionAdmin) roundMoney2(uncollectedSales * (adminCommPct / 100.0)) else 0.0
        val uncollectedOpExpComm = if (isCommissionAdmin) roundMoney2(uncollectedSales * (adminOpExpPct / 100.0)) else 0.0
        val uncollectedNetFormulaTotal = roundMoney2(
            uncollectedSales -
                uncollectedPrizes -
                uncollectedSellerComm -
                uncollectedAdminComm -
                uncollectedOpExpComm
        )

        AdminBalanceGrlSnapshot(
            isCommissionAdmin = isCommissionAdmin,
            balanceGeneralTotal = roundMoney2(cashOnHand + issuedInvoicesTotal),
            cashOnHand = cashOnHand,
            pendingDeliveryInvoicesCount = accounting.pendingDeliveryInvoices.size,
            pendingDeliveryInflow = roundMoney2(accounting.pendingDeliveryCashInflow),
            pendingDeliveryOutflow = roundMoney2(accounting.pendingDeliveryCashOutflow),
            issuedInvoicesTotal = issuedInvoicesTotal,
            issuedInvoicesCount = issuedInvoicesCount,
            pendingSellerPayCount = pendingSellerPayList.size,
            pendingSellerPayTotal = pendingSellerPayTotal,
            pendingAdminConfirmCount = pendingAdminConfirmList.size,
            pendingAdminConfirmTotal = pendingAdminConfirmTotal,
            retainedTicketsCount = retainedTickets.size,
            retainedTicketsTotal = retainedTicketsTotal,
            retainedHeldDirectlyCount = retainedHeldDirectlyCount,
            retainedInReturnFlowCount = retainedInReturnFlowCount,
            uncollectedBoothsCount = pendingSummary.boothsWithPendingDrawsCount,
            uncollectedDrawsCount = pendingSummary.totalPendingDrawsCount,
            uncollectedSales = uncollectedSales,
            uncollectedPrizes = uncollectedPrizes,
            uncollectedSellerComm = uncollectedSellerComm,
            adminCommPct = adminCommPct,
            uncollectedAdminComm = uncollectedAdminComm,
            adminOpExpPct = adminOpExpPct,
            uncollectedOpExpComm = uncollectedOpExpComm,
            uncollectedNetFormulaTotal = uncollectedNetFormulaTotal
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("admin_balance_grl_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Top Hero Panel: Dinero en mano + Total facturas generadas
            item(key = "hero_balance_grl") {
                BalanceGrlHeroCard(snapshot = snapshot)
            }

            // 2. Compact 2-column subpanels: Dinero en Mano | Facturas Emitidas
            item(key = "kpi_pair") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CashOnHandSubpanel(
                        modifier = Modifier.weight(1f),
                        snapshot = snapshot,
                        onClick = onOpenAdminCaja
                    )
                    IssuedInvoicesSubpanel(
                        modifier = Modifier.weight(1f),
                        snapshot = snapshot,
                        onClick = onOpenAdminCaja
                    )
                }
            }

            // 3. Independent Subpanel: Tickets retenidos (premios cobrados pero no pagados)
            item(key = "retained_prizes") {
                RetainedPrizesSubpanel(
                    snapshot = snapshot,
                    onClick = onOpenAdminCaja
                )
            }

            // 4. Independent Subpanel: Sorteos finalizados pero no cobrados (fórmula completa)
            item(key = "uncollected_draws") {
                UncollectedFinishedDrawsSubpanel(
                    snapshot = snapshot,
                    onClick = onOpenCollections
                )
            }

            item(key = "bottom_pad") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BalanceGrlHeroCard(snapshot: AdminBalanceGrlSnapshot) {
    val totalForBar = (snapshot.cashOnHand.coerceAtLeast(0.0) + snapshot.issuedInvoicesTotal.coerceAtLeast(0.0))
        .takeIf { it > 0.005 } ?: 1.0
    val cashShare = (snapshot.cashOnHand.coerceAtLeast(0.0) / totalForBar).toFloat().coerceIn(0f, 1f)
    val invoicesShare = (snapshot.issuedInvoicesTotal.coerceAtLeast(0.0) / totalForBar).toFloat().coerceIn(0f, 1f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("balance_grl_hero_card"),
        shape = RoundedCornerShape(16.dp),
        color = MidnightNavy,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(colors = listOf(MidnightNavy, SlateTeal, ImperialTeal))
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assessment,
                            contentDescription = "Balance General",
                            tint = BurnishedGoldLight,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "BALANCE GENERAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                            color = BurnishedGoldLight
                        )
                        Text(
                            text = "Dinero en mano + Facturas generadas",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (snapshot.isCommissionAdmin) "Comisión" else "Fijo",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            Text(
                text = formatMoney(snapshot.balanceGeneralTotal),
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("balance_grl_hero_total")
            )

            // Composition ratio bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                if (cashShare > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(cashShare.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .background(Color(0xFF4ADE80))
                    )
                }
                if (invoicesShare > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(invoicesShare.coerceAtLeast(0.02f))
                            .fillMaxHeight()
                            .background(BurnishedGoldLight)
                    )
                }
            }

            // Compact itemized addition formula
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroSumTile(
                    modifier = Modifier.weight(1f),
                    dotColor = Color(0xFF4ADE80),
                    label = "Dinero en mano",
                    value = formatMoney(snapshot.cashOnHand)
                )
                HeroSumTile(
                    modifier = Modifier.weight(1f),
                    dotColor = BurnishedGoldLight,
                    label = "Fact. generadas (${snapshot.issuedInvoicesCount})",
                    value = formatMoney(snapshot.issuedInvoicesTotal)
                )
            }
        }
    }
}

@Composable
private fun HeroSumTile(
    modifier: Modifier = Modifier,
    dotColor: Color,
    label: String,
    value: String
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.Black.copy(alpha = 0.2f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CashOnHandSubpanel(
    modifier: Modifier = Modifier,
    snapshot: AdminBalanceGrlSnapshot,
    onClick: () -> Unit
) {
    CompactMetricSubpanel(
        modifier = modifier.testTag("balance_grl_cash_on_hand_card"),
        title = "Dinero en mano",
        icon = Icons.Default.AccountBalanceWallet,
        accentColor = RiskGreen,
        badgeText = "${snapshot.pendingDeliveryInvoicesCount} fact.",
        primaryValue = formatMoney(snapshot.cashOnHand),
        subtitle = if (snapshot.isCommissionAdmin) {
            "Liquidación neta p/ Caja"
        } else {
            "Ent. ${formatCompact(snapshot.pendingDeliveryInflow)} • Sal. ${formatCompact(snapshot.pendingDeliveryOutflow)}"
        },
        onClick = onClick
    )
}

@Composable
private fun IssuedInvoicesSubpanel(
    modifier: Modifier = Modifier,
    snapshot: AdminBalanceGrlSnapshot,
    onClick: () -> Unit
) {
    CompactMetricSubpanel(
        modifier = modifier.testTag("balance_grl_issued_invoices_card"),
        title = "Facturas emitidas",
        icon = Icons.Default.Description,
        accentColor = BurnishedGold,
        badgeText = "${snapshot.issuedInvoicesCount} act.",
        primaryValue = formatMoney(snapshot.issuedInvoicesTotal),
        subtitle = "Vend: ${snapshot.pendingSellerPayCount} • Conf: ${snapshot.pendingAdminConfirmCount}",
        onClick = onClick
    )
}

@Composable
private fun CompactMetricSubpanel(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String,
    primaryValue: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.42f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accentColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = badgeText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = primaryValue,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RetainedPrizesSubpanel(
    snapshot: AdminBalanceGrlSnapshot,
    onClick: () -> Unit
) {
    val hasRetained = snapshot.retainedTicketsCount > 0
    val accent = if (hasRetained) RestrictedPurple else ImperialTeal
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("balance_grl_retained_prizes_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ConfirmationNumber,
                    contentDescription = "Tickets retenidos",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tickets retenidos (premios no pagados)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (hasRetained) {
                        "En custodia: ${snapshot.retainedHeldDirectlyCount} • En devolución: ${snapshot.retainedInReturnFlowCount}"
                    } else {
                        "Sin tickets de premios retenidos actualmente"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${snapshot.retainedTicketsCount} ticket(s)",
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatMoney(snapshot.retainedTicketsTotal),
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun UncollectedFinishedDrawsSubpanel(
    snapshot: AdminBalanceGrlSnapshot,
    onClick: () -> Unit
) {
    val isNetPositive = snapshot.uncollectedNetFormulaTotal >= 0.0
    val netColor = if (isNetPositive) RiskGreen else RiskRed

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("balance_grl_uncollected_draws_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, InfoBlue.copy(alpha = 0.45f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(InfoBlue.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassBottom,
                            contentDescription = "Sorteos finalizados no cobrados",
                            tint = InfoBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Sorteos finalizados no cobrados",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${snapshot.uncollectedDrawsCount} sorteo(s) en ${snapshot.uncollectedBoothsCount} puesto(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = netColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = formatMoney(snapshot.uncollectedNetFormulaTotal),
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("balance_grl_uncollected_net_total"),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = netColor
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            LedgerLineRow(
                label = "Venta total",
                amount = snapshot.uncollectedSales,
                prefix = "+",
                amountColor = MaterialTheme.colorScheme.onSurface
            )
            LedgerLineRow(
                label = "Premios",
                amount = snapshot.uncollectedPrizes,
                prefix = "−",
                amountColor = RiskRed
            )
            LedgerLineRow(
                label = "Comisión vendedor",
                amount = snapshot.uncollectedSellerComm,
                prefix = "−",
                amountColor = RiskAmber
            )
            LedgerLineRow(
                label = if (snapshot.isCommissionAdmin) {
                    "Comisión administrador (${String.format(Locale.US, "%.1f", snapshot.adminCommPct)}%)"
                } else {
                    "Comisión administrador (Salario fijo)"
                },
                amount = snapshot.uncollectedAdminComm,
                prefix = "−",
                amountColor = ImperialTeal
            )
            LedgerLineRow(
                label = if (snapshot.isCommissionAdmin) {
                    "Comisión gastos operativos (${String.format(Locale.US, "%.1f", snapshot.adminOpExpPct)}%)"
                } else {
                    "Comisión gastos operativos (Salario fijo)"
                },
                amount = snapshot.uncollectedOpExpComm,
                prefix = "−",
                amountColor = SlateTeal
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(9.dp),
                color = netColor.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Neto estimado a recaudar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = netColor
                    )
                    Text(
                        text = formatMoney(snapshot.uncollectedNetFormulaTotal),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = netColor
                    )
                }
            }

            if (snapshot.issuedInvoicesTotal > 0.005 || snapshot.uncollectedNetFormulaTotal != 0.0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Proyección total (Balance + No cobrado)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatMoney(snapshot.balanceGeneralTotal + snapshot.uncollectedNetFormulaTotal),
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerLineRow(
    label: String,
    amount: Double,
    prefix: String,
    amountColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "$prefix ${formatMoney(amount)}",
            style = MaterialTheme.typography.bodySmall,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = amountColor
        )
    }
}

private fun formatCompact(value: Double): String = when {
    value >= 1_000_000.0 -> "C$${String.format(Locale.US, "%.1fM", value / 1_000_000.0)}"
    value >= 1_000.0 -> "C$${String.format(Locale.US, "%.1fk", value / 1_000.0)}"
    else -> "C$${String.format(Locale.US, "%.0f", value)}"
}
