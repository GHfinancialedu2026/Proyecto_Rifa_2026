package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AdminBoothMessageEntity
import com.example.data.local.AdminMessageCategory
import com.example.data.local.AdminPayrollVerificationEntity
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Global priority overlay mounted for Sellers & Rotators so that whenever their assigned
 * Administrator sends a priority message/orientation, it appears immediately on top of
 * any active screen until confirmed as read.
 */
@Composable
fun GlobalSellerAdminPriorityMessageHost(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenMessagesHistory: (() -> Unit)? = null
) {
    val user = uiState.currentUser ?: return
    if (!user.roleEnum.isStandardSeller) return

    val unreadPriority = uiState.sellerUnreadPriorityAdminMessages
    val activeMessage = unreadPriority.firstOrNull() ?: return

    val haptic = LocalHapticFeedback.current
    LaunchedEffect(activeMessage.id) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val dateFormatter = remember(effectiveTimeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply {
            timeZone = effectiveTimeZone
        }
    }

    val catColor = adminMessageCategoryColor(activeMessage.categoryEnum)
    val scheme = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = { /* Priority message requires explicit confirmation */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = scheme.surface,
            border = BorderStroke(2.dp, catColor),
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("seller_admin_priority_message_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // High-contrast Priority Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(catColor)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
                            Icon(
                                imageVector = adminMessageCategoryIcon(activeMessage.categoryEnum),
                                contentDescription = "Mensaje prioritario del administrador",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "PRIORIDAD • ${activeMessage.categoryEnum.labelEs.uppercase()}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (unreadPriority.size > 1) {
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "1 de ${unreadPriority.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "De: ${activeMessage.adminName} (Administrador)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }

                // Scrollable Message Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = activeMessage.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onSurface,
                        modifier = Modifier.testTag("seller_priority_msg_title")
                    )

                    Surface(
                        color = scheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeMessage.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurface,
                            modifier = Modifier
                                .padding(12.dp)
                                .testTag("seller_priority_msg_body")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (activeMessage.targetAllBooths) {
                                "Aviso general de administración"
                            } else {
                                "Dirigido a tu puesto"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = dateFormatter.format(Date(activeMessage.createdAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = scheme.outlineVariant)

                // Action Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onOpenMessagesHistory != null) {
                        OutlinedButton(
                            onClick = {
                                viewModel.acknowledgeAdminBoothMessage(activeMessage.id)
                                onOpenMessagesHistory()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("seller_priority_msg_open_history_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Ver Historial", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    Button(
                        onClick = { viewModel.acknowledgeAdminBoothMessage(activeMessage.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = catColor, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("seller_priority_msg_ack_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Entendido", fontWeight = FontWeight.ExtraBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Seller department "Mensajes" menu (used inside PosSalesScreen's LazyColumn when posSubTab == 13).
 */
fun LazyListScope.sellerAdminMessagesHistoryItems(
    messages: List<AdminBoothMessageEntity>,
    currentUserId: String,
    assignedAdminName: String,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: AdminMessageCategory?,
    onSelectCategory: (AdminMessageCategory?) -> Unit,
    onlyUnread: Boolean,
    onToggleOnlyUnread: (Boolean) -> Unit,
    timeZone: TimeZone,
    onAcknowledgeMessage: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    payrollVerifications: List<AdminPayrollVerificationEntity> = emptyList(),
    onConfirmPayrollVerification: (AdminPayrollVerificationEntity) -> Unit = {},
    onReportPayrollObservation: (AdminPayrollVerificationEntity, String) -> Unit = { _, _ -> }
) {
    val unreadCount = messages.count { !it.isAcknowledgedBy(currentUserId) }
    val filtered = messages.filter { msg ->
        (!onlyUnread || !msg.isAcknowledgedBy(currentUserId)) &&
            (selectedCategory == null || msg.categoryEnum == selectedCategory) &&
            (searchQuery.isBlank() ||
                msg.title.contains(searchQuery, ignoreCase = true) ||
                msg.body.contains(searchQuery, ignoreCase = true) ||
                msg.adminName.contains(searchQuery, ignoreCase = true))
    }

    item(key = "seller_messages_header") {
        SellerMessagesHeaderCard(
            assignedAdminName = assignedAdminName,
            totalCount = messages.size,
            unreadCount = unreadCount,
            onAcknowledgeAll = onAcknowledgeAll
        )
    }

    if (payrollVerifications.isNotEmpty()) {
        sellerPayrollVerificationSectionItems(
            verifications = payrollVerifications,
            timeZone = timeZone,
            onConfirmPayment = onConfirmPayrollVerification,
            onReportObservation = onReportPayrollObservation
        )
    }

    item(key = "seller_messages_filters") {
        SellerMessagesFilterControls(
            searchQuery = searchQuery,
            onSearchChange = onSearchChange,
            selectedCategory = selectedCategory,
            onSelectCategory = onSelectCategory,
            onlyUnread = onlyUnread,
            onToggleOnlyUnread = onToggleOnlyUnread,
            unreadCount = unreadCount
        )
    }

    if (filtered.isEmpty()) {
        item(key = "seller_messages_empty") {
            SellerMessagesEmptyState(hasAnyMessages = messages.isNotEmpty())
        }
    } else {
        items(filtered, key = { it.id }) { msg ->
            SellerMessageHistoryCard(
                message = msg,
                isRead = msg.isAcknowledgedBy(currentUserId),
                timeZone = timeZone,
                onAcknowledge = { onAcknowledgeMessage(msg.id) }
            )
        }
    }
}

/**
 * Standalone Messages History view (used inside RotatorPortalScreen's Gestión -> Mensajes menu).
 */
@Composable
fun SellerMessagesHistoryStandaloneView(
    messages: List<AdminBoothMessageEntity>,
    currentUserId: String,
    assignedAdminName: String,
    timeZone: TimeZone,
    onAcknowledgeMessage: (String) -> Unit,
    onAcknowledgeAll: () -> Unit,
    modifier: Modifier = Modifier,
    payrollVerifications: List<AdminPayrollVerificationEntity> = emptyList(),
    onConfirmPayrollVerification: (AdminPayrollVerificationEntity) -> Unit = {},
    onReportPayrollObservation: (AdminPayrollVerificationEntity, String) -> Unit = { _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<AdminMessageCategory?>(null) }
    var onlyUnread by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("seller_messages_standalone_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        sellerAdminMessagesHistoryItems(
            messages = messages,
            currentUserId = currentUserId,
            assignedAdminName = assignedAdminName,
            searchQuery = searchQuery,
            onSearchChange = { searchQuery = it },
            selectedCategory = selectedCategory,
            onSelectCategory = { selectedCategory = it },
            onlyUnread = onlyUnread,
            onToggleOnlyUnread = { onlyUnread = it },
            timeZone = timeZone,
            onAcknowledgeMessage = onAcknowledgeMessage,
            onAcknowledgeAll = onAcknowledgeAll,
            payrollVerifications = payrollVerifications,
            onConfirmPayrollVerification = onConfirmPayrollVerification,
            onReportPayrollObservation = onReportPayrollObservation
        )
    }
}

@Composable
private fun SellerMessagesHeaderCard(
    assignedAdminName: String,
    totalCount: Int,
    unreadCount: Int,
    onAcknowledgeAll: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.primary,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_messages_header_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.onPrimary.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = "Historial de mensajes y orientaciones",
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mensajes y Orientaciones",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onPrimary
                    )
                    Text(
                        text = if (assignedAdminName.isNotBlank()) {
                            "Admin: $assignedAdminName • $totalCount mensaje(s)"
                        } else {
                            "$totalCount mensaje(s) recibidos"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onPrimary.copy(alpha = 0.88f)
                    )
                }
                if (unreadCount > 0) {
                    Surface(
                        color = RiskRed,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "$unreadCount nuevo(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (unreadCount > 0) {
                FilledTonalButton(
                    onClick = onAcknowledgeAll,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.onPrimary.copy(alpha = 0.18f),
                        contentColor = scheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("seller_msg_mark_all_read_btn")
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Marcar todos como leídos", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SellerMessagesFilterControls(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    selectedCategory: AdminMessageCategory?,
    onSelectCategory: (AdminMessageCategory?) -> Unit,
    onlyUnread: Boolean,
    onToggleOnlyUnread: (Boolean) -> Unit,
    unreadCount: Int
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Buscar orientaciones o mensajes...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = if (searchQuery.isNotBlank()) {
                {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            } else null,
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("seller_msg_search_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !onlyUnread && selectedCategory == null,
                onClick = {
                    onToggleOnlyUnread(false)
                    onSelectCategory(null)
                },
                label = { Text("Todos") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            FilterChip(
                selected = onlyUnread,
                onClick = { onToggleOnlyUnread(!onlyUnread) },
                label = { Text(if (unreadCount > 0) "Sin leer ($unreadCount)" else "Sin leer") },
                modifier = Modifier.heightIn(min = 48.dp)
            )
            AdminMessageCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                    label = { Text(cat.labelEs) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }
    }
}

@Composable
private fun SellerMessagesEmptyState(hasAnyMessages: Boolean) {
    val scheme = MaterialTheme.colorScheme
    OutlinedCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MarkEmailRead,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = if (!hasAnyMessages) {
                    "Sin mensajes del Administrador todavía"
                } else {
                    "No hay mensajes que coincidan con el filtro"
                },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Aquí quedará guardado el historial completo de orientaciones y avisos de tu Administrador.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SellerMessageHistoryCard(
    message: AdminBoothMessageEntity,
    isRead: Boolean,
    timeZone: TimeZone,
    onAcknowledge: () -> Unit
) {
    val dateFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply {
            this.timeZone = timeZone
        }
    }
    val catColor = adminMessageCategoryColor(message.categoryEnum)
    val scheme = MaterialTheme.colorScheme

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (!isRead) catColor.copy(alpha = 0.06f) else scheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_msg_card_${message.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (!isRead) 5.dp else 3.dp)
                    .background(if (!isRead) catColor else catColor.copy(alpha = 0.45f))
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
                                text = message.categoryEnum.labelEs.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = catColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (!isRead && message.isPriority) {
                            Surface(
                                color = RiskRed,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "PRIORIDAD",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (isRead) {
                        Surface(
                            color = RiskGreenContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DoneAll,
                                    contentDescription = "Mensaje leído",
                                    tint = RiskGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "Leído",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = FontWeight.Bold,
                                    color = RiskGreen
                                )
                            }
                        }
                    }
                }

                Text(
                    text = message.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "De: ${message.adminName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = dateFormatter.format(Date(message.createdAt)),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }

                if (!isRead) {
                    Button(
                        onClick = onAcknowledge,
                        colors = ButtonDefaults.buttonColors(containerColor = catColor, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("seller_msg_ack_btn_${message.id}")
                    ) {
                        Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirmar lectura", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
