package com.example.ui.screens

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DrawChangeHistoryEntity
import com.example.data.local.UserRole
import com.example.ui.components.formatMoney
import com.example.ui.components.formatTimestampEs
import com.example.ui.theme.*

/**
 * Full-detail modal log of every Draw creation ("CREADO") and modification ("MODIFICADO"),
 * accessible directly from the Add/Edit Draw dialog and the Draws management header.
 */
@Composable
fun DrawChangeHistoryDialog(
    entries: List<DrawChangeHistoryEntity>,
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
                    entry.drawName.contains(q, ignoreCase = true) ||
                    (entry.previousDrawName?.contains(q, ignoreCase = true) == true) ||
                    entry.actorName.contains(q, ignoreCase = true) ||
                    entry.cutoffTime.contains(q, ignoreCase = true) ||
                    entry.actionType.contains(q, ignoreCase = true))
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
                .testTag("draw_change_history_dialog"),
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
                                    imageVector = Icons.Default.History,
                                    contentDescription = "Registro de sorteos",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Registro de Sorteos",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Historial completo de creaciones y modificaciones (${entries.size})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_draw_change_history_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar registro de sorteos"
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
                        modifier = Modifier.testTag("draw_history_filter_all")
                    )
                    FilterChip(
                        selected = actionFilter == "CREADO",
                        onClick = { actionFilter = "CREADO" },
                        label = { Text("Creados ($createdCount)") },
                        modifier = Modifier.testTag("draw_history_filter_created")
                    )
                    FilterChip(
                        selected = actionFilter == "MODIFICADO",
                        onClick = { actionFilter = "MODIFICADO" },
                        label = { Text("Modificados ($modifiedCount)") },
                        modifier = Modifier.testTag("draw_history_filter_modified")
                    )
                }

                // Search input
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar por sorteo, hora o usuario") },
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
                        .testTag("draw_history_search_input")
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
                                    "Aún no existen registros de sorteos creados o modificados."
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
                            .testTag("draw_history_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            DrawChangeHistoryCard(entry = entry)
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
                            .testTag("draw_history_done_btn")
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawChangeHistoryCard(entry: DrawChangeHistoryEntity) {
    val isModified = entry.actionType == "MODIFICADO"
    val badgeBg = if (isModified) RiskAmberContainer else RiskGreenContainer
    val badgeFg = if (isModified) DeepInkText else RiskGreen
    val badgeLabel = if (isModified) "MODIFICADO" else "CREADO"
    val roleLabel = UserRole.entries.firstOrNull { it.name == entry.actorRole }?.labelEs ?: entry.actorRole

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draw_history_card_${entry.id}"),
        border = BorderStroke(
            1.dp,
            if (isModified) BurnishedGold.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Color swatch + Name + Action badge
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
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(entry.colorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isModified) Icons.Default.Edit else Icons.Default.Add,
                            contentDescription = badgeLabel,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = entry.drawName,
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

            // Full configuration snapshot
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
                        text = if (isModified) "Información Completa Actualizada" else "Información Completa del Sorteo",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• Nombre: ${entry.drawName}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Hora de cierre: ${entry.cutoffTime}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Premio equivalente: ${entry.payoutMultiplier.toInt()}x",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "• Pérdida máxima por número: ${formatMoney(entry.maxTotalRiskCap)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (entry.maxRestrictedPerBuyer > 0.0) {
                        Text(
                            text = "• Tope restringido por comprador: ${formatMoney(entry.maxRestrictedPerBuyer)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "• Color asignado:",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(entry.colorHex))
                        )
                        Text(
                            text = "#${(entry.colorHex and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Change summary for MODIFICADO records
            if (isModified) {
                val diffs = buildList {
                    if (entry.previousDrawName != null && entry.previousDrawName != entry.drawName) {
                        add("Nombre: '${entry.previousDrawName}' → '${entry.drawName}'")
                    }
                    if (entry.previousCutoffTime != null && entry.previousCutoffTime != entry.cutoffTime) {
                        add("Hora de cierre: ${entry.previousCutoffTime} → ${entry.cutoffTime}")
                    }
                    if (entry.previousPayoutMultiplier != null && entry.previousPayoutMultiplier != entry.payoutMultiplier) {
                        add("Premio equivalente: ${entry.previousPayoutMultiplier.toInt()}x → ${entry.payoutMultiplier.toInt()}x")
                    }
                    if (entry.previousMaxTotalRiskCap != null && entry.previousMaxTotalRiskCap != entry.maxTotalRiskCap) {
                        add("Pérdida máx./Nº: ${formatMoney(entry.previousMaxTotalRiskCap)} → ${formatMoney(entry.maxTotalRiskCap)}")
                    }
                    if (entry.previousMaxRestrictedPerBuyer != null && entry.previousMaxRestrictedPerBuyer != entry.maxRestrictedPerBuyer) {
                        add("Tope restringido: ${formatMoney(entry.previousMaxRestrictedPerBuyer)} → ${formatMoney(entry.maxRestrictedPerBuyer)}")
                    }
                    if (entry.previousColorHex != null && entry.previousColorHex != entry.colorHex) {
                        val prevHex = "#${(entry.previousColorHex and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')}"
                        val newHex = "#${(entry.colorHex and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')}"
                        add("Color: $prevHex → $newHex")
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
                                text = "Guardado sin cambios en los valores previos.",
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
