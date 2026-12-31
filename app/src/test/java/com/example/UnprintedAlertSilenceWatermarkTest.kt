package com.example

import com.example.data.local.UnprintedAlertSilenceWatermark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnprintedAlertSilenceWatermarkTest {

    @Test
    fun emptyWatermarkShowsWhenAnyUnprintedInvoiceExists() {
        val empty = UnprintedAlertSilenceWatermark()
        assertFalse(empty.hasNewUnprintedInvoices(emptyList()))
        assertTrue(empty.hasNewUnprintedInvoices(listOf("folio-1" to 1000L)))
    }

    @Test
    fun silencedWatermarkStaysHiddenUntilNewUnprintedInvoiceIsGenerated() {
        val initialInvoices = listOf(
            "folio-1" to 1000L,
            "folio-2" to 2000L
        )
        val watermark = UnprintedAlertSilenceWatermark.fromCurrentInvoices(initialInvoices)
        val roundTripped = UnprintedAlertSilenceWatermark.decode(watermark.encode())

        // Same unprinted invoices -> remains hidden
        assertFalse(roundTripped.hasNewUnprintedInvoices(initialInvoices))

        // Printing one of the older invoices -> still remains hidden (no new unprinted invoice)
        assertFalse(roundTripped.hasNewUnprintedInvoices(listOf("folio-1" to 1000L)))

        // Printing all invoices -> remains hidden
        assertFalse(roundTripped.hasNewUnprintedInvoices(emptyList()))

        // New unprinted invoice generated later -> re-triggers alert
        val withNewer = initialInvoices + ("folio-3" to 3000L)
        assertTrue(roundTripped.hasNewUnprintedInvoices(withNewer))

        // New unprinted invoice generated in the exact same millisecond -> also re-triggers alert
        val withSameMsNew = initialInvoices + ("folio-same-ms" to 2000L)
        assertTrue(roundTripped.hasNewUnprintedInvoices(withSameMsNew))
    }

    @Test
    fun encodeAndDecodePreserveTimestampAndFolioIds() {
        val watermark = UnprintedAlertSilenceWatermark(
            maxCreatedAt = 1_760_000_005_000L,
            silencedFolioUuids = setOf("abc-123", "def-456")
        )
        val decoded = UnprintedAlertSilenceWatermark.decode(watermark.encode())
        assertEquals(watermark.maxCreatedAt, decoded.maxCreatedAt)
        assertEquals(watermark.silencedFolioUuids, decoded.silencedFolioUuids)
    }
}
