package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BoothChangeHistoryEntity
import com.example.data.local.UserRole
import com.example.ui.components.formatMoney
import com.example.ui.components.formatTimestampEs
import com.example.ui.theme.*

/**
 * Full-detail modal log of every Booth ("Puesto") creation ("CREADO") and modification ("MODIFICADO"),
 * accessible directly from inside the Puestos panel.
 */
@Composable
fun BoothChangeHistoryDialog(
    entries: List<BoothChangeHistoryEntity>,
    onDismiss: () -> Unit
) {
    var actionFilter by remember { mutableStateOf<String?>(null) } // null = Todos, "CREADO", "MODIFICADO"
    var searchQuery by remember { mutableStateOf("") }

    val createdCount = remember(entries) { entries.count { it.actionType == "CREADO" } }
    val modifiedCount = remember(entries) { entries.count { it.actionType == "MODIFICADO" } }

    val filteredEntries = remember(entries, actionFilter, searchQuery) {
        val q = searchQuery.trim()
        entries.filter { entry ->
            (actionFilter == null || entry.actionType == actionFilter) &&
                (q.isBlank() ||
                    entry.boothName.contains(q, ignoreCase = true) ||
                    (entry.previousBoothName?.contains(q, ignoreCase = true) == true) ||
                    entry.raffleName.contains(q, ignoreCase = true) ||
                    entry.assignedSellerName.contains(q, ignoreCase = true) ||
                    entry.actorName.contains(q, ignoreCase = true) ||
                    entry.location.contains(q, ignoreCase = true))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp)
                .fillMaxHeight(0.88f)
                .testTag("booth_change_history_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "Registro de puestos",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Registro de Puestos",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Historial completo de creación y modificación (${entries.size})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_booth_change_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar registro de puestos"
                        )
                    }
                }

                // Filter chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = actionFilter == null,
                        onClick = { actionFilter = null },
                        label = { Text("Todos (${entries.size})") },
                        modifier = Modifier.testTag("booth_history_filter_all")
                    )
                    FilterChip(
                        selected = actionFilter == "CREADO",
                        onClick = { actionFilter = "CREADO" },
                        label = { Text("Creados ($createdCount)") },
                        modifier = Modifier.testTag("booth_history_filter_created")
                    )
                    FilterChip(
                        selected = actionFilter == "MODIFICADO",
                        onClick = { actionFilter = "MODIFICADO" },
                        label = { Text("Modificados ($modifiedCount)") },
                        modifier = Modifier.testTag("booth_history_filter_modified")
                    )
                }

                // Search input
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar por puesto, rifa, vendedor o usuario") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("booth_history_search_input")
                )

                // Entries list
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = if (entries.isEmpty()) {
                                    "Aún no existen registros de creación o modificación de puestos."
                                } else {
                                    "No se encontraron registros que coincidan con los filtros."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("booth_history_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            BoothChangeHistoryCard(entry = entry)
                        }
                    }
                }

                // Footer button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("booth_history_done_btn")
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun BoothChangeHistoryCard(entry: BoothChangeHistoryEntity) {
    val isModified = entry.actionType == "MODIFICADO"
    val badgeBg = if (isModified) RiskAmberContainer else RiskGreenContainer
    val badgeFg = if (isModified) DeepInkText else RiskGreen
    val badgeLabel = if (isModified) "MODIFICADO" else "CREADO"
    val roleLabel = UserRole.entries.firstOrNull { it.name == entry.actorRole }?.labelEs ?: entry.actorRole

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("booth_history_card_${entry.id}"),
        border = BorderStroke(
            1.dp,
            if (isModified) BurnishedGold.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = if (isModified) BurnishedGold.copy(alpha = 0.2f) else ImperialTeal.copy(alpha = 0.18f),
                        shape = CircleShape,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isModified) Icons.Default.Edit else Icons.Default.AddBusiness,
                                contentDescription = badgeLabel,
                                tint = if (isModified) BurnishedGold else ImperialTeal,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = entry.boothName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatTimestampEs(entry.createdAt),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Actor metadata
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "Registrado por: ${entry.actorName} ($roleLabel)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Full booth configuration snapshot
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isModified) "Información Completa Actualizada" else "Información Completa del Puesto",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (entry.raffleName.isNotBlank()) {
                        Text("• Rifa oficial: ${entry.raffleName}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("• Nombre del puesto: ${entry.boothName}", style = MaterialTheme.typography.bodySmall)
                    Text("• Ubicación: ${entry.location}", style = MaterialTheme.typography.bodySmall)
                    Text("• Vendedor asignado: ${entry.assignedSellerName}", style = MaterialTheme.typography.bodySmall)
                    Text("• Límite máx. por número: ${formatMoney(entry.salesLimit)}", style = MaterialTheme.typography.bodySmall)
                    Text("• Sorteos permitidos: ${entry.permittedDrawNames}", style = MaterialTheme.typography.bodySmall)
                    Text("• Modo de tope: ${entry.capModeLabel}", style = MaterialTheme.typography.bodySmall)
                    Text("• Régimen: ${entry.salesRegimeLabel}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "• Impresión física: ${if (entry.physicalPrintEnabled) "Activa" else "Inactiva"} • Estado: ${if (entry.isSuspended) "SUSPENDIDO" else "ACTIVO"}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            // Before -> After diffs for MODIFICADO entries
            if (isModified) {
                val diffs = buildList {
                    if (entry.previousRaffleName != null && entry.previousRaffleName != entry.raffleName) {
                        add("Rifa: '${entry.previousRaffleName}' → '${entry.raffleName}'")
                    }
                    if (entry.previousBoothName != null && entry.previousBoothName != entry.boothName) {
                        add("Puesto: '${entry.previousBoothName}' → '${entry.boothName}'")
                    }
                    if (entry.previousLocation != null && entry.previousLocation != entry.location) {
                        add("Ubicación: '${entry.previousLocation}' → '${entry.location}'")
                    }
                    if (entry.previousAssignedSellerName != null && entry.previousAssignedSellerName != entry.assignedSellerName) {
                        add("Vendedor: ${entry.previousAssignedSellerName} → ${entry.assignedSellerName}")
                    }
                    if (entry.previousSalesLimit != null && entry.previousSalesLimit != entry.salesLimit) {
                        add("Límite máx./Nº: ${formatMoney(entry.previousSalesLimit)} → ${formatMoney(entry.salesLimit)}")
                    }
                    if (entry.previousPermittedDrawNames != null && entry.previousPermittedDrawNames != entry.permittedDrawNames) {
                        add("Sorteos: ${entry.previousPermittedDrawNames} → ${entry.permittedDrawNames}")
                    }
                    if (entry.previousCapModeLabel != null && entry.previousCapModeLabel != entry.capModeLabel) {
                        add("Modo tope: ${entry.previousCapModeLabel} → ${entry.capModeLabel}")
                    }
                    if (entry.previousSalesRegimeLabel != null && entry.previousSalesRegimeLabel != entry.salesRegimeLabel) {
                        add("Régimen: ${entry.previousSalesRegimeLabel} → ${entry.salesRegimeLabel}")
                    }
                    if (entry.previousPhysicalPrintEnabled != null && entry.previousPhysicalPrintEnabled != entry.physicalPrintEnabled) {
                        add("Impresión física: ${if (entry.previousPhysicalPrintEnabled) "ON" else "OFF"} → ${if (entry.physicalPrintEnabled) "ON" else "OFF"}")
                    }
                    if (entry.previousIsSuspended != null && entry.previousIsSuspended != entry.isSuspended) {
                        add("Estado: ${if (entry.previousIsSuspended) "SUSPENDIDO" else "ACTIVO"} → ${if (entry.isSuspended) "SUSPENDIDO" else "ACTIVO"}")
                    }
                }
                Surface(
                    color = RiskAmberContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Detalle de Modificación (Antes → Después)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        if (diffs.isEmpty()) {
                            Text(
                                text = "Configuración guardada sin cambios en los valores previos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText
                            )
                        } else {
                            diffs.forEach { diff ->
                                Text(
                                    text = "• $diff",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
