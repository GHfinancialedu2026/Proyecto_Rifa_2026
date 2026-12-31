package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.*
import com.example.data.repository.ActiveRotatorSellerLock
import com.example.data.repository.BoothTicketGroup
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.SellerTicketsSearchEngine
import com.example.data.repository.SellerTicketsTabMode
import com.example.ui.components.QrCodeVerificationBox
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.sellerTicketsHistoryItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    item {
        SellerTicketsContent(
            uiState = uiState,
            viewModel = viewModel,
            myBooth = myBooth,
            permittedDraws = permittedDraws,
            serverNowMillis = serverNowMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellerTicketsContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    val context = LocalContext.current
    val tenantDraws = remember(uiState.scopedDraws, permittedDraws, uiState.tickets, myBooth?.id) {
        val boothTicketDrawIds = if (myBooth != null) {
            uiState.tickets
                .filter { it.tenantId == uiState.activeTenantId && it.boothId == myBooth.id }
                .map { it.drawId }
                .toSet()
        } else {
            emptySet()
        }
        val combined = (permittedDraws + uiState.scopedDraws.filter { it.id in boothTicketDrawIds })
            .distinctBy { it.id }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(combined)
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }

    val currentUser = uiState.currentUser
    val drawsById = remember(uiState.scopedDraws) { uiState.scopedDraws.associateBy { it.id } }
    val activeRotatorSellerLock = remember(
        currentUser,
        myBooth,
        uiState.rotatorBoothAssignments,
        uiState.scopedDraws,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        if (currentUser == null) null
        else RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = currentUser,
            booth = myBooth,
            assignments = uiState.rotatorBoothAssignments,
            draws = uiState.scopedDraws,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    fun rotatorLockForTicket(ticket: BoothTicketGroup): com.example.data.repository.ActiveRotatorSellerLock? {
        if (currentUser == null || currentUser.roleEnum != UserRole.SELLER) return null
        if (activeRotatorSellerLock != null) return activeRotatorSellerLock
        val ticketDateKey = SellerTicketsSearchEngine.dayKeyOf(ticket.createdAt, effectiveTimeZone)
        return RotatorAssignmentEngine.findSellerDrawDenialByRotator(
            seller = currentUser,
            boothId = myBooth?.id ?: ticket.boothId,
            boothName = myBooth?.name ?: ticket.boothName,
            boothPermittedDrawIds = myBooth?.permittedDrawIds.orEmpty(),
            drawId = ticket.drawId,
            drawName = ticket.drawName,
            targetDateKey = ticketDateKey,
            assignments = uiState.rotatorBoothAssignments,
            drawsById = drawsById,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    val defaultDrawId = remember(tenantDraws, serverNowMillis / 60_000L, effectiveTimeZone.id) {
        RestrictedNumberValidator.selectNearestClosingActiveDraw(tenantDraws, serverNowMillis, effectiveTimeZone)?.id
            ?: tenantDraws.firstOrNull()?.id
            ?: ""
    }

    var selectedDateMillis by remember(myBooth?.id) {
        mutableLongStateOf(SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis))
    }
    var selectedDrawId by remember(myBooth?.id, tenantDraws.size) {
        mutableStateOf(defaultDrawId)
    }
    LaunchedEffect(tenantDraws) {
        if (selectedDrawId.isBlank() && tenantDraws.isNotEmpty()) {
            selectedDrawId = defaultDrawId
        }
    }

    var appliedDateMillis by remember(myBooth?.id) {
        mutableLongStateOf(SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis))
    }
    var appliedDrawId by remember(myBooth?.id, tenantDraws.size) {
        mutableStateOf(defaultDrawId)
    }
    LaunchedEffect(defaultDrawId) {
        if (appliedDrawId.isBlank() && defaultDrawId.isNotBlank()) {
            appliedDrawId = defaultDrawId
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var drawMenuExpanded by remember { mutableStateOf(false) }
    var activeTabMode by remember { mutableStateOf(SellerTicketsTabMode.SOLD) }
    var inspectedTicketFolio by remember { mutableStateOf<String?>(null) }
    var ticketPendingDeletion by remember { mutableStateOf<BoothTicketGroup?>(null) }

    val tenantTickets = remember(uiState.tickets, uiState.activeTenantId) {
        uiState.tickets.filter { it.tenantId == uiState.activeTenantId }
    }
    val tenantDeletedReports = remember(uiState.deletedTicketReports, uiState.activeTenantId) {
        uiState.deletedTicketReports.filter { it.tenantId == uiState.activeTenantId }
    }

    val searchResult = remember(
        myBooth,
        appliedDateMillis,
        appliedDrawId,
        uiState.scopedDraws,
        tenantTickets,
        uiState.users,
        tenantDeletedReports,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        SellerTicketsSearchEngine.searchBoothTicketsByDateAndDraw(
            booth = myBooth,
            selectedDateMillis = appliedDateMillis,
            drawId = appliedDrawId,
            draws = uiState.scopedDraws,
            allTenantTickets = tenantTickets,
            allUsers = uiState.users,
            deletedReports = tenantDeletedReports,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    val inspectedTicket = remember(inspectedTicketFolio, searchResult) {
        if (inspectedTicketFolio == null) null
        else (searchResult.soldTickets + searchResult.deletedTickets)
            .firstOrNull { it.folioUuid == inspectedTicketFolio }
    }

    val selectedDrawObj = tenantDraws.firstOrNull { it.id == selectedDrawId }
    val selectedDateDisplay = remember(selectedDateMillis, effectiveTimeZone.id) {
        SellerTicketsSearchEngine.displayDateOf(selectedDateMillis, effectiveTimeZone)
    }
    val todayStart = remember(serverNowMillis / 60_000L) {
        SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis)
    }
    val yesterdayStart = remember(todayStart) { todayStart - 86_400_000L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_tickets_screen"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Compact inline header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.tickets_screen_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (myBooth != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${myBooth.name} (${myBooth.displayBoothCode})",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (myBooth == null) {
            OutlinedCard(
                border = BorderStroke(1.dp, RiskAmber),
                colors = CardDefaults.outlinedCardColors(containerColor = RiskAmberContainer.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.StoreMallDirectory, contentDescription = null, tint = RiskAmber)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Sin puesto asignado",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Debes tener un puesto asignado con ID único para consultar el historial de tickets.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }

        if (activeRotatorSellerLock != null) {
            Surface(
                color = RiskRedContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tickets_rotator_lock_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = RiskRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Eliminación bloqueada por Rotador activo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = RiskRed
                        )
                        Text(
                            text = activeRotatorSellerLock.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // --- 1. PANEL COMPACTO DE BÚSQUEDA (Fecha + Hoy/Ayer en Fila 1 | Sorteo + Buscar en Fila 2) ---
        val isTodaySelected = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis) ==
            SellerTicketsSearchEngine.dayKeyOf(todayStart)
        val isYesterdaySelected = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis) ==
            SellerTicketsSearchEngine.dayKeyOf(yesterdayStart)

        SystemTitledPanel(
            title = "Búsqueda de Tickets",
            icon = Icons.Default.Search,
            headerColor = MaterialTheme.colorScheme.primary,
            bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            bodySpacing = 6.dp,
            modifier = Modifier.testTag("tickets_search_panel")
        ) {
            // Row 1: Date Picker Button + Quick Chips ("Hoy" / "Ayer") on one compact line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedCard(
                    onClick = { showDatePicker = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("tickets_date_picker_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = "Seleccionar fecha",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = selectedDateDisplay,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ArrowDropDown,
                            contentDescription = "Cambiar fecha",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Surface(
                    onClick = {
                        selectedDateMillis = todayStart
                        appliedDateMillis = todayStart
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isTodaySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isTodaySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tickets_date_today_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Hoy",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isTodaySelected) {
                                panelHeaderContentColor(MaterialTheme.colorScheme.primary)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Surface(
                    onClick = {
                        selectedDateMillis = yesterdayStart
                        appliedDateMillis = yesterdayStart
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isYesterdaySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isYesterdaySelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tickets_date_yesterday_chip")
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Ayer",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isYesterdaySelected) {
                                panelHeaderContentColor(MaterialTheme.colorScheme.primary)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // Row 2: Draw Selector Dropdown + Compact Search Button side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExposedDropdownMenuBox(
                    expanded = drawMenuExpanded,
                    onExpandedChange = { drawMenuExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedDrawObj?.let { "${it.name} (${it.cutoffTime})" } ?: "Seleccionar sorteo",
                        onValueChange = {},
                        readOnly = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        leadingIcon = {
                            if (selectedDrawObj != null) {
                                Box(
                                    modifier = Modifier
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(Color(selectedDrawObj.colorHex))
                                )
                            } else {
                                Icon(
                                    Icons.Default.ConfirmationNumber,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = drawMenuExpanded) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("tickets_draw_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = drawMenuExpanded,
                        onDismissRequest = { drawMenuExpanded = false }
                    ) {
                        tenantDraws.forEach { draw ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(draw.colorHex))
                                        )
                                        Text(
                                            text = "${draw.name} • ${draw.cutoffTime}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (draw.id == selectedDrawId) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                },
                                onClick = {
                                    selectedDrawId = draw.id
                                    appliedDrawId = draw.id
                                    drawMenuExpanded = false
                                },
                                modifier = Modifier.testTag("tickets_draw_opt_${draw.id}")
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        appliedDateMillis = selectedDateMillis
                        appliedDrawId = selectedDrawId
                    },
                    enabled = selectedDrawId.isNotBlank(),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("tickets_search_btn")
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.tickets_search_button),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // --- 2. RESUMEN COMPACTO (DEBAJO DEL PANEL DE BÚSQUEDA, SOLO SI HAY RESULTADOS) ---
        if (searchResult.hasResults && searchResult.draw != null) {
            val draw = searchResult.draw
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tickets_summary_panel")
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Compact single-line draw header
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
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(draw.colorHex))
                            )
                            Text(
                                text = draw.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${searchResult.dateDisplay} • ${draw.cutoffTime} • ${draw.payoutMultiplier.toInt()}x",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            color = if (searchResult.isDrawFinished) RiskRedContainer else RiskGreenContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = searchResult.drawStatusLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (searchResult.isDrawFinished) RiskRed else RiskGreen,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Compact single-row Sold vs Deleted counts strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tickets_summary_counts"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = RiskGreenContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.8.dp, RiskGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Vend.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${searchResult.soldTicketsCount}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = RiskGreen
                                    )
                                }
                                Text(
                                    text = formatMoney(searchResult.totalSoldAmount),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = RiskRedContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.8.dp, RiskRed.copy(alpha = 0.4f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Elim.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${searchResult.deletedTicketsCount}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = RiskRed
                                    )
                                }
                                Text(
                                    text = formatMoney(searchResult.totalDeletedAmount),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Compact single-line contributors strip
                    if (searchResult.contributors.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.testTag("tickets_summary_contributors")
                        ) {
                            items(searchResult.contributors, key = { it.userId }) { contributor ->
                                val isRotator = contributor.role == UserRole.ROTATOR
                                Surface(
                                    color = if (isRotator) BurnishedGoldContainer else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (isRotator) BurnishedGold else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isRotator) Icons.Default.SwapHoriz else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = if (isRotator) DeepInkText else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "${contributor.fullName} · ${if (isRotator) "Rot." else "Vend."} ${contributor.soldTicketCount}v/${contributor.deletedTicketCount}e",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isRotator) DeepInkText else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- 3. SELECTOR COMPACTO: BOLETOS VENDIDOS vs BOLETOS ELIMINADOS ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val soldSelected = activeTabMode == SellerTicketsTabMode.SOLD
            Surface(
                onClick = { activeTabMode = SellerTicketsTabMode.SOLD },
                shape = RoundedCornerShape(8.dp),
                color = if (soldSelected) RiskGreen else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (soldSelected) RiskGreen else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("tickets_tab_sold")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = if (soldSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Vendidos (${searchResult.soldTicketsCount})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (soldSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val deletedSelected = activeTabMode == SellerTicketsTabMode.DELETED
            Surface(
                onClick = { activeTabMode = SellerTicketsTabMode.DELETED },
                shape = RoundedCornerShape(8.dp),
                color = if (deletedSelected) RiskRed else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (deletedSelected) RiskRed else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("tickets_tab_deleted")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        tint = if (deletedSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Eliminados (${searchResult.deletedTicketsCount})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (deletedSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // --- 4. LISTA COMPACTA DE RESULTADOS ORDENADOS POR HORA DE VENTA DE MAYOR A MENOR ---
        val displayedList = if (activeTabMode == SellerTicketsTabMode.SOLD) {
            searchResult.soldTickets
        } else {
            searchResult.deletedTickets
        }

        if (activeTabMode == SellerTicketsTabMode.DELETED && searchResult.deletedTickets.isNotEmpty()) {
            Surface(
                color = RiskRedContainer.copy(alpha = 0.4f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(0.8.dp, RiskRed.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AssignmentTurnedIn,
                        contentDescription = null,
                        tint = RiskRed,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${stringResource(R.string.tickets_deleted_report_saved)} (${searchResult.deletedTicketsCount} registro${if (searchResult.deletedTicketsCount == 1) "" else "s"}).",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (displayedList.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tickets_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (activeTabMode == SellerTicketsTabMode.SOLD) Icons.Default.Receipt else Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (activeTabMode == SellerTicketsTabMode.SOLD) {
                            "No se encontraron boletos vendidos"
                        } else {
                            "No hay boletos eliminados registrados"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Puesto ${myBooth.name} (${myBooth.displayBoothCode}) • Fecha ${searchResult.dateDisplay}" +
                            (searchResult.draw?.let { " • ${it.name}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val tableHeaderBg = MaterialTheme.colorScheme.primary
            val tableHeaderFg = panelHeaderContentColor(tableHeaderBg)
            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Compact Table Header Row: ID / Hora | Núms. | Valor
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tableHeaderBg)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID / Hora",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = tableHeaderFg,
                            modifier = Modifier.weight(1.4f)
                        )
                        Text(
                            text = "Núms.",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = tableHeaderFg,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.55f)
                        )
                        Text(
                            text = "Valor",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            fontWeight = FontWeight.Bold,
                            color = tableHeaderFg,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.05f)
                        )
                    }

                    displayedList.forEachIndexed { index, ticket ->
                        if (index > 0) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        }
                        SellerTicketListRowCard(
                            ticket = ticket,
                            isAlternateRow = index % 2 == 1,
                            isRotatorDeleteLocked = !ticket.isVoided && rotatorLockForTicket(ticket) != null,
                            onClick = { inspectedTicketFolio = ticket.folioUuid }
                        )
                    }
                }
            }
        }
    }

    // --- Material 3 Date Picker Dialog ---
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(selectedDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utc ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utc)
                            selectedDateMillis = localStart
                            appliedDateMillis = localStart
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("tickets_date_picker_confirm")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // --- Ticket Detail + Single Reprint (Using Saved Printer Config) + Delete Popup ---
    if (inspectedTicket != null) {
        val canOperateTickets = !uiState.isBlockedByNoInternet
        val inspectedTicketRotatorLock = rotatorLockForTicket(inspectedTicket)
        val printerCfg = uiState.systemPrefs.printerConfig
        val savedPrinterLabel = if (printerCfg.isConfigured) {
            "${printerCfg.displayName} • ${printerCfg.shortSpecSummary}"
        } else {
            "Sin impresora configurada (configure en menú Impresora)"
        }
        SellerTicketDetailDialog(
            ticket = inspectedTicket,
            isInternetConnected = canOperateTickets,
            activeRotatorSellerLock = inspectedTicketRotatorLock,
            savedPrinterSummary = savedPrinterLabel,
            customerDisplayName = remember(inspectedTicket.customerNameEnc) {
                viewModel.decryptField(inspectedTicket.customerNameEnc)
                    .takeIf { it.isNotBlank() && it != "[Cifrado E2EE]" }
                    ?: "Venta Anónima"
            },
            onReprint = {
                viewModel.reprintTicketFolioAndPrint(context, inspectedTicket.folioUuid)
                inspectedTicketFolio = null
            },
            onRequestDelete = {
                if (inspectedTicketRotatorLock != null) {
                    // Blocked because a rotator is assigned to this draw or the current draw window
                } else if (canOperateTickets) {
                    ticketPendingDeletion = inspectedTicket
                } else {
                    viewModel.refreshConnectivityNow()
                }
            },
            onDismiss = { inspectedTicketFolio = null }
        )
    }

    // --- Delete Confirmation Dialog (Saves Persistent DeletedTicketReportEntity) ---
    val pendingDel = ticketPendingDeletion
    if (pendingDel != null) {
        var deleteReason by remember(pendingDel.folioUuid) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { ticketPendingDeletion = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.DeleteForever,
                    contentDescription = null,
                    tint = RiskRed,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "Eliminar Boleto ${pendingDel.shortTicketId}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Esta acción anulará el boleto del sorteo '${pendingDel.drawName}' (${pendingDel.numbersCount} número${if (pendingDel.numbersCount == 1) "" else "s"} por ${formatMoney(pendingDel.totalPaid)}) y guardará automáticamente un reporte permanente de boleto eliminado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val canDeleteOnline = !uiState.isBlockedByNoInternet
                    val isBlockedByRotator = activeRotatorSellerLock != null
                    if (isBlockedByRotator) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = null,
                                    tint = RiskRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = activeRotatorSellerLock?.message.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    } else if (!canDeleteOnline) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiOff,
                                    contentDescription = null,
                                    tint = RiskRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.internet_delete_blocked_msg),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Motivo de eliminación (opcional)") },
                        placeholder = { Text("Ej: Error de digitación / cliente canceló") },
                        singleLine = false,
                        maxLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ticket_delete_reason_input")
                    )
                }
            },
            confirmButton = {
                val canDeleteOnline = !uiState.isBlockedByNoInternet
                val isBlockedByRotator = activeRotatorSellerLock != null
                Button(
                    enabled = canDeleteOnline && !isBlockedByRotator,
                    onClick = {
                        viewModel.voidTicketFolio(pendingDel.folioUuid, deleteReason)
                        ticketPendingDeletion = null
                        inspectedTicketFolio = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    modifier = Modifier.testTag("ticket_delete_confirm_btn")
                ) {
                    Text(
                        when {
                            isBlockedByRotator -> "Bloqueado (Rotador)"
                            !canDeleteOnline -> "Bloqueado (Sin Internet)"
                            else -> "Confirmar Eliminación"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { ticketPendingDeletion = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun SellerTicketListRowCard(
    ticket: BoothTicketGroup,
    isAlternateRow: Boolean = false,
    isRotatorDeleteLocked: Boolean = false,
    onClick: () -> Unit
) {
    val saleTimeStr = remember(ticket.createdAt) {
        SellerTicketsSearchEngine.displayTimeOf(ticket.createdAt)
    }
    val isRotator = ticket.sellerRole == UserRole.ROTATOR
    val rowBg = when {
        ticket.isVoided -> RiskRedContainer.copy(alpha = 0.16f)
        isAlternateRow -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.surface
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("ticket_row_${ticket.shortTicketId}"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Column 1: ID + Sale Time + Seller/Role
            Column(
                modifier = Modifier.weight(1.4f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = ticket.shortTicketId,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (ticket.isVoided) RiskRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = saleTimeStr,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = ticket.sellerName,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        color = if (isRotator) BurnishedGoldContainer else ImperialTeal.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(3.dp)
                    ) {
                        Text(
                            text = if (isRotator) "Rotador" else "Vendedor",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                            color = if (isRotator) DeepInkText else ImperialTeal,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                        )
                    }
                    if (isRotatorDeleteLocked) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text(
                                text = "Bloq.",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                color = RiskRed,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                            )
                        }
                    }
                }
            }

            // Column 2: Quantity of numbers sold on this ticket
            Box(
                modifier = Modifier.weight(0.55f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${ticket.numbersCount}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            // Column 3: Value Paid + Prize/Reprint indicator + Chevron
            Row(
                modifier = Modifier.weight(1.05f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (ticket.isLoyaltyFreeTicket) "GRATIS" else formatMoney(ticket.totalPaid),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            textDecoration = if (ticket.isVoided) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (ticket.isVoided) RiskRed else RiskGreen,
                        maxLines = 1
                    )
                    if (!ticket.isVoided && ticket.prizePayoutStatus == PrizePayoutStatus.PENDING_PAYOUT) {
                        Surface(
                            color = BurnishedGoldContainer,
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text(
                                text = "PEND. ${formatMoney(ticket.prizeAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                color = DeepInkText,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (!ticket.isVoided && (ticket.isPrizePaid || ticket.prizePayoutStatus == PrizePayoutStatus.PAID)) {
                        Surface(
                            color = RiskGreenContainer,
                            shape = RoundedCornerShape(3.dp)
                        ) {
                            Text(
                                text = "PAGADO",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                color = RiskGreen,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (ticket.reprintCount > 0 && !ticket.isVoided) {
                        Text(
                            text = "Reimp. #${ticket.reprintCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                            color = BurnishedGold,
                            maxLines = 1
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Ver detalle del boleto",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Compact single-line report footer for deleted tickets
        val delReport = ticket.deletionReport
        if (ticket.isVoided) {
            val delTimeStr = delReport?.let {
                SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(it.deletedAt))
            } ?: ""
            Surface(
                color = RiskRedContainer.copy(alpha = 0.45f),
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (delReport != null) {
                        "Eliminado por ${delReport.deletedByName} (${delReport.deletedByRoleEnum.labelEs}) • $delTimeStr • ${delReport.reason}"
                    } else {
                        "Boleto eliminado/anulado"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SellerTicketDetailDialog(
    ticket: BoothTicketGroup,
    isInternetConnected: Boolean,
    activeRotatorSellerLock: ActiveRotatorSellerLock? = null,
    savedPrinterSummary: String = "",
    customerDisplayName: String,
    onReprint: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val fullDateTime = remember(ticket.createdAt) {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(ticket.createdAt))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(ticket.drawColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Boleto ${ticket.shortTicketId}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = ticket.drawName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = if (ticket.isVoided) RiskRedContainer else RiskGreenContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (ticket.isVoided) "ELIMINADO" else "VÁLIDO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (ticket.isVoided) RiskRed else RiskGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Metadata Card
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Puesto: ${ticket.boothName} (ID: ${ticket.boothCode})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (ticket.raffleName.isNotBlank()) {
                            Text(
                                text = "Rifa: ${ticket.raffleName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Vendido por: ${ticket.sellerName} (${ticket.sellerRoleLabel})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Fecha y hora: $fullDateTime",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        Text(
                            text = "Cliente: $customerDisplayName${if (ticket.customerCode.isNotBlank()) " (${ticket.customerCode})" else ""}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Pago: ${ticket.paymentMethod.labelEs}" +
                                if (ticket.reprintCount > 0) " • Reimpresiones: ${ticket.reprintCount}" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Scannable QR Box
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    QrCodeVerificationBox(code = ticket.qrCodeHash)
                }

                HorizontalDivider()

                // Numbers List
                Text(
                    text = "Jugadas (${ticket.numbersCount} ${if (ticket.numbersCount == 1) "número" else "números"})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                ticket.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Nº ${item.number.padStart(2, '0')}",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = com.example.data.repository.formatNetCurrency(ticket.currency.symbol, item.amount),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VALOR PAGADO",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (ticket.isLoyaltyFreeTicket) "CANJE GRATIS" else formatMoney(ticket.totalPaid),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (ticket.isVoided) RiskRed else RiskGreen
                    )
                }

                // Deletion Report Details (if deleted)
                if (ticket.isVoided) {
                    val report = ticket.deletionReport
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Reporte de Boleto Eliminado",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                            if (report != null) {
                                val delTs = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                                    .format(Date(report.deletedAt))
                                Text(
                                    text = "Eliminado por: ${report.deletedByName} (${report.deletedByRoleEnum.labelEs})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText
                                )
                                Text(
                                    text = "Fecha eliminación: $delTs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText
                                )
                                Text(
                                    text = "Motivo: ${report.reason}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText
                                )
                            } else {
                                Text(
                                    text = "Boleto anulado y excluido de ventas válidas.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                } else if (!ticket.canDelete) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Sorteo finalizado: ya no es posible eliminar este boleto.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (activeRotatorSellerLock != null) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ticket_detail_rotator_lock_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = null,
                                tint = RiskRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeRotatorSellerLock.message,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                } else if (!isInternetConnected) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ticket_detail_no_internet_notice")
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = RiskRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.internet_delete_blocked_msg),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                }
                if (!ticket.isVoided && savedPrinterSummary.isNotBlank()) {
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Print,
                                contentDescription = null,
                                tint = ImperialTeal,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Impresora guardada: $savedPrinterSummary",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!ticket.isVoided && ticket.canDelete) {
                    val canDeleteNow = isInternetConnected && activeRotatorSellerLock == null
                    OutlinedButton(
                        enabled = canDeleteNow,
                        onClick = onRequestDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        border = BorderStroke(1.dp, if (canDeleteNow) RiskRed else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.testTag("ticket_detail_delete_btn")
                    ) {
                        Icon(
                            imageVector = when {
                                activeRotatorSellerLock != null -> Icons.Default.Block
                                !isInternetConnected -> Icons.Default.WifiOff
                                else -> Icons.Default.Delete
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            when {
                                activeRotatorSellerLock != null -> "Bloqueado (Rotador)"
                                !isInternetConnected -> "Sin internet"
                                else -> "Eliminar"
                            }
                        )
                    }
                }
                if (!ticket.isVoided) {
                    Button(
                        onClick = onReprint,
                        modifier = Modifier.testTag("ticket_detail_reprint_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.tickets_reprint_action))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
