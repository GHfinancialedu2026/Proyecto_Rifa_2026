package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BoothEntity
import com.example.data.local.PromotionEntity
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.sellerPromotionsItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    timeZone: TimeZone
) {
    item {
        SellerPromotionsContent(
            uiState = uiState,
            viewModel = viewModel,
            myBooth = myBooth,
            timeZone = timeZone
        )
    }
}

@Composable
private fun SellerPromotionsContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    timeZone: TimeZone
) {
    val boothPromotions = remember(uiState.scopedPromotions, myBooth?.id) {
        if (myBooth == null) {
            emptyList()
        } else {
            uiState.scopedPromotions
                .filter { it.targetBoothId == myBooth.id }
                .sortedWith(
                    compareByDescending<PromotionEntity> { it.isActive }
                        .thenByDescending { it.createdAt }
                )
        }
    }

    val activeCount = remember(boothPromotions) { boothPromotions.count { it.isActive } }
    val printingCount = remember(boothPromotions) {
        boothPromotions.count { it.isActive && it.sellerPrintEnabled }
    }
    val dateFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_promotions_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Promociones del Puesto",
            subtitle = if (myBooth != null) {
                "${myBooth.name} (${myBooth.displayBoothCode}) • Detalle de promociones asignadas"
            } else {
                "Sin puesto asignado para consultar promociones"
            }
        )

        if (myBooth == null) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalOffer,
                        contentDescription = null,
                        tint = RiskAmber,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Tu usuario aún no tiene un puesto asignado. Cuando tu Administrador te asigne un puesto, aquí verás el detalle de todas las promociones asignadas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return
        }

        // Summary Card
        SystemTitledPanel(
            title = "Resumen de Promociones",
            icon = Icons.Default.LocalOffer,
            headerColor = MaterialTheme.colorScheme.primary,
            shape = MaterialTheme.shapes.large,
            bodyPadding = PaddingValues(14.dp),
            bodySpacing = 10.dp,
            headerTrailing = { onHdr ->
                Surface(
                    color = onHdr.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, onHdr.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = myBooth.displayBoothCode,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = onHdr,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            },
            modifier = Modifier.testTag("seller_promotions_summary_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PromoSummaryMetricBox(
                    label = "Asignadas",
                    value = "${boothPromotions.size}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                PromoSummaryMetricBox(
                    label = "Activas",
                    value = "$activeCount",
                    valueColor = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
                PromoSummaryMetricBox(
                    label = "En Boleto",
                    value = "$printingCount",
                    valueColor = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (boothPromotions.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_promotions_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalOffer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Sin promociones asignadas a tu puesto",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Cuando Administración o Gerencia asigne promociones para ${myBooth.name}, aparecerán aquí con su detalle completo y control de impresión en boletos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            boothPromotions.forEach { promo ->
                val assignedDateLabel = remember(promo.createdAt, timeZone.id) {
                    dateFormatter.format(Date(promo.createdAt))
                }
                SellerPromotionDetailCard(
                    promo = promo,
                    booth = myBooth,
                    assignedDateLabel = assignedDateLabel,
                    onTogglePrint = { enabled ->
                        viewModel.togglePromotionSellerPrint(promo, enabled)
                    }
                )
            }
        }
    }
}

@Composable
private fun PromoSummaryMetricBox(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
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
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = valueColor,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SellerPromotionDetailCard(
    promo: PromotionEntity,
    booth: BoothEntity,
    assignedDateLabel: String,
    onTogglePrint: (Boolean) -> Unit
) {
    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_promo_card_${promo.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Icon + Title + Active/Inactive status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (promo.isActive) BurnishedGoldContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.LocalOffer,
                                contentDescription = null,
                                tint = if (promo.isActive) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Text(
                        text = promo.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (promo.isActive) RiskGreenContainer else RiskRedContainer,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (promo.isActive) RiskGreen else RiskRed)
                ) {
                    Text(
                        text = if (promo.isActive) "Activa" else "Inactiva",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (promo.isActive) RiskGreen else RiskRed,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Full Promotion Description / Terms Detail
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Detalle de la Promoción",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ImperialTeal
                    )
                    Text(
                        text = promo.description.ifBlank { "Sin descripción adicional registrada." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    PromoDetailRow("Puesto asignado:", "${booth.name} (${booth.displayBoothCode})")
                    PromoDetailRow("Fecha de asignación:", assignedDateLabel)
                    PromoDetailRow(
                        label = "Impresión en boleto:",
                        value = when {
                            !promo.isActive -> "No disponible (inactiva)"
                            promo.sellerPrintEnabled -> "Activada"
                            else -> "Desactivada"
                        },
                        valueColor = when {
                            !promo.isActive -> MaterialTheme.colorScheme.onSurfaceVariant
                            promo.sellerPrintEnabled -> RiskGreen
                            else -> RiskAmber
                        }
                    )
                }
            }

            // Print Toggle Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Imprimir promoción en boletos",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (promo.isActive) {
                            "Muestra esta promoción en el pie de tus boletos emitidos"
                        } else {
                            "Esta promoción se encuentra desactivada por administración"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = promo.isActive && promo.sellerPrintEnabled,
                    onCheckedChange = onTogglePrint,
                    enabled = promo.isActive,
                    modifier = Modifier.testTag("promo_print_toggle_${promo.id}")
                )
            }
        }
    }
}

@Composable
private fun PromoDetailRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
