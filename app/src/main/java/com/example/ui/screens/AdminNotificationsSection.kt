package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AdminDrawModificationNotificationEntity
import com.example.data.local.UserEntity
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotificationReadFilter(val label: String) {
    ALL("Todas"),
    UNREAD("Sin leer"),
    READ("Leídas")
}

/**
 * Panel de Notificaciones para el departamento de Administradores:
 * Muestra cada aviso generado automáticamente cuando el Dueño modifica el número ganador de un sorteo
 * en una fecha específica, detallando:
 * - Fecha y sorteo modificado (más cambio de número ganador)
 * - Cantidad de sorteos correspondientes al administrador que SÍ se modificaron (estado Pendiente de Cobro)
 * - Cantidad de sorteos correspondientes al administrador que NO se modificaron (estado diferente a Pendiente de Cobro)
 */
fun LazyListScope.adminDrawNotificationsItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    admin: UserEntity
) {
    item(key = "admin_notifications_panel_root") {
        AdminDrawNotificationsContent(
            uiState = uiState,
            viewModel = viewModel,
            admin = admin
        )
    }
}

@Composable
private fun AdminDrawNotificationsContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    admin: UserEntity
) {
    val allNotifications = uiState.scopedAdminDrawNotifications
    val securityAndConnectivityAlerts = uiState.activeAdminSecurityAndConnectivityAlerts
    val unreadCount = allNotifications.count { !it.isRead }
    val totalModifiedDraws = remember(allNotifications) { allNotifications.sumOf { it.modifiedCount } }
    val totalSkippedDraws = remember(allNotifications) { allNotifications.sumOf { it.skippedNonPendingCount } }

    var readFilter by remember(admin.id) { mutableStateOf(NotificationReadFilter.ALL) }
    var searchQuery by remember(admin.id) { mutableStateOf("") }

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val dateTimeFormatter = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    val filteredNotifications = remember(allNotifications, readFilter, searchQuery) {
        allNotifications.filter { notif ->
            val matchesRead = when (readFilter) {
                NotificationReadFilter.ALL -> true
                NotificationReadFilter.UNREAD -> !notif.isRead
                NotificationReadFilter.READ -> notif.isRead
            }
            val q = searchQuery.trim()
            val matchesQuery = q.isBlank() ||
                notif.drawName.contains(q, ignoreCase = true) ||
                notif.drawDateKey.contains(q, ignoreCase = true) ||
                notif.dailyIdentifier.contains(q, ignoreCase = true) ||
                notif.newWinningNumber.contains(q, ignoreCase = true) ||
                notif.modifiedByOwnerName.contains(q, ignoreCase = true)
            matchesRead && matchesQuery
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (securityAndConnectivityAlerts.isNotEmpty()) {
            val tamperCount = securityAndConnectivityAlerts.count { it.category == "CLOCK_TIMEZONE_TAMPER" }
            val offlineCount = securityAndConnectivityAlerts.count { it.category == "NO_INTERNET_ACTIVE_USER" }
            val sectionTitle = when {
                tamperCount > 0 && offlineCount > 0 ->
                    "Alertas de Seguridad, Reloj y Conexión (${securityAndConnectivityAlerts.size})"
                tamperCount > 0 ->
                    "Alertas de Alteración de Hora / Zona Horaria ($tamperCount)"
                else ->
                    "Usuarios Activos Sin Internet ($offlineCount)"
            }
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(containerColor = RiskRedContainer.copy(alpha = 0.55f)),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_connectivity_alerts_section")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (tamperCount > 0) Icons.Default.GppMaybe else Icons.Default.WifiOff,
                            contentDescription = "Alertas de seguridad y conexión",
                            tint = RiskRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sectionTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                            Text(
                                text = "Registrado automáticamente en la Bitácora de Auditoría (Admin, Gerencia y Dueño)",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.78f)
                            )
                        }
                    }

                    securityAndConnectivityAlerts.forEach { alert ->
                        val isClockTamper = alert.category == "CLOCK_TIMEZONE_TAMPER"
                        val pillBg = if (isClockTamper) RestrictedPurple else RiskRed
                        val pillIcon = if (isClockTamper) Icons.Default.GppMaybe else Icons.Default.WifiOff
                        val pillLabel = if (isClockTamper) "ALTERACIÓN HORA / ZONA" else "SIN INTERNET"
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, pillBg.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_connectivity_alert_${alert.id.take(8)}")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = pillBg, shape = RoundedCornerShape(6.dp)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = pillIcon,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = pillLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                    Text(
                                        text = dateTimeFormatter.format(Date(alert.createdAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = alert.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    FilledTonalButton(
                                        onClick = { viewModel.resolveFraudAlert(alert) },
                                        modifier = Modifier
                                            .heightIn(min = 40.dp)
                                            .testTag("admin_ack_connectivity_alert_${alert.id.take(8)}")
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Marcar revisada")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        SectionHeader(
            title = "Notificaciones de Sorteos",
            subtitle = "Avisos automáticos cuando el Dueño modifica el número ganador de un sorteo",
            action = if (unreadCount > 0) {
                {
                    FilledTonalButton(
                        onClick = { viewModel.markAllAdminDrawNotificationsRead() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_mark_all_notifications_read_btn")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Marcar leídas", maxLines = 1)
                    }
                }
            } else {
                null
            }
        )

        // KPI Summary Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatMetricCard(
                title = "Avisos Sin Leer",
                value = "$unreadCount",
                subtitle = "${allNotifications.size} total(es)",
                icon = Icons.Default.NotificationsActive,
                accentColor = if (unreadCount > 0) RiskAmber else ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Sorteos Modificados",
                value = "$totalModifiedDraws",
                subtitle = "Pendientes de cobro",
                icon = Icons.Default.CheckCircle,
                accentColor = RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }

        // Non-modified summary bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.LockClock,
                        contentDescription = null,
                        tint = RiskAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Sorteos omitidos (estado diferente a Pendiente de Cobro)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskAmberContainer
                ) {
                    Text(
                        text = "$totalSkippedDraws",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = RiskAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Search & Filter Card
        ElevatedCard(
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar por sorteo, fecha o número") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_notifications_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotificationReadFilter.entries.forEach { filter ->
                        item(key = filter.name) {
                            val chipCount = when (filter) {
                                NotificationReadFilter.ALL -> allNotifications.size
                                NotificationReadFilter.UNREAD -> unreadCount
                                NotificationReadFilter.READ -> allNotifications.size - unreadCount
                            }
                            FilterChip(
                                selected = readFilter == filter,
                                onClick = { readFilter = filter },
                                label = { Text("${filter.label} ($chipCount)") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_notif_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        if (filteredNotifications.isEmpty()) {
            ElevatedCard(
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsNone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (allNotifications.isEmpty()) {
                            "Sin notificaciones de modificaciones"
                        } else {
                            "No hay notificaciones que coincidan con el filtro"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Cuando el Dueño modifique el número ganador de un sorteo en una fecha específica, recibirá aquí el detalle de los sorteos modificados (Pendiente de Cobro) y los omitidos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            filteredNotifications.forEach { notification ->
                AdminDrawNotificationCard(
                    notification = notification,
                    formattedDrawDate = dateFormatter.format(Date(notification.drawDateMillis)),
                    formattedNotifiedAt = dateTimeFormatter.format(Date(notification.createdAt)),
                    onMarkRead = { viewModel.markAdminDrawNotificationRead(notification.id) }
                )
            }
        }
    }
}

@Composable
private fun AdminDrawNotificationCard(
    notification: AdminDrawModificationNotificationEntity,
    formattedDrawDate: String,
    formattedNotifiedAt: String,
    onMarkRead: () -> Unit
) {
    val isUnread = !notification.isRead
    val accentColor = Color(notification.drawColorHex)

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isUnread) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_notification_card_${notification.id}")
    ) {
        Surface(
            color = Color.Transparent,
            border = if (isUnread) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header: Draw Name + Status Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Column {
                            Text(
                                text = "Sorteo Modificado: ${notification.drawName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Fecha del sorteo: $formattedDrawDate (${notification.drawDateKey})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isUnread) RiskAmberContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (isUnread) "NUEVO" else "LEÍDA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isUnread) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Winning number transition + Owner attribution
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Modificado por Dueño: ${notification.modifiedByOwnerName}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("Aviso: $formattedNotifiedAt")
                                    if (notification.dailyIdentifier.isNotBlank()) {
                                        append(" • ${notification.dailyIdentifier}")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            val transitionLabel = if (!notification.previousWinningNumber.isNullOrBlank()) {
                                "#${notification.previousWinningNumber} → #${notification.newWinningNumber}"
                            } else {
                                "Ganador #${notification.newWinningNumber}"
                            }
                            Text(
                                text = transitionLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                // Two mandatory counters: Modified (Pending) vs Not Modified (Non-Pending)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = RiskGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Modificados",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskGreen
                                )
                            }
                            Text(
                                text = "${notification.modifiedCount}",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = RiskGreen
                            )
                            Text(
                                text = "En estado Pendiente de Cobro",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.75f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = null,
                                    tint = RiskAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "No Modificados",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskAmber
                                )
                            }
                            Text(
                                text = "${notification.skippedNonPendingCount}",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = RiskAmber
                            )
                            Text(
                                text = "Estado distinto a Pendiente de Cobro",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (isUnread) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        FilledTonalButton(
                            onClick = onMarkRead,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("mark_notification_read_${notification.id}")
                        ) {
                            Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Marcar como leída")
                        }
                    }
                }
            }
        }
    }
}
