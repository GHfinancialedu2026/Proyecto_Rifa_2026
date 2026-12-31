package com.example.data.repository

import com.example.data.local.ReclaimedPendingPrizeEntity
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.local.ReclaimedPrizeReturnInvoiceEntity
import com.example.data.local.ReclaimedPrizeReturnInvoiceStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class ReclaimedPrizeMovementType(val labelEs: String, val badgeEs: String) {
    REQUERIMIENTO("Requerimiento al Vendedor", "REQUERIDO"),
    DEVOLUCION_PENDIENTE("Factura Devolución (Por Confirmar)", "DEV. PENDIENTE"),
    DEVOLUCION_CONFIRMADA("Factura Devolución (Confirmada)", "DEV. CONFIRMADA"),
    DEVOLUCION_ANULADA("Factura Devolución (Anulada)", "DEV. ANULADA")
}

enum class ReclaimedMovementReportFilter(val labelEs: String) {
    ALL("Todos"),
    REQUERIMIENTOS("Requerimientos"),
    DEVOLUCIONES("Devoluciones"),
    PENDIENTES_CONFIRMAR("Por Confirmar"),
    CONFIRMADAS("Confirmadas")
}

data class ReclaimedPrizeMovementRow(
    val id: String,
    val type: ReclaimedPrizeMovementType,
    val documentFolio: String,
    val linkedOriginFolio: String,
    val timestampMillis: Long,
    val confirmedAtMillis: Long? = null,
    val boothName: String,
    val boothCode: String,
    val sellerName: String,
    val adminName: String,
    val shortFolio: String,
    val winningNumber: String,
    val drawName: String,
    val drawDateDisplay: String,
    val amount: Double,
    val statusLabel: String,
    val detailNote: String,
    val returnInvoice: ReclaimedPrizeReturnInvoiceEntity? = null,
    val reclaimedPrize: ReclaimedPendingPrizeEntity? = null
)

data class ReclaimedPrizeMovementSummary(
    val totalReclaimedCount: Int,
    val totalReclaimedAmount: Double,
    val heldByAdminCount: Int,
    val heldByAdminAmount: Double,
    val deliveredToCajaCount: Int,
    val deliveredToCajaAmount: Double,
    val pendingReturnInvoicesCount: Int,
    val pendingReturnInvoicesAmount: Double,
    val confirmedReturnInvoicesCount: Int,
    val confirmedReturnInvoicesAmount: Double,
    val cancelledReturnInvoicesCount: Int,
    val cancelledReturnInvoicesAmount: Double
)

data class ReclaimedPrizeMovementReportSnapshot(
    val summary: ReclaimedPrizeMovementSummary,
    val allRows: List<ReclaimedPrizeMovementRow>,
    val filteredRows: List<ReclaimedPrizeMovementRow>
)

/**
 * Pure deterministic engine for building and printing the
 * "Reporte de Facturas de Movimiento: Premios Requeridos – Devolución"
 * as well as individual independent prize return invoice receipts.
 */
object ReclaimedPrizeMovementReportEngine {

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun buildMovementReport(
        reclaimedPrizes: List<ReclaimedPendingPrizeEntity>,
        returnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>,
        filter: ReclaimedMovementReportFilter = ReclaimedMovementReportFilter.ALL,
        searchQuery: String = ""
    ): ReclaimedPrizeMovementReportSnapshot {
        val heldByAdmin = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC
        }
        val deliveredToCaja = reclaimedPrizes.filter {
            it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
        }
        val pendingReturns = returnInvoices.filter { it.isPendingSellerConfirm }
        val confirmedReturns = returnInvoices.filter { it.isConfirmedBySeller }
        val cancelledReturns = returnInvoices.filter { it.isCancelled }

        val summary = ReclaimedPrizeMovementSummary(
            totalReclaimedCount = reclaimedPrizes.size,
            totalReclaimedAmount = roundMoney(reclaimedPrizes.sumOf { it.prizeAmount }),
            heldByAdminCount = heldByAdmin.size,
            heldByAdminAmount = roundMoney(heldByAdmin.sumOf { it.prizeAmount }),
            deliveredToCajaCount = deliveredToCaja.size,
            deliveredToCajaAmount = roundMoney(deliveredToCaja.sumOf { it.prizeAmount }),
            pendingReturnInvoicesCount = pendingReturns.size,
            pendingReturnInvoicesAmount = roundMoney(pendingReturns.sumOf { it.prizeAmount }),
            confirmedReturnInvoicesCount = confirmedReturns.size,
            confirmedReturnInvoicesAmount = roundMoney(confirmedReturns.sumOf { it.prizeAmount }),
            cancelledReturnInvoicesCount = cancelledReturns.size,
            cancelledReturnInvoicesAmount = roundMoney(cancelledReturns.sumOf { it.prizeAmount })
        )

        val rows = buildList {
            reclaimedPrizes.forEach { prize ->
                add(
                    ReclaimedPrizeMovementRow(
                        id = "req_${prize.id}",
                        type = ReclaimedPrizeMovementType.REQUERIMIENTO,
                        documentFolio = prize.sourceInvoiceFolio,
                        linkedOriginFolio = prize.shortFolio,
                        timestampMillis = prize.createdAt,
                        confirmedAtMillis = prize.returnedToSellerAt,
                        boothName = prize.boothName,
                        boothCode = prize.boothCode,
                        sellerName = prize.sellerName,
                        adminName = prize.adminName,
                        shortFolio = prize.shortFolio,
                        winningNumber = prize.winningNumber,
                        drawName = prize.drawName,
                        drawDateDisplay = prize.drawDateDisplay,
                        amount = prize.prizeAmount,
                        statusLabel = prize.statusEnum.labelEs,
                        detailNote = "Requerido en factura ${prize.sourceInvoiceFolio} • Estado actual: ${prize.statusEnum.labelEs}",
                        reclaimedPrize = prize
                    )
                )
            }
            returnInvoices.forEach { ret ->
                val moveType = when (ret.statusEnum) {
                    ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM -> ReclaimedPrizeMovementType.DEVOLUCION_PENDIENTE
                    ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER -> ReclaimedPrizeMovementType.DEVOLUCION_CONFIRMADA
                    ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN -> ReclaimedPrizeMovementType.DEVOLUCION_ANULADA
                }
                val noteText = buildString {
                    append(ret.reasonNote.ifBlank { "Devolución de premio requerido al vendedor" })
                    if (ret.isConfirmedBySeller && ret.sellerConfirmationNote.isNotBlank()) {
                        append(" | Conf. vendedor: ${ret.sellerConfirmationNote}")
                    }
                    if (ret.isCancelled && ret.cancellationReason.isNotBlank()) {
                        append(" | Anulación: ${ret.cancellationReason}")
                    }
                }
                add(
                    ReclaimedPrizeMovementRow(
                        id = "ret_${ret.id}",
                        type = moveType,
                        documentFolio = ret.returnInvoiceFolio,
                        linkedOriginFolio = ret.sourceCollectionInvoiceFolio,
                        timestampMillis = ret.createdAt,
                        confirmedAtMillis = ret.sellerConfirmedAt ?: ret.cancelledAt,
                        boothName = ret.boothName,
                        boothCode = ret.boothCode,
                        sellerName = ret.sellerName,
                        adminName = ret.adminName,
                        shortFolio = ret.shortFolio,
                        winningNumber = ret.winningNumber,
                        drawName = ret.drawName,
                        drawDateDisplay = ret.drawDateDisplay,
                        amount = ret.prizeAmount,
                        statusLabel = ret.statusEnum.labelEs,
                        detailNote = noteText,
                        returnInvoice = ret
                    )
                )
            }
        }.sortedByDescending { it.timestampMillis }

        val q = searchQuery.trim().lowercase()
        val filtered = rows.filter { row ->
            val filterMatch = when (filter) {
                ReclaimedMovementReportFilter.ALL -> true
                ReclaimedMovementReportFilter.REQUERIMIENTOS -> row.type == ReclaimedPrizeMovementType.REQUERIMIENTO
                ReclaimedMovementReportFilter.DEVOLUCIONES -> row.type != ReclaimedPrizeMovementType.REQUERIMIENTO
                ReclaimedMovementReportFilter.PENDIENTES_CONFIRMAR -> row.type == ReclaimedPrizeMovementType.DEVOLUCION_PENDIENTE
                ReclaimedMovementReportFilter.CONFIRMADAS -> row.type == ReclaimedPrizeMovementType.DEVOLUCION_CONFIRMADA
            }
            val queryMatch = q.isBlank() ||
                row.documentFolio.lowercase().contains(q) ||
                row.linkedOriginFolio.lowercase().contains(q) ||
                row.shortFolio.lowercase().contains(q) ||
                row.winningNumber.lowercase().contains(q) ||
                row.boothName.lowercase().contains(q) ||
                row.sellerName.lowercase().contains(q) ||
                row.drawName.lowercase().contains(q) ||
                row.statusLabel.lowercase().contains(q)
            filterMatch && queryMatch
        }

        return ReclaimedPrizeMovementReportSnapshot(
            summary = summary,
            allRows = rows,
            filteredRows = filtered
        )
    }

    fun buildReturnInvoicePrintableLines(
        invoice: ReclaimedPrizeReturnInvoiceEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
        return buildList {
            add("========================================")
            add("FACTURA DE DEVOLUCION DE PREMIO")
            add("Folio Devolucion : ${invoice.returnInvoiceFolio}")
            add("Estado           : ${invoice.statusEnum.labelEs}")
            add("Fecha Emision    : ${fmt.format(Date(invoice.createdAt))}")
            add("----------------------------------------")
            add("Puesto           : ${invoice.boothName}${if (invoice.boothCode.isNotBlank()) " (${invoice.boothCode})" else ""}")
            add("Vendedor         : ${invoice.sellerName}")
            add("Administrador    : ${invoice.adminName}")
            add("Factura Origen   : ${invoice.sourceCollectionInvoiceFolio}")
            add("----------------------------------------")
            add("DETALLE DEL PREMIO REVERTIDO")
            add("Boleto Folio     : ${invoice.shortFolio}")
            add("Numero Ganador   : #${invoice.winningNumber}")
            add("Sorteo           : ${invoice.drawName}")
            add("Fecha Sorteo     : ${invoice.drawDateDisplay}")
            add("Monto Devuelto   : ${formatNetCordobas(invoice.prizeAmount)}")
            add("----------------------------------------")
            add("Motivo / Detalle : ${invoice.reasonNote.ifBlank { "Devolución al vendedor" }}")
            if (invoice.isConfirmedBySeller && invoice.sellerConfirmedAt != null) {
                add("Confirmado Por   : ${invoice.sellerConfirmedByName}")
                add("Fecha Confirmac. : ${fmt.format(Date(invoice.sellerConfirmedAt))}")
                if (invoice.sellerConfirmationNote.isNotBlank()) {
                    add("Nota Vendedor    : ${invoice.sellerConfirmationNote}")
                }
            } else if (invoice.isPendingSellerConfirm) {
                add("Confirmacion     : PENDIENTE CONFIRMACION DEL VENDEDOR")
            } else if (invoice.isCancelled && invoice.cancelledAt != null) {
                add("Anulada Por      : ${invoice.cancelledByName}")
                add("Fecha Anulacion  : ${fmt.format(Date(invoice.cancelledAt))}")
                add("Motivo Anulacion : ${invoice.cancellationReason}")
            }
            add("========================================")
        }
    }

    fun buildMovementReportPrintableLines(
        snapshot: ReclaimedPrizeMovementReportSnapshot,
        periodLabel: String,
        adminName: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
        val s = snapshot.summary
        return buildList {
            add("========================================")
            add("REPORTE MOVIMIENTOS PREMIOS REQUERIDOS")
            add("Y FACTURAS DE DEVOLUCION")
            add("Periodo  : $periodLabel")
            add("Emitido  : $adminName")
            add("----------------------------------------")
            add("RESUMEN DEL PERIODO")
            add("Total Requeridos   : ${s.totalReclaimedCount} | ${formatNetCordobas(s.totalReclaimedAmount)}")
            add("En Manos Admin     : ${s.heldByAdminCount} | ${formatNetCordobas(s.heldByAdminAmount)}")
            add("Entregados a Caja  : ${s.deliveredToCajaCount} | ${formatNetCordobas(s.deliveredToCajaAmount)}")
            add("Dev. Por Confirmar : ${s.pendingReturnInvoicesCount} | ${formatNetCordobas(s.pendingReturnInvoicesAmount)}")
            add("Dev. Confirmadas   : ${s.confirmedReturnInvoicesCount} | ${formatNetCordobas(s.confirmedReturnInvoicesAmount)}")
            if (s.cancelledReturnInvoicesCount > 0) {
                add("Dev. Anuladas      : ${s.cancelledReturnInvoicesCount} | ${formatNetCordobas(s.cancelledReturnInvoicesAmount)}")
            }
            add("----------------------------------------")
            add("DETALLE DE FACTURAS (${snapshot.filteredRows.size})")
            if (snapshot.filteredRows.isEmpty()) {
                add("Sin movimientos en el periodo/filtro.")
            } else {
                snapshot.filteredRows.forEachIndexed { idx, row ->
                    add("${idx + 1}. [${row.type.badgeEs}] ${row.documentFolio}")
                    add("   Fecha: ${fmt.format(Date(row.timestampMillis))} | Monto: ${formatNetCordobas(row.amount)}")
                    add("   Boleto: ${row.shortFolio} (#${row.winningNumber}) • ${row.drawName} (${row.drawDateDisplay})")
                    add("   Puesto: ${row.boothName} • Vend.: ${row.sellerName}")
                    add("   Estado: ${row.statusLabel}")
                    if (row.type != ReclaimedPrizeMovementType.REQUERIMIENTO && row.linkedOriginFolio.isNotBlank()) {
                        add("   Fact. Origen: ${row.linkedOriginFolio}")
                    }
                }
            }
            add("========================================")
        }
    }
}
