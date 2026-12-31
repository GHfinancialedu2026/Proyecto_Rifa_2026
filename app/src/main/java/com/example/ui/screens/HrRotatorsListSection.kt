package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CompensationType
import com.example.data.local.UserEntity
import com.example.data.repository.HrRotatorListCardSummary
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.theme.*

fun LazyListScope.hrRotatorsListItems(
    allSummaries: List<HrRotatorListCardSummary>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    compFilter: CompensationType?,
    onCompFilterChange: (CompensationType?) -> Unit,
    onSelectRotator: (UserEntity) -> Unit
) {
    val cleanQuery = searchQuery.trim().lowercase()
    val filtered = allSummaries.filter { item ->
        val matchesComp = compFilter == null || item.rotator.compEnum == compFilter
        val matchesQuery = cleanQuery.isBlank() ||
            item.rotator.fullName.lowercase().contains(cleanQuery) ||
            item.rotator.username.lowercase().contains(cleanQuery) ||
            item.assignedAdminName.lowercase().contains(cleanQuery) ||
            item.rotator.idNumber.lowercase().contains(cleanQuery)
        matchesComp && matchesQuery
    }

    val totalCount = allSummaries.size
    val activeCoverageCount = allSummaries.count { it.pendingAssignmentsCount > 0 }
    val fixedCount = allSummaries.count { it.rotator.compEnum == CompensationType.FIXED }
    val commissionCount = allSummaries.count { it.rotator.compEnum == CompensationType.PERCENTAGE }
    val totalLoanDebt = allSummaries.sumOf { it.totalActiveLoanBalance }
    val totalOverdueLoans = allSummaries.sumOf { it.overdueOrDueTodayLoanAmount }

    item {
        SectionHeader(
            title = "Suplentes y Rotadores (RRHH)",
            subtitle = "Pulsa cualquier rotador para auditar puestos asignados, sorteos vendidos, detalle de pago, cuotas de préstamos y expediente RRHH por rango de fechas"
        )
    }

    // KPI Overview Strip
    item {
        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_rotators_kpi_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HrRotatorMiniKpiBox(
                        label = "Rotadores",
                        value = "$totalCount",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    HrRotatorMiniKpiBox(
                        label = "En Cobertura",
                        value = "$activeCoverageCount",
                        accent = if (activeCoverageCount > 0) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HrRotatorMiniKpiBox(
                        label = "Fijo / Comisión",
                        value = "$fixedCount / $commissionCount",
                        accent = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    HrRotatorMiniKpiBox(
                        label = if (totalOverdueLoans > 0.005) "Préstamos (Venc.)" else "Saldo Préstamos",
                        value = formatMoney(totalLoanDebt),
                        accent = if (totalOverdueLoans > 0.005) RiskRed else BurnishedGold,
                        modifier = Modifier.weight(1f),
                        isMonospace = true
                    )
                }
            }
        }
    }

    // Search + Compensation Filter Bar
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar rotador por nombre, usuario, cédula o admin...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_rotators_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = compFilter == null,
                    onClick = { onCompFilterChange(null) },
                    label = { Text("Todos ($totalCount)") },
                    modifier = Modifier.testTag("hr_rotators_filter_all")
                )
                FilterChip(
                    selected = compFilter == CompensationType.FIXED,
                    onClick = { onCompFilterChange(CompensationType.FIXED) },
                    label = { Text("Pago Fijo ($fixedCount)") },
                    modifier = Modifier.testTag("hr_rotators_filter_fixed")
                )
                FilterChip(
                    selected = compFilter == CompensationType.PERCENTAGE,
                    onClick = { onCompFilterChange(CompensationType.PERCENTAGE) },
                    label = { Text("Comisión % ($commissionCount)") },
                    modifier = Modifier.testTag("hr_rotators_filter_commission")
                )
            }
        }
    }

    if (filtered.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (allSummaries.isEmpty()) {
                            "No hay usuarios Suplentes / Rotadores registrados todavía."
                        } else {
                            "Ningún rotador coincide con el filtro actual."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(filtered, key = { "hr_rot_card_${it.rotator.id}" }) { item ->
            HrRotatorSummaryListCard(
                item = item,
                onClick = { onSelectRotator(item.rotator) }
            )
        }
    }
}

@Composable
private fun HrRotatorMiniKpiBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    isMonospace: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = if (isMonospace) {
                    MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                } else {
                    MaterialTheme.typography.titleMedium
                },
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HrRotatorSummaryListCard(
    item: HrRotatorListCardSummary,
    onClick: () -> Unit
) {
    val rot = item.rotator
    val isCommission = rot.compEnum == CompensationType.PERCENTAGE
    val compAccent = if (isCommission) ImperialTeal else InfoBlue
    val (statusLabel, statusColor) = when {
        rot.isLiquidated -> "Liquidado" to RiskRed
        !rot.isActive -> "Inactivo" to RiskAmber
        else -> "Activo" to RiskGreen
    }
    val initials = rot.fullName
        .trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "RT" }

    ElevatedCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_rotator_card_${rot.id}"),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Avatar + Name + Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(compAccent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = compAccent
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rot.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = statusColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "@${rot.username} • Admin: ${item.assignedAdminName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Ver detalle de ${rot.fullName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Compensation Pill + Active Coverage Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = compAccent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, compAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = item.compensationLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = compAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = item.currentCoverageBoothLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.pendingAssignmentsCount > 0) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (item.pendingAssignmentsCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // 4-Metric Snapshot Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HrRotatorMetricColumn(
                    label = "Pendientes",
                    value = "${item.pendingAssignmentsCount}",
                    color = if (item.pendingAssignmentsCount > 0) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                    alignment = Alignment.Start
                )
                HrRotatorMetricColumn(
                    label = "Finalizados",
                    value = "${item.completedAssignmentsCount}",
                    color = MaterialTheme.colorScheme.onSurface,
                    alignment = Alignment.CenterHorizontally
                )
                HrRotatorMetricColumn(
                    label = "Sorteos",
                    value = "${item.totalDrawsSold}",
                    color = ImperialTeal,
                    alignment = Alignment.CenterHorizontally
                )
                HrRotatorMetricColumn(
                    label = "Generado",
                    value = formatMoney(item.totalGeneratedPay),
                    color = RiskGreen,
                    alignment = Alignment.End,
                    isMono = true
                )
            }

            // Active Loan Indicator (if any)
            if (item.activeLoansCount > 0) {
                val hasDue = item.overdueOrDueTodayLoanAmount > 0.005
                val loanTone = if (hasDue) RiskRed else BurnishedGold
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = loanTone.copy(alpha = 0.11f),
                    border = BorderStroke(1.dp, loanTone.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (hasDue) Icons.Default.Warning else Icons.Default.RequestQuote,
                                contentDescription = null,
                                tint = loanTone,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (hasDue) {
                                    "${item.activeLoansCount} préstamo(s) • Cuota vencida/hoy: ${formatMoney(item.overdueOrDueTodayLoanAmount)}"
                                } else {
                                    "${item.activeLoansCount} préstamo(s) activo(s)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = loanTone,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatMoney(item.totalActiveLoanBalance),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = loanTone
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HrRotatorMetricColumn(
    label: String,
    value: String,
    color: Color,
    alignment: Alignment.Horizontal,
    isMono: Boolean = false
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (isMono) {
                MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily)
            } else {
                MaterialTheme.typography.titleSmall
            },
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}
