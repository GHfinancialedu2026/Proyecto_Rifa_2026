package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.AdminBoothMessageEntity
import com.example.data.local.AdminMessageCategory
import com.example.data.local.UserRole
import com.example.data.repository.AdminBoothMessagingEngine
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun AdminBoothMessagesScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    if (actor.roleEnum != UserRole.ADMINISTRATOR) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Sección exclusiva para el departamento del Administrador.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val dateFormatter = remember(effectiveTimeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply {
            timeZone = effectiveTimeZone
        }
    }

    val adminBooths = remember(actor, uiState.booths) {
        AdminBoothMessagingEngine.resolveAdminOwnedBooths(actor, uiState.booths)
    }
    val usersById = remember(uiState.users) { uiState.users.associateBy { it.id } }
    val sentMessages = uiState.adminSentBoothMessages

    // Composer state
    var titleInput by remember { mutableStateOf("") }
    var bodyInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(AdminMessageCategory.ORIENTACION) }
    var targetAllBooths by remember { mutableStateOf(true) }
    var selectedBoothIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isPriority by remember { mutableStateOf(true) }

    // History filter state
    var historySearch by remember { mutableStateOf("") }
    var historyCategoryFilter by remember { mutableStateOf<AdminMessageCategory?>(null) }
    var pendingDeleteMessage by remember { mutableStateOf<AdminBoothMessageEntity?>(null) }

    val filteredHistory = remember(sentMessages, historySearch, historyCategoryFilter) {
        sentMessages.filter { msg ->
            (historyCategoryFilter == null || msg.categoryEnum == historyCategoryFilter) &&
                (historySearch.isBlank() ||
                    msg.title.contains(historySearch, ignoreCase = true) ||
                    msg.body.contains(historySearch, ignoreCase = true) ||
                    msg.targetBoothNamesSummary.contains(historySearch, ignoreCase = true))
        }
    }

    val assignedSellersCount = remember(adminBooths, uiState.users, actor) {
        val fromBooths = adminBooths.map { it.assignedSellerId }.filter { it.isNotBlank() }.toSet()
        val fromUsers = uiState.users.filter {
            it.tenantId == actor.tenantId &&
                it.roleEnum.isStandardSeller &&
                it.isActive &&
                (it.administratorId == actor.id || it.createdByUserId == actor.id)
        }.map { it.id }.toSet()
        (fromBooths + fromUsers).size
    }

    val scheme = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_messages_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Summary Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = scheme.primary,
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = scheme.onPrimary.copy(alpha = 0.16f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Campaign,
                                contentDescription = "Mensajes a puestos",
                                tint = scheme.onPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Mensajes y Orientaciones a Puestos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimary
                        )
                        Text(
                            text = "${adminBooths.size} puestos • $assignedSellersCount vendedores asignados • ${sentMessages.size} enviados",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onPrimary.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }

        // Composer Card
        item {
            ElevatedCard(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.elevatedCardColors(containerColor = scheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_msg_composer_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EditNote,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Nuevo Mensaje / Orientación",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Target Scope Selector
                    Text(
                        text = "Destinatarios",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = targetAllBooths,
                            onClick = { targetAllBooths = true },
                            label = { Text("Todos mis puestos (${adminBooths.size})", maxLines = 1) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Groups,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_msg_target_all_chip")
                        )
                        FilterChip(
                            selected = !targetAllBooths,
                            onClick = { targetAllBooths = false },
                            label = {
                                Text(
                                    text = if (selectedBoothIds.isEmpty()) "Elegir puestos" else "Elegidos (${selectedBoothIds.size})",
                                    maxLines = 1
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_msg_target_specific_chip")
                        )
                    }

                    if (!targetAllBooths) {
                        if (adminBooths.isEmpty()) {
                            Text(
                                text = "Aún no tienes puestos registrados bajo tu administración.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskAmber
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                adminBooths.forEach { booth ->
                                    val isChosen = booth.id in selectedBoothIds
                                    val sellerName = usersById[booth.assignedSellerId]?.fullName
                                    FilterChip(
                                        selected = isChosen,
                                        onClick = {
                                            selectedBoothIds = if (isChosen) {
                                                selectedBoothIds - booth.id
                                            } else {
                                                selectedBoothIds + booth.id
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = if (!sellerName.isNullOrBlank()) {
                                                    "${booth.name} ($sellerName)"
                                                } else {
                                                    booth.name
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        leadingIcon = if (isChosen) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_msg_booth_chip_${booth.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Category Selector
                    Text(
                        text = "Tipo de comunicado",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = scheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AdminMessageCategory.entries.forEach { cat ->
                            val isSelected = selectedCategory == cat
                            val catColor = adminMessageCategoryColor(cat)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.labelEs, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = adminMessageCategoryIcon(cat),
                                        contentDescription = null,
                                        tint = if (isSelected) catColor else scheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_msg_cat_${cat.name}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = titleInput,
                        onValueChange = { titleInput = it },
                        label = { Text("Asunto / Título de la orientación") },
                        placeholder = { Text("Ej. Cambio de horario, meta del día, instrucción de caja...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_msg_title_input")
                    )

                    OutlinedTextField(
                        value = bodyInput,
                        onValueChange = { bodyInput = it },
                        label = { Text("Mensaje u orientación para los puestos") },
                        placeholder = { Text("Escribe aquí las indicaciones claras para tus vendedores...") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_msg_body_input")
                    )

                    // Priority Switch Strip (ON by default)
                    Surface(
                        color = if (isPriority) RiskAmberContainer.copy(alpha = 0.65f) else scheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isPriority) RiskAmber else scheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PriorityHigh,
                                    contentDescription = null,
                                    tint = if (isPriority) RiskAmber else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Mostrar con Prioridad Alta",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Aparece como aviso prioritario inmediato en pantalla a los vendedores asignados.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = isPriority,
                                onCheckedChange = { isPriority = it },
                                modifier = Modifier.testTag("admin_msg_priority_switch")
                            )
                        }
                    }

                    val canSend = titleInput.isNotBlank() &&
                        bodyInput.isNotBlank() &&
                        (targetAllBooths || selectedBoothIds.isNotEmpty())

                    Button(
                        enabled = canSend,
                        onClick = {
                            viewModel.sendAdminBoothMessage(
                                title = titleInput,
                                body = bodyInput,
                                category = selectedCategory,
                                targetAllBooths = targetAllBooths,
                                selectedBoothIds = selectedBoothIds,
                                isPriority = isPriority,
                                onSuccess = {
                                    titleInput = ""
                                    bodyInput = ""
                                    selectedCategory = AdminMessageCategory.ORIENTACION
                                    isPriority = true
                                    if (!targetAllBooths) {
                                        selectedBoothIds = emptySet()
                                    }
                                }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("admin_msg_send_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (targetAllBooths) {
                                "Enviar a Todos los Puestos"
                            } else {
                                "Enviar a ${selectedBoothIds.size} Puesto(s)"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Sent Messages History Header & Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Historial de Mensajes Enviados (${filteredHistory.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.primary
                )
                OutlinedTextField(
                    value = historySearch,
                    onValueChange = { historySearch = it },
                    placeholder = { Text("Buscar por asunto, contenido o puesto...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (historySearch.isNotBlank()) {
                        {
                            IconButton(onClick = { historySearch = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_msg_history_search")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = historyCategoryFilter == null,
                        onClick = { historyCategoryFilter = null },
                        label = { Text("Todos") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    AdminMessageCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = historyCategoryFilter == cat,
                            onClick = { historyCategoryFilter = if (historyCategoryFilter == cat) null else cat },
                            label = { Text(cat.labelEs) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredHistory.isEmpty()) {
            item {
                OutlinedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailUnread,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = if (sentMessages.isEmpty()) {
                                "Aún no has enviado mensajes a tus puestos"
                            } else {
                                "Sin coincidencias con el filtro actual"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Redacta una orientación arriba para que aparezca como prioridad a tus vendedores.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredHistory, key = { it.id }) { msg ->
                val expectedRecipients = remember(msg, adminBooths, uiState.users) {
                    AdminBoothMessagingEngine.resolveExpectedRecipientCount(msg, adminBooths, uiState.users)
                }
                val catColor = adminMessageCategoryColor(msg.categoryEnum)
                val readReceipts = msg.readReceipts

                ElevatedCard(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.elevatedCardColors(containerColor = scheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_sent_msg_card_${msg.id}")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .background(catColor)
                        )
                        Column(
                            modifier = Modifier.padding(14.dp),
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
                                    Surface(
                                        color = catColor.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = msg.categoryEnum.labelEs.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = catColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (msg.isPriority) {
                                        Surface(
                                            color = RiskAmber.copy(alpha = 0.18f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "PRIORIDAD",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskAmber,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { pendingDeleteMessage = msg },
                                    modifier = Modifier.testTag("admin_delete_msg_btn_${msg.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Eliminar mensaje",
                                        tint = RiskRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Text(
                                text = msg.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = msg.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurface
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Para: ${msg.targetBoothNamesSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = scheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = dateFormatter.format(Date(msg.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = scheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

                            // Read-receipt summary strip
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (readReceipts.isNotEmpty()) Icons.Default.DoneAll else Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = if (readReceipts.isNotEmpty()) RiskGreen else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (expectedRecipients > 0) {
                                        "Leído por ${readReceipts.size} de $expectedRecipients vendedor(es)"
                                    } else {
                                        "Confirmado por ${readReceipts.size} vendedor(es)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (readReceipts.isNotEmpty()) RiskGreen else scheme.onSurfaceVariant
                                )
                            }
                            if (readReceipts.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    readReceipts.forEach { receipt ->
                                        Surface(
                                            color = RiskGreenContainer.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = "✓ ${receipt.userName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = RiskGreen,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteMessage?.let { toDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteMessage = null },
            title = { Text("Eliminar mensaje") },
            text = {
                Text("¿Deseas eliminar el mensaje '${toDelete.title}'? También dejará de mostrarse en el historial de los puestos.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAdminBoothMessage(toDelete.id)
                        pendingDeleteMessage = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteMessage = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

internal fun adminMessageCategoryColor(category: AdminMessageCategory): Color = when (category) {
    AdminMessageCategory.URGENTE -> RiskRed
    AdminMessageCategory.AVISO_OPERATIVO -> RiskAmber
    AdminMessageCategory.ORIENTACION -> ImperialTeal
}

internal fun adminMessageCategoryIcon(category: AdminMessageCategory) = when (category) {
    AdminMessageCategory.URGENTE -> Icons.Default.PriorityHigh
    AdminMessageCategory.AVISO_OPERATIVO -> Icons.Default.Campaign
    AdminMessageCategory.ORIENTACION -> Icons.Default.TipsAndUpdates
}
