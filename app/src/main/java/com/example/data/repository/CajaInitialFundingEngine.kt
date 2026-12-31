package com.example.data.repository

import com.example.data.local.CajaInitialFundingInvoiceEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

object CajaInitialFundingEngine {

    fun roundMoney(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun generateInvoiceFolio(serverNowMillis: Long, timeZone: TimeZone): String {
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { this.timeZone = timeZone }
        val suffix = ((serverNowMillis / 100L) % 10_000L).toString().padStart(4, '0')
        return "FCI-${dayFmt.format(Date(serverNowMillis))}-$suffix"
    }

    fun generateReceiptFolio(serverNowMillis: Long, timeZone: TimeZone): String {
        val dayFmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply { this.timeZone = timeZone }
        val suffix = (((serverNowMillis / 100L) + 37L) % 10_000L).toString().padStart(4, '0')
        return "RCI-${dayFmt.format(Date(serverNowMillis))}-$suffix"
    }

    fun buildInvoiceReportLines(
        invoice: CajaInitialFundingInvoiceEntity,
        timeZone: TimeZone
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val lines = mutableListOf<String>()
        lines += "FACTURA FONDEO CAJA INICIAL"
        lines += "Folio Factura: ${invoice.invoiceFolio}"
        if (invoice.receiptFolio.isNotBlank()) {
            lines += "Folio Recibido: ${invoice.receiptFolio}"
        }
        lines += "Estado: ${invoice.statusEnum.labelEs}"
        lines += "Fecha Operativa: ${invoice.fundingDateKey}"
        lines += "Emitida: ${dtFmt.format(Date(invoice.createdAt))}"
        lines += "--------------------------------"
        lines += "Gerente que entrega: ${invoice.managerName}"
        lines += "Emitida por: ${invoice.createdByName}"
        lines += "Concepto: ${invoice.concept}"
        lines += "Medio entrega: ${invoice.deliveryMethod}"
        lines += "MONTO CAJA INICIAL: C$ ${"%.2f".format(Locale.US, invoice.amount)}"
        if (invoice.issuerNotes.isNotBlank()) {
            lines += "Nota emisión: ${invoice.issuerNotes}"
        }
        lines += "--------------------------------"
        if (invoice.validatedAt != null) {
            lines += "VALIDACION EN CAJA:"
            lines += "Fecha: ${dtFmt.format(Date(invoice.validatedAt))}"
            lines += "Validado por: ${invoice.validatedByName}"
            lines += "Saldo Caja Ant.: C$ ${"%.2f".format(Locale.US, invoice.previousCajaBalance)}"
            lines += "Saldo Caja Nuevo: C$ ${"%.2f".format(Locale.US, invoice.newCajaBalance)}"
            if (invoice.validationNote.isNotBlank()) {
                lines += "Nota validación: ${invoice.validationNote}"
            }
        } else if (invoice.isCancelled) {
            lines += "ANULADA por ${invoice.cancelledByName}"
            if (invoice.cancellationReason.isNotBlank()) {
                lines += "Motivo: ${invoice.cancellationReason}"
            }
        } else {
            lines += "Pendiente de validación y recepción en Caja."
        }
        if (invoice.digitalSignatureHash.isNotBlank()) {
            lines += "Sello: ${invoice.digitalSignatureHash.take(24)}"
        }
        lines += " "
        lines += "_______________________________"
        lines += "Firma Gerencia (${invoice.managerName})"
        lines += " "
        lines += "_______________________________"
        lines += "Firma Depto. de Caja"
        return lines
    }

    fun buildReceiptReportLines(
        invoice: CajaInitialFundingInvoiceEntity,
        timeZone: TimeZone
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val lines = mutableListOf<String>()
        lines += "COMPROBANTE OFICIAL DE RECIBIDO"
        lines += "CAJA INICIAL DE GERENCIA"
        lines += "Folio Recibido: ${invoice.receiptFolio.ifBlank { invoice.invoiceFolio }}"
        lines += "Factura Origen: ${invoice.invoiceFolio}"
        lines += "Fecha Recepción: ${invoice.validatedAt?.let { dtFmt.format(Date(it)) } ?: dtFmt.format(Date(invoice.updatedAt))}"
        lines += "--------------------------------"
        lines += "Entregado por (Gerencia): ${invoice.managerName}"
        lines += "Recibido y Validado (Caja): ${invoice.validatedByName.ifBlank { invoice.createdByName }}"
        lines += "Concepto: ${invoice.concept}"
        lines += "Medio: ${invoice.deliveryMethod}"
        lines += "--------------------------------"
        lines += "MONTO RECIBIDO: C$ ${"%.2f".format(Locale.US, invoice.amount)}"
        lines += "Saldo Anterior Caja: C$ ${"%.2f".format(Locale.US, invoice.previousCajaBalance)}"
        lines += "Nuevo Saldo Caja: C$ ${"%.2f".format(Locale.US, invoice.newCajaBalance)}"
        if (invoice.validationNote.isNotBlank()) {
            lines += "Obs. Recibido: ${invoice.validationNote}"
        }
        if (invoice.digitalSignatureHash.isNotBlank()) {
            lines += "Sello Digital: ${invoice.digitalSignatureHash.take(24)}"
        }
        lines += " "
        lines += "CERTIFICO HABER RECIBIDO CONFORME"
        lines += "EL MONTO DETALLADO PARA CAJA INICIAL."
        lines += " "
        lines += "_______________________________"
        lines += "Entregado por: ${invoice.managerName}"
        lines += " "
        lines += "_______________________________"
        lines += "Recibido por: ${invoice.validatedByName.ifBlank { "Depto. de Caja" }}"
        return lines
    }

    fun buildHistoryReportLines(
        invoices: List<CajaInitialFundingInvoiceEntity>,
        periodLabel: String,
        timeZone: TimeZone
    ): List<String> {
        val dtFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val confirmed = invoices.filter { it.isValidatedConfirmed }
        val pending = invoices.filter { it.isPendingValidation }
        val cancelled = invoices.filter { it.isCancelled }

        val lines = mutableListOf<String>()
        lines += "HISTORIAL ENTRADAS CAJA INICIAL"
        lines += "Periodo: $periodLabel"
        lines += "Registros: ${invoices.size}"
        lines += "--------------------------------"
        lines += "Confirmado en Caja: C$ ${"%.2f".format(Locale.US, confirmed.sumOf { it.amount })} (${confirmed.size})"
        lines += "Pendiente Validar: C$ ${"%.2f".format(Locale.US, pending.sumOf { it.amount })} (${pending.size})"
        lines += "Anuladas: ${cancelled.size}"
        lines += "--------------------------------"
        invoices.forEachIndexed { idx, inv ->
            val recTag = if (inv.receiptFolio.isNotBlank()) " / ${inv.receiptFolio}" else ""
            lines += "${idx + 1}. ${inv.invoiceFolio}$recTag"
            lines += "   ${dtFmt.format(Date(inv.createdAt))} | ${inv.statusEnum.labelEs}"
            lines += "   Gerente: ${inv.managerName} | C$ ${"%.2f".format(Locale.US, inv.amount)}"
            if (inv.validatedByName.isNotBlank()) {
                lines += "   Recibido por: ${inv.validatedByName}"
            }
        }
        return lines
    }
}
