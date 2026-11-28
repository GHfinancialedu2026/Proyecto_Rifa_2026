package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.ui.components.SectionHeader
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class WinnerSearchDateMode(val labelEs: String) {
    ALL("Todas"),
    TODAY("Hoy"),
    SPECIFIC_DATE("Fecha Específica"),
    DAYS_7("7 Días"),
    DAYS_30("30 Días")
}

private enum class WinnerSearchStatusMode(val labelEs: String, val statusCode: String?) {
    ALL("Todos", null),
    ACTIVE("Activo", DailyDrawRegistryBuilder.STATUS_ACTIVE),
    CLOSED("Finalizado", DailyDrawRegistryBuilder.STATUS_CLOSED),
    DECLARED("Declarado", DailyDrawRegistryBuilder.STATUS_DECLARED)
}

/**
 * Executive Winning Number Management & Search Section (Owner & Management ONLY).
 * Positioned immediately to the left of "Usuarios" in Gestión (`OperationsAndUsersScreen`).
 *
 * Capabilities:
 * 1. Assign winning number to any draw by selecting Date + Draw Name + Winning Number (00–99).
 * 2. Search/filter daily registered draws by Date and Draw Name.
 * 3. Owner-exclusive ("Dueño") button to modify the winning number of a specific draw on a specific date,
 *    automatically updating all matching internal Sellers' and Rotators' records and recalculating their Premio.
 */
fun LazyListScope.executiveWinningNumbersItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    serverNowMillis: Long
) {
    item {
        ExecutiveWinningNumbersContent(
            uiState = uiState,
            viewModel = viewModel,
            actor = actor,
            serverNowMillis = serverNowMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExecutiveWinningNumbersContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    serverNowMillis: Long
) {
    val isOwner = actor.roleEnum == UserRole.OWNER
    val draws = remember(uiState.scopedDraws) {
        ExecutiveDrawPickerHelper.sortByCutoffAscending(uiState.scopedDraws)
    }
    val dailyEntries = uiState.scopedDailyDrawRegistry
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val todayKey = remember(serverNowMillis / 60_000L) { DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis) }

    // Most recently finished draw right now (pre-selected on load in the scrollable picker)
    val mostRecentlyFinishedDraw = remember(draws, serverNowMillis / 60_000L) {
        ExecutiveDrawPickerHelper.selectMostRecentlyFinishedDraw(draws, serverNowMillis)
    }

    // --- Section 1 State: Assign Winning Number (Date + Draw Name + Winning Number) ---
    var assignDateMillis by remember {
        mutableStateOf(DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis))
    }
    var showAssignDatePicker by remember { mutableStateOf(false) }
    var selectedAssignDrawId by remember(draws.map { it.id }) {
        mutableStateOf(mostRecentlyFinishedDraw?.id ?: draws.firstOrNull()?.id.orEmpty())
    }
    if (draws.none { it.id == selectedAssignDrawId } && draws.isNotEmpty()) {
        selectedAssignDrawId = mostRecentlyFinishedDraw?.id ?: draws.first().id
    }
    val drawPickerListState = rememberLazyListState()
    LaunchedEffect(draws.map { it.id }) {
        val idx = draws.indexOfFirst { it.id == selectedAssignDrawId }
        if (idx >= 0) {
            // Keep pre-selected recently-finished draw cleanly visible inside the 3-row vertical viewport
            drawPickerListState.scrollToItem((idx - 1).coerceAtLeast(0))
        }
    }
    var winningNumberInput by remember { mutableStateOf("") }

    val selectedAssignDraw = draws.firstOrNull { it.id == selectedAssignDrawId }
    val assignDateKey = remember(assignDateMillis) { DailyDrawRegistryBuilder.dayKeyOf(assignDateMillis) }
    val existingForAssignSelection = remember(dailyEntries, selectedAssignDrawId, assignDateKey) {
        dailyEntries.firstOrNull { it.drawId == selectedAssignDrawId && it.drawDateKey == assignDateKey }
    }
    val dailyEntriesByDrawForSelectedDate = remember(dailyEntries, assignDateKey) {
        dailyEntries.filter { it.drawDateKey == assignDateKey }.associateBy { it.drawId }
    }
    val isAssignFuture = assignDateKey > todayKey
    val isAssignDrawFinished = selectedAssignDraw != null &&
        DailyDrawRegistryBuilder.isDrawFinishedForDate(assignDateKey, selectedAssignDraw.cutoffTime, serverNowMillis)
    val isAssignNotFinished = selectedAssignDraw != null && !isAssignDrawFinished
    val alreadyDeclaredAndNotOwner = !existingForAssignSelection?.winningNumber.isNullOrBlank() && !isOwner

    // --- Section 2 State: Search & Filter by Date + Draw + Draw Status ---
    var searchDateMode by remember { mutableStateOf(WinnerSearchDateMode.ALL) }
    var filterSpecificDateMillis by remember {
        mutableStateOf(DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis))
    }
    var showFilterDatePicker by remember { mutableStateOf(false) }
    var filterDrawId by remember { mutableStateOf("") }
    var searchStatusMode by remember { mutableStateOf(WinnerSearchStatusMode.ALL) }

    // Owner-exclusive Modify Winner Dialog State
    var modifyingEntry by remember { mutableStateOf<DailyDrawRegistryEntity?>(null) }
    var inspectedExecutiveSummary by remember { mutableStateOf<ExecutiveWinningDrawSummaryEntity?>(null) }

    val executiveSummaries = uiState.scopedExecutiveWinningDrawSummaries
    val executiveSummariesById = remember(executiveSummaries) {
        executiveSummaries.associateBy { it.id }
    }
    val liveTotalInternalBoothsCount = remember(uiState.booths) {
        uiState.booths.count {
            it.tenantId == com.example.security.SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
        }
    }

    val filteredSummaries = remember(
        executiveSummaries,
        searchDateMode,
        filterSpecificDateMillis,
        filterDrawId,
        todayKey,
        serverNowMillis / 60_000L
    ) {
        val specificKey = DailyDrawRegistryBuilder.dayKeyOf(filterSpecificDateMillis)
        val sevenDaysStart = DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis - 7L * 86_400_000L)
        val thirtyDaysStart = DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis - 30L * 86_400_000L)
        executiveSummaries.filter { summary ->
            val matchesDate = when (searchDateMode) {
                WinnerSearchDateMode.ALL -> true
                WinnerSearchDateMode.TODAY -> summary.drawDateKey == todayKey
                WinnerSearchDateMode.SPECIFIC_DATE -> summary.drawDateKey == specificKey
                WinnerSearchDateMode.DAYS_7 -> summary.drawDateMillis >= sevenDaysStart
                WinnerSearchDateMode.DAYS_30 -> summary.drawDateMillis >= thirtyDaysStart
            }
            val matchesDraw = filterDrawId.isBlank() || summary.drawId == filterDrawId
            matchesDate && matchesDraw
        }
    }

    val filteredEntries = remember(
        dailyEntries,
        searchDateMode,
        filterSpecificDateMillis,
        filterDrawId,
        searchStatusMode,
        todayKey,
        serverNowMillis / 60_000L
    ) {
        val specificKey = DailyDrawRegistryBuilder.dayKeyOf(filterSpecificDateMillis)
        val sevenDaysStart = DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis - 7L * 86_400_000L)
        val thirtyDaysStart = DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis - 30L * 86_400_000L)

        val filtered = dailyEntries.filter { entry ->
            val matchesDate = when (searchDateMode) {
                WinnerSearchDateMode.ALL -> true
                WinnerSearchDateMode.TODAY -> entry.drawDateKey == todayKey
                WinnerSearchDateMode.SPECIFIC_DATE -> entry.drawDateKey == specificKey
                WinnerSearchDateMode.DAYS_7 -> entry.drawDateMillis >= sevenDaysStart
                WinnerSearchDateMode.DAYS_30 -> entry.drawDateMillis >= thirtyDaysStart
            }
            val matchesDraw = filterDrawId.isBlank() || entry.drawId == filterDrawId
            val liveStatus = DailyDrawRegistryBuilder.effectiveStatusOf(entry, serverNowMillis)
            val matchesStatus = searchStatusMode.statusCode == null || liveStatus == searchStatusMode.statusCode
            matchesDate && matchesDraw && matchesStatus
        }
        ExecutiveDrawPickerHelper.sortDailyRegistryByCutoffAscending(filtered)
    }

    val hasActiveSearchFilters = searchDateMode != WinnerSearchDateMode.ALL ||
        filterDrawId.isNotBlank() ||
        searchStatusMode != WinnerSearchStatusMode.ALL

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("executive_winning_numbers_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "Números Ganadores de Sorteos",
            subtitle = if (isOwner) {
                "Asigne ganadores por fecha y sorteo • Dueño: facultad exclusiva para modificar ganadores existentes"
            } else {
                "Asigne ganadores oficiales por fecha y sorteo • Solo el Dueño puede modificar un ganador ya registrado"
            }
        )

        // --- CARD 1: Assign Winning Number by Date & Draw Name (Distinct Executive Tinted Panel) ---
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            ),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("assign_winner_form_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(6.dp).size(18.dp)
                            )
                        }
                        Text(
                            text = "Agregar Número Ganador",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "REGISTRO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                // 1. Date Picker Field
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Fecha del Sorteo:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    OutlinedButton(
                        onClick = { showAssignDatePicker = true },
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("assign_winner_date_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Seleccionar fecha del sorteo",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${dateFormatter.format(Date(assignDateMillis))}${if (assignDateKey == todayKey) " (Hoy)" else ""}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // 2. Vertical Scrollable Draw Selector (Shows ONLY 3 Draws at a time; larger bold names)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nombre del Sorteo:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (draws.size > 3) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = "Deslizar sorteos",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Deslice ↑↓ (${draws.size} sorteos)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (draws.isEmpty()) {
                        Text(
                            text = "No hay sorteos configurados. Cree sorteos en la pestaña 'Sorteos'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        // Fixed viewport showing exactly 3 rows (3 * 58dp + 2 * 6dp spacing + 12dp padding = 198dp)
                        val visibleSlots = draws.size.coerceAtMost(3)
                        val pickerHeight = (visibleSlots * 58 + (visibleSlots - 1).coerceAtLeast(0) * 6 + 12).dp
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("assign_winner_draw_vertical_picker")
                        ) {
                            LazyColumn(
                                state = drawPickerListState,
                                contentPadding = PaddingValues(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(pickerHeight)
                            ) {
                                items(draws, key = { it.id }) { draw ->
                                    val isSelected = selectedAssignDrawId == draw.id
                                    val isRecentlyFinished = mostRecentlyFinishedDraw?.id == draw.id
                                    val existingWinner = dailyEntriesByDrawForSelectedDate[draw.id]?.winningNumber
                                    val isFinishedForDate = DailyDrawRegistryBuilder.isDrawFinishedForDate(
                                        assignDateKey,
                                        draw.cutoffTime,
                                        serverNowMillis
                                    )
                                    val drawColor = Color(draw.colorHex)

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f)
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(58.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedAssignDrawId = draw.id }
                                            .testTag("assign_winner_draw_chip_${draw.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clip(CircleShape)
                                                    .background(drawColor)
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = draw.name,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("Cierre: ${draw.cutoffTime}")
                                                        if (!existingWinner.isNullOrBlank()) {
                                                            append(" • Ganador #$existingWinner")
                                                        } else if (isRecentlyFinished && isFinishedForDate && assignDateKey == todayKey) {
                                                            append(" • Recién finalizado")
                                                        } else if (isFinishedForDate) {
                                                            append(" • Finalizado")
                                                        } else {
                                                            append(" • No finalizado")
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when {
                                                        !isFinishedForDate -> RiskRed
                                                        isRecentlyFinished && assignDateKey == todayKey -> MaterialTheme.colorScheme.primary
                                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Sorteo seleccionado",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Context Banner if draw has not finished or already declared
                when {
                    isAssignFuture -> {
                        Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Regla general: No se puede agregar número ganador a una fecha futura porque el sorteo aún no ha finalizado.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    isAssignNotFinished && selectedAssignDraw != null -> {
                        Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Regla general: No se puede agregar número ganador porque '${selectedAssignDraw.name}' aún no ha finalizado (finaliza a las ${selectedAssignDraw.cutoffTime}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    alreadyDeclaredAndNotOwner -> {
                        Surface(color = RiskAmberContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Este sorteo ya tiene ganador oficial (Nº ${existingForAssignSelection?.winningNumber}) para el ${dateFormatter.format(Date(assignDateMillis))}. Únicamente el Dueño puede modificarlo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    !existingForAssignSelection?.winningNumber.isNullOrBlank() && isOwner -> {
                        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "Ganador actual para esta fecha: Nº ${existingForAssignSelection?.winningNumber}. Al actualizar, se recalcularán todas las ventas del sistema Interno de este sorteo y fecha, marcando cada número ganador en Pendiente de Pago y actualizando el registro ejecutivo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InfoBlue,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                // 3. Winning Number Input + Save Button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = winningNumberInput,
                        onValueChange = { winningNumberInput = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Nº Ganador (00–99)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = selectedAssignDraw != null && isAssignDrawFinished && !alreadyDeclaredAndNotOwner,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assign_winner_number_input")
                    )
                    Button(
                        enabled = selectedAssignDraw != null &&
                            winningNumberInput.isNotBlank() &&
                            isAssignDrawFinished &&
                            !alreadyDeclaredAndNotOwner,
                        onClick = {
                            selectedAssignDraw?.let { draw ->
                                viewModel.declareWinningNumberForDate(
                                    draw = draw,
                                    winningNumber = winningNumberInput,
                                    targetDateMillis = assignDateMillis
                                )
                                winningNumberInput = ""
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("assign_winner_submit_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (!existingForAssignSelection?.winningNumber.isNullOrBlank() && isOwner) "Actualizar"
                            else "Guardar"
                        )
                    }
                }
            }
        }

        // --- CARD 2: Search & Filter Draws by Date + Draw Name (Neutral Surface Panel) ---
        OutlinedCard(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("winner_search_filters_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = ImperialTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Buscar Sorteos (Fecha, Sorteo y Estado)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (hasActiveSearchFilters) {
                        TextButton(
                            onClick = {
                                searchDateMode = WinnerSearchDateMode.ALL
                                filterDrawId = ""
                                searchStatusMode = WinnerSearchStatusMode.ALL
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("winner_search_clear_btn")
                        ) {
                            Text("Limpiar")
                        }
                    }
                }

                // Date Filter Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filtrar por Fecha:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WinnerSearchDateMode.entries) { mode ->
                            FilterChip(
                                selected = searchDateMode == mode,
                                onClick = { searchDateMode = mode },
                                leadingIcon = if (mode == WinnerSearchDateMode.SPECIFIC_DATE) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(mode.labelEs) },
                                modifier = Modifier.testTag("winner_filter_date_${mode.name.lowercase()}")
                            )
                        }
                    }

                    if (searchDateMode == WinnerSearchDateMode.SPECIFIC_DATE) {
                        OutlinedButton(
                            onClick = { showFilterDatePicker = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("winner_filter_specific_date_btn")
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = "Elegir fecha", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Fecha seleccionada: ${dateFormatter.format(Date(filterSpecificDateMillis))}")
                        }
                    }
                }

                // Draw Name Filter Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filtrar por Sorteo:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = filterDrawId.isBlank(),
                                onClick = { filterDrawId = "" },
                                label = { Text("Todos") },
                                modifier = Modifier.testTag("winner_filter_draw_all")
                            )
                        }
                        items(draws, key = { it.id }) { draw ->
                            FilterChip(
                                selected = filterDrawId == draw.id,
                                onClick = { filterDrawId = draw.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(draw.colorHex))
                                    )
                                },
                                label = { Text(draw.name) },
                                modifier = Modifier.testTag("winner_filter_draw_${draw.id}")
                            )
                        }
                    }
                }

                // Draw Status Filter Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filtrar por Estado del Sorteo:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WinnerSearchStatusMode.entries) { statusMode ->
                            FilterChip(
                                selected = searchStatusMode == statusMode,
                                onClick = { searchStatusMode = statusMode },
                                label = { Text(statusMode.labelEs) },
                                modifier = Modifier.testTag("winner_filter_status_${statusMode.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // --- CARD 3: Executive Internal Winning Summary (Owner & Management) ---
        ExecutiveWinningSummaryOverviewCard(
            summaries = filteredSummaries,
            liveTotalInternalBoothsCount = liveTotalInternalBoothsCount,
            onInspectSummary = { summary -> inspectedExecutiveSummary = summary }
        )

        // --- RESULTS LIST ---
        if (filteredEntries.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("winner_search_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "No se encontraron sorteos para los filtros seleccionados.",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredEntries.forEach { entry ->
                    val entryFinished = DailyDrawRegistryBuilder.isDrawFinishedForDate(
                        entry.drawDateKey,
                        entry.cutoffTime,
                        serverNowMillis
                    )
                    val entryEffectiveStatus = DailyDrawRegistryBuilder.effectiveStatusOf(
                        entry,
                        serverNowMillis
                    )
                    val matchingSummary = executiveSummariesById[entry.id]
                    ExecutiveWinnerRecordCard(
                        entry = entry,
                        effectiveStatus = entryEffectiveStatus,
                        isFinished = entryFinished,
                        displayDate = dateFormatter.format(Date(entry.drawDateMillis)),
                        isToday = entry.drawDateKey == todayKey,
                        isOwner = isOwner,
                        executiveSummary = matchingSummary,
                        onInspectSummary = {
                            if (matchingSummary != null) {
                                inspectedExecutiveSummary = matchingSummary
                            }
                        },
                        onOwnerModifyClick = {
                            if (entryFinished) {
                                modifyingEntry = entry
                            }
                        }
                    )
                }
            }
        }
    }

    // --- Dialog: DatePicker for Assigning Winning Number ---
    if (showAssignDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(assignDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showAssignDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            assignDateMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                        }
                        showAssignDatePicker = false
                    },
                    modifier = Modifier.testTag("assign_winner_date_ok")
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showAssignDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha del Sorteo", modifier = Modifier.padding(16.dp)) })
        }
    }

    // --- Dialog: DatePicker for Filtering by Specific Date ---
    if (showFilterDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(filterSpecificDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showFilterDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            filterSpecificDateMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                        }
                        showFilterDatePicker = false
                    },
                    modifier = Modifier.testTag("winner_filter_date_ok")
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showFilterDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state, title = { Text("Filtrar Fecha Específica", modifier = Modifier.padding(16.dp)) })
        }
    }

    // --- Dialog: Owner-Exclusive Modify Winning Number (Finished Draws ONLY) ---
    val targetModify = modifyingEntry
    if (targetModify != null && isOwner &&
        DailyDrawRegistryBuilder.isDrawFinishedForDate(targetModify.drawDateKey, targetModify.cutoffTime, serverNowMillis)
    ) {
        var newNum by remember(targetModify.id) { mutableStateOf(targetModify.winningNumber.orEmpty()) }
        AlertDialog(
            onDismissRequest = { modifyingEntry = null },
            title = { Text("Modificar Ganador • ${targetModify.drawName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Fecha: ${dateFormatter.format(Date(targetModify.drawDateMillis))} (${targetModify.drawDateKey})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ID Diario: ${targetModify.dailyIdentifier}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Ganador Actual: ${targetModify.winningNumber?.let { "#$it" } ?: "Sin declarar"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Facultad exclusiva del Dueño: al guardar el cambio, se actualizarán todos los registros de ventas del sistema Interno de este sorteo y fecha (marcando cada número ganador en Pendiente de Pago), se actualizará el registro ejecutivo de premios y puestos internos, se recalcularán los cierres en Pendiente de Cobro y se notificará a cada Administrador.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newNum,
                        onValueChange = { newNum = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text("Nuevo Número Ganador (00–99)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_modify_winner_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newNum.isNotBlank(),
                    onClick = {
                        viewModel.modifyWinningNumberByOwner(targetModify, newNum)
                        modifyingEntry = null
                    },
                    modifier = Modifier.testTag("owner_modify_winner_confirm_btn")
                ) {
                    Text("Guardar Cambio")
                }
            },
            dismissButton = {
                TextButton(onClick = { modifyingEntry = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    val inspected = inspectedExecutiveSummary
    if (inspected != null) {
        val matchingSales = remember(uiState.scopedWinningNumberSales, inspected.drawId, inspected.drawDateKey) {
            uiState.scopedWinningNumberSales.filter {
                it.drawId == inspected.drawId && it.drawDateKey == inspected.drawDateKey
            }
        }
        ExecutiveWinningSalesDetailDialog(
            summary = inspected,
            winningSales = matchingSales,
            isOwner = isOwner,
            onDismiss = { inspectedExecutiveSummary = null }
        )
    }
}

@Composable
private fun ExecutiveWinnerRecordCard(
    entry: DailyDrawRegistryEntity,
    effectiveStatus: String,
    isFinished: Boolean,
    displayDate: String,
    isToday: Boolean,
    isOwner: Boolean,
    executiveSummary: ExecutiveWinningDrawSummaryEntity?,
    onInspectSummary: () -> Unit,
    onOwnerModifyClick: () -> Unit
) {
    val hasWinner = !entry.winningNumber.isNullOrBlank()
    val (statusBg, statusFg, statusDisplayLabel) = when (effectiveStatus) {
        DailyDrawRegistryBuilder.STATUS_DECLARED -> Triple(RiskGreenContainer, RiskGreen, "DECLARADO")
        DailyDrawRegistryBuilder.STATUS_CLOSED -> Triple(RiskAmberContainer, DeepInkText, "FINALIZADO")
        else -> Triple(InfoBlue.copy(alpha = 0.16f), InfoBlue, "ACTIVO")
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("executive_winner_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(entry.drawColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = entry.winningNumber?.let { "#$it" } ?: "--",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.drawName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$displayDate • Corte ${entry.cutoffTime} • ${entry.payoutMultiplier.toInt()}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isToday) {
                                Surface(
                                    color = ImperialTeal.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "HOY",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ImperialTeal,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "ID: ${entry.dailyIdentifier}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = statusDisplayLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Winning Number Summary + Owner-Exclusive Modify Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasWinner) "Número Ganador: #${entry.winningNumber}" else "Número Ganador: Pendiente",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasWinner) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!entry.declaredByName.isNullOrBlank()) {
                        Text(
                            text = "Declarado por: ${entry.declaredByName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isFinished) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.75f),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LockClock,
                                contentDescription = "Sorteo no finalizado",
                                tint = RiskRed,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "No finalizado",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RiskRed
                            )
                        }
                    }
                } else if (isOwner) {
                    FilledTonalButton(
                        onClick = onOwnerModifyClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("owner_modify_winner_btn_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Modificar número ganador",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasWinner) "Modificar" else "Asignar")
                    }
                } else if (hasWinner) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Solo Dueño edita",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (executiveSummary != null) {
                ExecutiveWinnerCardSummaryStrip(
                    summary = executiveSummary,
                    onInspectDetails = onInspectSummary
                )
            }
        }
    }
}

internal object ExecutiveDrawPickerHelper {
    private fun cutoffMinutesKey(cutoffTime: String): Int {
        val parsed = RestrictedNumberValidator.parseCutoffHourMinute(cutoffTime)
        return if (parsed != null) parsed.first * 60 + parsed.second else Int.MAX_VALUE
    }

    /**
     * Orders draws ascending by cutoff hour ("de menor a mayor"), tie-breaking alphabetically.
     */
    fun sortByCutoffAscending(draws: List<DrawEntity>): List<DrawEntity> {
        return draws.sortedWith(
            compareBy<DrawEntity>(
                { cutoffMinutesKey(it.cutoffTime) },
                { it.name.lowercase() }
            )
        )
    }

    /**
     * Orders daily draw registry entries by newest date first, and within each date
     * strictly ascending by cutoff time ("hora de finalización de menor a mayor").
     */
    fun sortDailyRegistryByCutoffAscending(
        entries: List<DailyDrawRegistryEntity>
    ): List<DailyDrawRegistryEntity> {
        return entries.sortedWith(
            compareByDescending<DailyDrawRegistryEntity> { it.drawDateMillis }
                .thenBy { cutoffMinutesKey(it.cutoffTime) }
                .thenBy { it.drawName.lowercase() }
        )
    }

    /**
     * Selects the draw that most recently finished ("el que recién finalizó"):
     * 1. Among draws whose cutoff time for today has already passed (`cutoffMillis <= serverNowMillis`),
     *    selects the one with the latest cutoff time (smallest elapsed time since finishing).
     * 2. If no draw has passed today's cutoff yet (e.g., early morning before the first draw),
     *    wraps around to the draw with the latest cutoff time of the daily cycle (the last one that finished).
     */
    fun selectMostRecentlyFinishedDraw(
        draws: List<DrawEntity>,
        serverNowMillis: Long
    ): DrawEntity? {
        if (draws.isEmpty()) return null
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = serverNowMillis }

        val parsedDraws = draws.mapNotNull { draw ->
            val hm = RestrictedNumberValidator.parseCutoffHourMinute(draw.cutoffTime) ?: return@mapNotNull null
            val cutoffCal = (cal.clone() as java.util.Calendar).apply {
                set(java.util.Calendar.HOUR_OF_DAY, hm.first)
                set(java.util.Calendar.MINUTE, hm.second)
                set(java.util.Calendar.SECOND, 0)
                set(java.util.Calendar.MILLISECOND, 0)
            }
            draw to cutoffCal.timeInMillis
        }

        if (parsedDraws.isEmpty()) return draws.firstOrNull()

        // 1. Draws that already finished today -> pick the one with the smallest elapsed time (latest cutoff <= now)
        val finishedToday = parsedDraws.filter { (_, cutoffMs) -> cutoffMs <= serverNowMillis }
        if (finishedToday.isNotEmpty()) {
            return finishedToday.maxByOrNull { (_, cutoffMs) -> cutoffMs }?.first
        }

        // 2. Early morning before the first draw of the day -> wrap around to the latest draw in the daily cycle
        return parsedDraws.maxByOrNull { (_, cutoffMs) -> cutoffMs }?.first ?: draws.firstOrNull()
    }
}

