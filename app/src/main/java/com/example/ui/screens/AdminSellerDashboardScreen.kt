package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CompensationType
import com.example.data.repository.AdminDashboardActiveDrawRow
import com.example.data.repository.AdminDashboardFleetTotals
import com.example.data.repository.AdminDashboardUnpaidPrizeItem
import com.example.data.repository.AdminSellerDashboardEngine
import com.example.data.repository.AdminSellerDashboardSnapshot
import com.example.data.repository.formatNetCurrency
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSellerDashboardScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenCollections: () -> Unit
) {
    val actor = uiState.currentUser ?: return
    val printContext = LocalContext.current
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()

    val sellerOptions = remember(
        uiState.activeTenantId,
        uiState.users,
        uiState.scopedBooths,
        actor.id,
        actor.role
    ) {
        AdminSellerDashboardEngine.resolveAssignedSellers(uiState)
    }

    val allSnapshots = remember(
        sellerOptions,
        uiState.tickets,
        uiState.draws,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedCollectionInvoices,
        uiState.scopedReclaimedPendingPrizes,
        uiState.scopedRotatorCashCollections,
        uiState.winningNumberSales,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        sellerOptions.map { option ->
            AdminSellerDashboardEngine.buildSellerSnapshot(
                option = option,
                uiState = uiState,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
    }

    val fleetTotals = remember(allSnapshots) {
        AdminSellerDashboardEngine.computeFleetTotals(allSnapshots)
    }

    var selectedSellerId by remember(actor.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(allSnapshots) {
        if (selectedSellerId == null || allSnapshots.none { it.option.seller.id == selectedSellerId }) {
            selectedSellerId = allSnapshots.firstOrNull()?.option?.seller?.id
        }
    }

    val selectedSnapshot = remember(allSnapshots, selectedSellerId) {
        allSnapshots.firstOrNull { it.option.seller.id == selectedSellerId }
            ?: allSnapshots.firstOrNull()
    }

    var sellerDropdownExpanded by remember { mutableStateOf(false) }
    var expandActiveDraws by remember(selectedSellerId) { mutableStateOf(false) }
    var showCollectedUnpaidDialog by remember(selectedSellerId) { mutableStateOf(false) }
    var expandInvoiceUnpaid by remember(selectedSellerId) { mutableStateOf(false) }

    val updatedTimestamp = remember(serverNowMillis / 60_000L, activeTimeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            timeZone = activeTimeZone
        }.format(Date(serverNowMillis))
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("admin_seller_dashboard_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Header ("Arqueo de caja de Vendedores") + Print Audit Button
            item(key = "admin_dash_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Arqueo de caja de Vendedores",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Corte en tiempo real • $updatedTimestamp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selectedSnapshot != null) {
                        Spacer(Modifier.width(10.dp))
                        FilledTonalButton(
                            onClick = {
                                val lines = AdminSellerDashboardEngine.buildPrintableAuditLines(
                                    snapshot = selectedSnapshot,
                                    adminName = actor.fullName,
                                    serverNowMillis = serverNowMillis,
                                    timeZone = activeTimeZone
                                )
                                viewModel.printGeneralReport(
                                    printContext = printContext,
                                    title = "ARQUEO DE CAJA DE VENDEDORES",
                                    subtitle = "${selectedSnapshot.option.seller.fullName} • ${selectedSnapshot.option.boothDisplayLabel}",
                                    lines = lines,
                                    footer = "Arqueo de Efectivo en Mano — Depto. Administrador"
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_dash_print_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Print,
                                contentDescription = "Imprimir arqueo de caja del vendedor seleccionado",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Imprimir", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Empty state if Admin has no assigned sellers yet
            if (allSnapshots.isEmpty() || selectedSnapshot == null) {
                item(key = "admin_dash_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_dash_empty_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PeopleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Sin vendedores asignados",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Cuando tengas vendedores asignados a tus puestos, aquí podrás seleccionarlos para realizar su arqueo de caja y verificar el efectivo que deben tener en mano.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                return@LazyColumn
            }

            // 2. Clean Dropdown Selector Card for Assigned Sellers
            item(key = "admin_dash_seller_selector") {
                val sel = selectedSnapshot.option
                val compTag = if (sel.seller.compEnum == CompensationType.PERCENTAGE) {
                    "Comisión ${"%.0f".format(sel.seller.commissionPct)}%"
                } else {
                    "Pago Fijo"
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = sellerDropdownExpanded,
                            onExpandedChange = { sellerDropdownExpanded = !sellerDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = "${sel.seller.fullName} — ${sel.boothDisplayLabel}",
                                onValueChange = {},
                                readOnly = true,
                                singleLine = true,
                                label = { Text("Vendedor para arqueo (${allSnapshots.size} asignados)") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.PersonSearch,
                                        contentDescription = "Seleccionar vendedor asignado",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = sellerDropdownExpanded)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                    .fillMaxWidth()
                                    .testTag("admin_dash_seller_dropdown")
                            )

                            ExposedDropdownMenu(
                                expanded = sellerDropdownExpanded,
                                onDismissRequest = { sellerDropdownExpanded = false },
                                modifier = Modifier.heightIn(max = 320.dp)
                            ) {
                                allSnapshots.forEach { snap ->
                                    val isSelected = snap.option.seller.id == selectedSnapshot.option.seller.id
                                    DropdownMenuItem(
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = snap.option.seller.fullName,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = formatNetCurrency("C$", snap.sellerRequiredCashOnHandOutsideInvoice),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                Text(
                                                    text = "${snap.option.boothDisplayLabel} • Factura: ${formatNetCurrency("C$", snap.activeInvoiceToDeliverAmount)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.Storefront,
                                                contentDescription = null,
                                                tint = if (isSelected) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        },
                                        onClick = {
                                            selectedSellerId = snap.option.seller.id
                                            sellerDropdownExpanded = false
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 52.dp)
                                            .testTag("admin_dash_seller_menu_item_${snap.option.seller.id}")
                                    )
                                }
                            }
                        }

                        // Crisp metadata row under dropdown (no awkward clipped supporting text)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = compTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = selectedSnapshot.activeInvoiceStatusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. HERO CARD — Total de dinero que debe tener el vendedor en mano (FUERA de la factura)
            item(key = "admin_dash_hero_cash_in_hand") {
                AdminSellerCashInHandHeroCard(snapshot = selectedSnapshot)
            }

            // 4. KPI 1 — Total de dinero de la factura emitida y confirmada al vendedor
            item(key = "admin_dash_invoice_card") {
                AdminSellerIssuedInvoiceCard(
                    snapshot = selectedSnapshot,
                    onOpenCollections = onOpenCollections
                )
            }

            // 5. Section Header for the 3 Cash-in-Hand Components
            item(key = "admin_dash_components_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Desglose del Arqueo en Mano",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Componentes que el vendedor debe conservar fuera de la factura",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 6. KPI 2 — Total de venta del día de sorteos activos
            item(key = "admin_dash_active_sales_card") {
                AdminDashboardExpandableMetricCard(
                    title = "Total Venta del Día (Sorteos Activos)",
                    amount = selectedSnapshot.activeDrawsSalesToday,
                    subtitle = if (selectedSnapshot.activeDrawsCount > 0) {
                        "${selectedSnapshot.activeDrawsCount} sorteo(s) activo(s) • ${selectedSnapshot.activeDrawsTicketsCount} boleto(s) vendidos hoy"
                    } else {
                        "Sin ventas en sorteos activos al momento"
                    },
                    badgeText = "ACTIVOS HOY",
                    icon = Icons.Default.PointOfSale,
                    accentColor = ImperialTeal,
                    expanded = expandActiveDraws,
                    hasDetails = selectedSnapshot.activeDrawRows.isNotEmpty(),
                    onToggleExpand = { expandActiveDraws = !expandActiveDraws },
                    testTagName = "admin_dash_kpi_active_sales"
                ) {
                    ActiveDrawsDetailList(rows = selectedSnapshot.activeDrawRows)
                }
            }

            // 7. KPI 3 — Total de premios de sorteos cobrados no pagados (opens compact popup modal on tap)
            item(key = "admin_dash_collected_unpaid_prizes_card") {
                val reclaimedCount = selectedSnapshot.excludedReclaimedTicketsCount
                val extraReclaimedNote = if (reclaimedCount > 0) {
                    " • $reclaimedCount ya requerido(s) por Admin (${formatNetCurrency("C$", selectedSnapshot.excludedReclaimedPrizesTotal)})"
                } else ""
                val tapCue = if (selectedSnapshot.collectedDrawsAllUnpaidTickets.isNotEmpty()) {
                    " • Tocar para ver detalle"
                } else ""
                AdminDashboardExpandableMetricCard(
                    title = "Premios de Sorteos Cobrados No Pagados",
                    amount = selectedSnapshot.collectedDrawsUnpaidPrizesTotal,
                    subtitle = "${selectedSnapshot.collectedDrawsUnpaidTicketsCount} en mano del vendedor$extraReclaimedNote$tapCue",
                    badgeText = if (reclaimedCount > 0) "COBRADOS • $reclaimedCount REQ." else "COBRADOS PEND.",
                    icon = Icons.Default.EmojiEvents,
                    accentColor = RiskAmber,
                    expanded = false,
                    hasDetails = true,
                    opensPopup = true,
                    onToggleExpand = { showCollectedUnpaidDialog = true },
                    testTagName = "admin_dash_kpi_collected_unpaid_prizes"
                ) {}
            }

            // 8. KPI 4 — Total de premios de la factura emitida que aún están pendientes de pago
            item(key = "admin_dash_invoice_unpaid_prizes_card") {
                val invoiceSub = if (selectedSnapshot.activeIssuedInvoice != null) {
                    "${selectedSnapshot.issuedInvoiceUnpaidTicketsCount} boleto(s) ganador(es) sin pagar dentro de ${selectedSnapshot.issuedInvoiceFolioLabel}"
                } else {
                    "No hay factura emitida abierta para este vendedor"
                }
                AdminDashboardExpandableMetricCard(
                    title = "Premios de Factura Emitida Pendientes",
                    amount = selectedSnapshot.issuedInvoiceUnpaidPrizesTotal,
                    subtitle = invoiceSub,
                    badgeText = "FACTURA PEND.",
                    icon = Icons.Default.ReceiptLong,
                    accentColor = InfoBlue,
                    expanded = expandInvoiceUnpaid,
                    hasDetails = selectedSnapshot.issuedInvoiceUnpaidTickets.isNotEmpty(),
                    onToggleExpand = { expandInvoiceUnpaid = !expandInvoiceUnpaid },
                    testTagName = "admin_dash_kpi_invoice_unpaid_prizes"
                ) {
                    UnpaidPrizesDetailList(items = selectedSnapshot.issuedInvoiceUnpaidTickets)
                }
            }

            // Optional informational note if there are unpaid prizes on finished draws not yet billed in any invoice
            if (selectedSnapshot.unbilledFinishedDrawsUnpaidTicketsCount > 0) {
                item(key = "admin_dash_unbilled_unpaid_note") {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = boldAmountsAndCounts(
                                    text = "Nota: Hay ${selectedSnapshot.unbilledFinishedDrawsUnpaidTicketsCount} premio(s) pendiente(s) por ${formatNetCurrency("C$", selectedSnapshot.unbilledFinishedDrawsUnpaidPrizesTotal)} en sorteos finalizados aún sin facturar.",
                                    fontWeight = FontWeight.Black,
                                    highlightColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // 9. Fleet Consolidated Footer (when Admin supervises more than 1 seller)
            if (fleetTotals.sellersCount > 1) {
                item(key = "admin_dash_fleet_summary") {
                    AdminDashboardFleetTotalsCard(totals = fleetTotals)
                }
            }

            item(key = "admin_dash_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (showCollectedUnpaidDialog && selectedSnapshot != null) {
            CollectedUnpaidPrizesPopupDialog(
                snapshot = selectedSnapshot,
                onDismiss = { showCollectedUnpaidDialog = false }
            )
        }
    }
}

@Composable
private fun AdminSellerCashInHandHeroCard(
    snapshot: AdminSellerDashboardSnapshot
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            primaryColor,
            Color(
                red = (primaryColor.red * 0.72f + tertiaryColor.red * 0.28f).coerceIn(0f, 1f),
                green = (primaryColor.green * 0.72f + tertiaryColor.green * 0.28f).coerceIn(0f, 1f),
                blue = (primaryColor.blue * 0.72f + tertiaryColor.blue * 0.28f).coerceIn(0f, 1f),
                alpha = 1f
            )
        )
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_dash_hero_cash_on_hand")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .drawBehind {
                    drawCircle(
                        color = onPrimaryColor.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.6f,
                        center = Offset(size.width * 0.92f, size.height * 0.14f)
                    )
                    drawCircle(
                        color = onPrimaryColor.copy(alpha = 0.05f),
                        radius = size.minDimension * 0.42f,
                        center = Offset(size.width * 0.08f, size.height * 0.94f)
                    )
                }
                .padding(20.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = onPrimaryColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, onPrimaryColor.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Dinero que debe tener el vendedor en mano fuera de la factura",
                            tint = onPrimaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "EFECTIVO EN MANO (FUERA DE FACTURA)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.5.sp,
                            color = onPrimaryColor
                        )
                    }
                }

                // Giant Cash-in-Hand Figure
                Text(
                    text = formatNetCurrency("C$", snapshot.sellerRequiredCashOnHandOutsideInvoice),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 36.sp,
                        lineHeight = 42.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = onPrimaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("admin_dash_hero_cash_on_hand_amount")
                )

                // Clean 3-column mini formula strip so the Admin scans the 3 summed terms instantly
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroFormulaMiniPill(
                        label = "Activos",
                        amount = snapshot.activeDrawsSalesToday,
                        onPrimaryColor = onPrimaryColor,
                        modifier = Modifier.weight(1f)
                    )
                    HeroFormulaMiniPill(
                        label = "Cobrados",
                        amount = snapshot.collectedDrawsUnpaidPrizesTotal,
                        onPrimaryColor = onPrimaryColor,
                        modifier = Modifier.weight(1f)
                    )
                    HeroFormulaMiniPill(
                        label = "Factura Pend.",
                        amount = snapshot.issuedInvoiceUnpaidPrizesTotal,
                        onPrimaryColor = onPrimaryColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Drawer Reconciliation Strip: Invoice to Deliver vs Total Cash Before Delivery
                Surface(
                    color = onPrimaryColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, onPrimaryColor.copy(alpha = 0.24f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "FACTURA A ENTREGAR",
                                style = MaterialTheme.typography.labelSmall,
                                color = onPrimaryColor.copy(alpha = 0.82f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatNetCurrency("C$", snapshot.activeInvoiceToDeliverAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = onPrimaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(34.dp)
                                .background(onPrimaryColor.copy(alpha = 0.28f))
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "TOTAL EN GAVETA",
                                style = MaterialTheme.typography.labelSmall,
                                color = onPrimaryColor.copy(alpha = 0.82f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatNetCurrency("C$", snapshot.totalExpectedCashBeforeDelivery),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = onPrimaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroFormulaMiniPill(
    label: String,
    amount: Double,
    onPrimaryColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = onPrimaryColor.copy(alpha = 0.11f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = onPrimaryColor.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatNetCurrency("C$", amount),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = onPrimaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminSellerIssuedInvoiceCard(
    snapshot: AdminSellerDashboardSnapshot,
    onOpenCollections: () -> Unit
) {
    val activeInv = snapshot.activeIssuedInvoice
    val accent = when {
        snapshot.isActiveInvoiceConfirmedBySeller -> RiskGreen
        activeInv != null -> RiskAmber
        else -> MaterialTheme.colorScheme.outline
    }
    val statusBadge = when {
        snapshot.isActiveInvoiceConfirmedBySeller -> "CONFIRMADA"
        activeInv != null -> "EMITIDA"
        else -> "AL DÍA"
    }

    Surface(
        onClick = onOpenCollections,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.40f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_dash_kpi_issued_invoice")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Row 1: Icon + Title + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (snapshot.isActiveInvoiceConfirmedBySeller) {
                                Icons.Default.Verified
                            } else {
                                Icons.Default.RequestQuote
                            },
                            contentDescription = "Factura emitida y confirmada al vendedor",
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Factura Emitida y Confirmada",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = snapshot.activeInvoiceStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = statusBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            // Row 2: Full-width clear currency figure + details (never squeezed by buttons)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val primaryFigure = if (activeInv != null) {
                    snapshot.activeInvoiceToDeliverAmount
                } else {
                    snapshot.confirmedInvoicesTodayTotal
                }
                Text(
                    text = formatNetCurrency("C$", primaryFigure),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black
                    ),
                    color = accent
                )
                if (activeInv != null) {
                    Text(
                        text = boldAmountsAndCounts(
                            text = "Folio ${activeInv.invoiceFolio} • ${activeInv.pendingDrawsCount} sorteo(s) • Ventas ${formatNetCurrency("C$", activeInv.totalSales)}",
                            fontWeight = FontWeight.Black,
                            highlightColor = MaterialTheme.colorScheme.onSurface
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (snapshot.activeInvoiceAdminCoverOutflowAmount > 0.005) {
                        Text(
                            text = boldAmountsAndCounts(
                                text = "Saldo negativo: Administrador cubre ${formatNetCurrency("C$", snapshot.activeInvoiceAdminCoverOutflowAmount)}",
                                fontWeight = FontWeight.Black,
                                highlightColor = RiskRed
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RiskRed
                        )
                    }
                } else if (snapshot.confirmedInvoicesTodayCount > 0) {
                    Text(
                        text = boldAmountsAndCounts(
                            text = "${snapshot.confirmedInvoicesTodayCount} factura(s) confirmada(s) hoy ya recibidas",
                            fontWeight = FontWeight.Black,
                            highlightColor = MaterialTheme.colorScheme.onSurface
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Aún no hay facturas emitidas ni confirmadas hoy para este vendedor",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Row 3: Confirmed today info + clean navigation button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (snapshot.confirmedInvoicesTodayCount > 0) {
                        Text(
                            text = boldAmountsAndCounts(
                                text = "Confirmado hoy (${snapshot.confirmedInvoicesTodayCount})",
                                fontWeight = FontWeight.Black,
                                highlightColor = MaterialTheme.colorScheme.onSurface
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatNetCurrency("C$", snapshot.confirmedInvoicesTodayTotal),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Black
                            ),
                            color = RiskGreen
                        )
                    } else {
                        Text(
                            text = "Gestionar cobros y facturas",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onOpenCollections,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_dash_open_collections_btn")
                ) {
                    Text("Recaudaciones", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Ir a Recaudaciones",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminDashboardExpandableMetricCard(
    title: String,
    amount: Double,
    subtitle: String,
    badgeText: String,
    icon: ImageVector,
    accentColor: Color,
    expanded: Boolean,
    hasDetails: Boolean,
    opensPopup: Boolean = false,
    onToggleExpand: () -> Unit,
    testTagName: String,
    detailsContent: @Composable () -> Unit
) {
    Surface(
        onClick = { if (hasDetails) onToggleExpand() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .testTag(testTagName)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Row 1: Icon + Title + Expand/Popup affordance icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (hasDetails) {
                    Icon(
                        imageVector = when {
                            opensPopup -> Icons.Default.OpenInNew
                            expanded -> Icons.Default.ExpandLess
                            else -> Icons.Default.ExpandMore
                        },
                        contentDescription = when {
                            opensPopup -> "Abrir detalle en ventana emergente"
                            expanded -> "Ocultar detalle"
                            else -> "Ver detalle"
                        },
                        tint = if (opensPopup) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Row 2: Big clean tabular amount + crisp pill badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatNetCurrency("C$", amount),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = accentColor
                )
                Surface(
                    color = accentColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Row 3: Full-width readable subtitle
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )

            AnimatedVisibility(visible = expanded && hasDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    detailsContent()
                }
            }
        }
    }
}

@Composable
private fun ActiveDrawsDetailList(rows: List<AdminDashboardActiveDrawRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = row.drawName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${row.ticketsCount} boleto(s) vendido(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatNetCurrency("C$", row.salesAmount),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = ImperialTeal
                )
            }
        }
    }
}

@Composable
private fun UnpaidPrizesDetailList(items: List<AdminDashboardUnpaidPrizeItem>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.drawName} • #${item.winningNumber} (${item.shortFolio})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.drawDateDisplay} • ${item.sellerName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatNetCurrency("C$", item.prizeAmount),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = RiskAmber
                )
            }
        }
    }
}

@Composable
private fun AdminDashboardFleetTotalsCard(totals: AdminDashboardFleetTotals) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_dash_fleet_totals_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Groups,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Arqueo Consolidado (${totals.sellersCount} Vendedores)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            FleetSummaryRow("Efectivo Total en Mano (Fuera Facturas)", totals.totalCashOnHandOutsideInvoices, MaterialTheme.colorScheme.primary)
            FleetSummaryRow("Facturas Activas por Entregar", totals.totalActiveInvoicesToDeliver, RiskGreen)
            FleetSummaryRow("Ventas del Día (Sorteos Activos)", totals.totalActiveDrawsSalesToday, ImperialTeal)
            FleetSummaryRow("Premios Cobrados Pendientes", totals.totalCollectedDrawsUnpaidPrizes, RiskAmber)
            FleetSummaryRow("Premios en Facturas Emitidas Pend.", totals.totalIssuedInvoiceUnpaidPrizes, InfoBlue)
        }
    }
}

@Composable
private fun CollectedUnpaidPrizesPopupDialog(
    snapshot: AdminSellerDashboardSnapshot,
    onDismiss: () -> Unit
) {
    val allItems = snapshot.collectedDrawsAllUnpaidTickets
    val heldCount = snapshot.collectedDrawsUnpaidTicketsCount
    val reclaimedCount = snapshot.excludedReclaimedTicketsCount

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_dash_collected_unpaid_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.EmojiEvents,
                contentDescription = "Premios pendientes de sorteos cobrados",
                tint = RiskAmber
            )
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Premios Cobrados No Pagados",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${snapshot.option.seller.fullName} • ${snapshot.option.boothDisplayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Split summary header: In Seller's Hand vs Already Required by Administrator
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "En mano vendedor ($heldCount)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = formatNetCurrency("C$", snapshot.collectedDrawsUnpaidPrizesTotal),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = DeepInkText
                            )
                        }
                    }

                    if (reclaimedCount > 0) {
                        Surface(
                            color = InfoBlue.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.40f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_dash_reclaimed_summary_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Verified,
                                        contentDescription = "Premios ya requeridos por el Administrador",
                                        tint = InfoBlue,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Ya requeridos por Admin ($reclaimedCount)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = InfoBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = formatNetCurrency("C$", snapshot.excludedReclaimedPrizesTotal),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = InfoBlue
                                )
                            }
                        }
                    }
                }

                if (allItems.isEmpty()) {
                    Text(
                        text = "Este vendedor no tiene premios pendientes de pago en sorteos ya cobrados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(allItems, key = { it.folioUuid }) { item ->
                            val isReclaimed = item.isReclaimedByAdmin
                            val rowBg = if (isReclaimed) {
                                InfoBlue.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                            val rowBorder = if (isReclaimed) {
                                InfoBlue.copy(alpha = 0.45f)
                            } else {
                                RiskAmber.copy(alpha = 0.35f)
                            }
                            val accent = if (isReclaimed) InfoBlue else RiskAmber

                            Surface(
                                color = rowBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, rowBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(
                                        if (isReclaimed) {
                                            "admin_dash_reclaimed_prize_row_${item.folioUuid}"
                                        } else {
                                            "admin_dash_held_prize_row_${item.folioUuid}"
                                        }
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = accent.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "#${item.winningNumber}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = accent,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(1.dp)
                                        ) {
                                            Text(
                                                text = "${item.drawName} • ${item.shortFolio}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${item.drawDateDisplay} • ${item.sellerName}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Text(
                                            text = formatNetCurrency("C$", item.prizeAmount),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = accent
                                        )
                                    }

                                    // Visual status indicator row: Reclaimed by Admin vs Held by Seller
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isReclaimed) {
                                            Surface(
                                                color = InfoBlue.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Verified,
                                                        contentDescription = "Premio ya requerido por el Administrador",
                                                        tint = InfoBlue,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = "YA REQUERIDO POR ADMIN",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = InfoBlue
                                                    )
                                                }
                                            }
                                            val folioSuffix = if (item.reclaimedInvoiceFolio.isNotBlank()) {
                                                item.reclaimedInvoiceFolio
                                            } else {
                                                item.reclaimedStatusLabel
                                            }
                                            Text(
                                                text = folioSuffix,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        } else {
                                            Surface(
                                                color = RiskAmber.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.AccountBalanceWallet,
                                                        contentDescription = "Efectivo aún en mano del vendedor",
                                                        tint = RiskAmber,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Text(
                                                        text = "EN MANO DEL VENDEDOR",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = RiskAmber
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "Suma al arqueo",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    if (isReclaimed && item.reclaimedStatusLabel.isNotBlank()) {
                                        Text(
                                            text = "Estado: ${item.reclaimedStatusLabel} (no suma al efectivo en mano)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = InfoBlue.copy(alpha = 0.9f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_dash_collected_unpaid_dialog_close_btn")
            ) {
                Text("Cerrar", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FleetSummaryRow(label: String, amount: Double, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = formatNetCurrency("C$", amount),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor
        )
    }
}
