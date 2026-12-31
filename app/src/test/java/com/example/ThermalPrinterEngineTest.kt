package com.example

import com.example.data.local.*
import com.example.data.repository.CartLineItem
import com.example.data.repository.TicketNumberIdCodec
import com.example.data.repository.TicketReceiptResult
import com.example.printing.EscPosFormatter
import com.example.printing.ThermalPrinterManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPrinterEngineTest {

    private fun sampleReceipt(reprintCount: Int = 0): TicketReceiptResult = TicketReceiptResult(
        folioUuid = "abcd1234-5678-90ef-ghij-klmnopqrstuv",
        ticketIds = listOf("sale-id-1111-aaaa", "sale-id-2222-bbbb"),
        raffleName = "La Diaria Oro",
        drawName = "Mediodía 11:00",
        boothName = "Puesto Central 01",
        boothReceiptIconKey = BoothReceiptIcon.STORE.name,
        boothCustomLogoUri = "",
        boothIsExternal = false,
        boothExternalCompany = "",
        sellerName = "María López",
        customerCode = "",
        customerDisplayName = "",
        items = listOf(CartLineItem("07", 20.0), CartLineItem("42", 15.0)),
        totalAmount = 35.0,
        currency = CurrencyCode.NIO,
        paymentMethod = PaymentMethod.CASH,
        qrVerificationCode = "PR1-TEST-9988",
        physicalPrinted = false,
        appliedPromotions = emptyList(),
        royaltyCode = "",
        isLoyaltyFreeTicket = false,
        reprintCount = reprintCount,
        timestamp = 1_764_250_000_000L
    )

    @Test
    fun escPosTicketIncludesRaffleBoothSellerAtStartAndSoldNumberIdsAcrossAll3Styles() {
        val receipt = sampleReceipt(reprintCount = 0)
        val uid1 = TicketNumberIdCodec.formatSoldNumberUniqueId("sale-id-1111-aaaa")
        val uid2 = TicketNumberIdCodec.formatSoldNumberUniqueId("sale-id-2222-bbbb")

        ThermalTicketPrintStyle.entries.forEach { style ->
            val prefs = SystemPreferences(
                customBrandName = "Proyecto Rifa",
                printerConfig = ThermalPrinterConfig(
                    connectionType = PrinterConnectionType.NETWORK_TCP,
                    printerName = "Epson TM-T20",
                    networkHost = "192.168.1.100",
                    networkPort = 9100,
                    paperRollType = ThermalRollType.BPA_FREE_HIGH_SENSITIVITY,
                    paperRollSize = ThermalRollSize.MM_80,
                    printStyle = style,
                    logoPosition = BoothLogoPosition.TOP_LEFT,
                    autoCut = true,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            )
            val bytes = EscPosFormatter.buildTicketEscPosBytes(receipt, prefs, isOriginal = true)
            val text = String(bytes, Charsets.UTF_8)

            val idxRaffle = text.indexOf("LA DIARIA ORO")
            val idxBooth = text.indexOf("Puesto Central 01")
            val idxSeller = text.indexOf("María López")
            val idxFirstNumber = text.indexOf("No. 07")

            assertTrue("Raffle name missing for $style", idxRaffle >= 0)
            assertTrue("Booth name missing for $style", idxBooth >= 0)
            assertTrue("Seller name missing for $style", idxSeller >= 0)
            assertTrue("Raffle/Booth/Seller must appear BEFORE sold numbers for $style", idxRaffle < idxFirstNumber && idxBooth < idxFirstNumber && idxSeller < idxFirstNumber)
            assertFalse("BOLETO ORIGINAL must no longer print for $style", text.contains("BOLETO ORIGINAL"))
            assertFalse("REIMPRESO must NOT print on original ticket for $style", text.contains("REIMPRESO"))
            assertTrue("Seller subtitle must print in place of BOLETO ORIGINAL for $style", text.contains(prefs.receiptHeaderText))
            assertTrue("Sold number 1 unique ID must print physically for $style", text.contains(uid1))
            assertTrue("Sold number 2 unique ID must print physically for $style", text.contains(uid2))
            assertFalse("Physical ticket must NOT print payment method legend for $style", text.contains("Pago:"))
        }
    }

    @Test
    fun escPosGeneralReportRespectsRollSizeAndIncludesContent() {
        val prefs = SystemPreferences(
            customBrandName = "Proyecto Rifa",
            printerConfig = ThermalPrinterConfig(
                connectionType = PrinterConnectionType.BLUETOOTH,
                bluetoothAddress = "00:11:22:33:44:55",
                paperRollSize = ThermalRollSize.MM_58,
                characterEncoding = "UTF-8"
            )
        )
        val bytes = EscPosFormatter.buildReportEscPosBytes(
            title = "REPORTE SORTEOS FINALIZADOS",
            subtitle = "Puesto Central 01",
            lines = listOf("Venta total: C$ 1500.00", "---", "Premios: C$ 400.00"),
            footer = "Fin de reporte",
            prefs = prefs
        )
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("REPORTE SORTEOS FINALIZADOS"))
        assertTrue(text.contains("Venta total: C$ 1500.00"))
        assertTrue(text.contains("Fin de reporte"))
        // 58mm separator is 32 '=' characters
        assertTrue(text.contains("=".repeat(32)))
    }

    @Test
    fun buildUnprintedOriginalInvoicesFiltersOutPrintedAndVoidedTickets() {
        val draw = DrawEntity(
            id = "d1",
            tenantId = "internal",
            name = "Mediodía",
            colorHex = 0xFF0F6B7A,
            cutoffTime = "11:00"
        )
        val booth = BoothEntity(
            id = "b1",
            tenantId = "internal",
            adminId = "a1",
            name = "Puesto Central",
            location = "Centro",
            assignedSellerId = "s1",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d1"
        )
        val seller = UserEntity(
            id = "s1",
            tenantId = "internal",
            username = "vend1",
            fullName = "Carlos Vendedor",
            idNumber = "001",
            passwordHash = "h",
            passwordSalt = "s",
            role = UserRole.SELLER.name,
            twoFactorCode = "000000"
        )

        val unprintedLine1 = TicketSaleEntity(
            id = "t1",
            ticketFolioUuid = "folio-pending-001",
            tenantId = "internal",
            drawId = "d1",
            boothId = "b1",
            boothName = "Puesto Central",
            sellerId = "s1",
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "07",
            amount = 20.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-PEND1",
            physicalPrinted = false,
            originalPrinted = false,
            lastPrintError = "Impresora apagada o inaccesible",
            printAttemptCount = 1,
            createdAt = 2_000L
        )
        val unprintedLine2 = unprintedLine1.copy(id = "t2", number = "19", amount = 30.0)
        val printedLine = unprintedLine1.copy(
            id = "t3",
            ticketFolioUuid = "folio-printed-002",
            qrCodeHash = "PR1-DONE2",
            originalPrinted = true,
            physicalPrinted = true,
            lastPrintError = "",
            createdAt = 3_000L
        )
        val voidedLine = unprintedLine1.copy(
            id = "t4",
            ticketFolioUuid = "folio-voided-003",
            qrCodeHash = "PR1-VOID3",
            isVoided = true,
            originalPrinted = false,
            createdAt = 4_000L
        )

        val queue = ThermalPrinterManager.buildUnprintedOriginalInvoices(
            tickets = listOf(unprintedLine1, unprintedLine2, printedLine, voidedLine),
            drawsById = mapOf("d1" to draw),
            boothsById = mapOf("b1" to booth),
            usersById = mapOf("s1" to seller),
            filterBoothId = "b1",
            filterSellerId = "s1"
        )

        assertEquals(1, queue.size)
        val pending = queue.single()
        assertEquals("folio-pending-001", pending.folioUuid)
        assertEquals(2, pending.numbersCount)
        assertEquals(50.0, pending.totalAmount, 0.01)
        assertEquals("Impresora apagada o inaccesible", pending.lastPrintError)
        assertEquals(1, pending.printAttemptCount)
    }

    @Test
    fun printerConfigConfiguredFlagMatchesConnectionRequirements() {
        assertFalse(ThermalPrinterConfig(connectionType = PrinterConnectionType.NONE).isConfigured)
        assertFalse(ThermalPrinterConfig(connectionType = PrinterConnectionType.BLUETOOTH, bluetoothAddress = "").isConfigured)
        assertTrue(ThermalPrinterConfig(connectionType = PrinterConnectionType.BLUETOOTH, bluetoothAddress = "00:11:22:33:44:55").isConfigured)
        assertFalse(ThermalPrinterConfig(connectionType = PrinterConnectionType.NETWORK_TCP, networkHost = "").isConfigured)
        assertTrue(ThermalPrinterConfig(connectionType = PrinterConnectionType.NETWORK_TCP, networkHost = "192.168.1.50", networkPort = 9100).isConfigured)
        assertTrue(ThermalPrinterConfig(connectionType = PrinterConnectionType.SYSTEM_PRINT).isConfigured)
    }

    @Test
    fun escPosTicketPrintsFacInsteadOfFolioAndHonorsOptionalFooterToggle() {
        val receipt = sampleReceipt()
        val footerText = "Gracias por su compra - Valido 30 dias"
        val prefsWithFooter = SystemPreferences(
            receiptFooterText = footerText,
            printerConfig = ThermalPrinterConfig(
                connectionType = PrinterConnectionType.NETWORK_TCP,
                networkHost = "192.168.1.100",
                printFooter = true,
                characterEncoding = "UTF-8"
            )
        )
        val withFooterText = String(EscPosFormatter.buildTicketEscPosBytes(receipt, prefsWithFooter, isOriginal = true), Charsets.UTF_8)
        assertTrue("Ticket must print #Fac", withFooterText.contains("#Fac"))
        assertFalse("Ticket must NOT print Folio label", withFooterText.contains("Folio  :"))
        assertTrue("Footer must print when enabled", withFooterText.replace("\n", " ").contains(footerText))

        val prefsNoFooter = prefsWithFooter.copy(
            printerConfig = prefsWithFooter.printerConfig.copy(printFooter = false)
        )
        val withoutFooterText = String(EscPosFormatter.buildTicketEscPosBytes(receipt, prefsNoFooter, isOriginal = true), Charsets.UTF_8)
        assertTrue(withoutFooterText.contains("#Fac"))
        assertFalse("Footer must be omitted when disabled", withoutFooterText.replace("\n", " ").contains(footerText))
    }

    @Test
    fun escPosTypographyAndSoldItemSizeChangeEscPosCommandsAndFiveFontsExist() {
        assertEquals(5, ReceiptPrintFont.entries.size)
        ReceiptPrintFont.entries.forEach { font ->
            assertEquals(font, ReceiptPrintFont.fromKey(font.key))
        }

        val receipt = sampleReceipt()
        fun containsSeq(haystack: ByteArray, needle: ByteArray): Boolean {
            if (needle.isEmpty() || haystack.size < needle.size) return false
            outer@ for (i in 0..(haystack.size - needle.size)) {
                for (j in needle.indices) {
                    if (haystack[i + j] != needle[j]) continue@outer
                }
                return true
            }
            return false
        }

        val base10Bytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt,
            SystemPreferences(
                receiptFontSizeSp = 10,
                printerConfig = ThermalPrinterConfig(soldItemFontSizeSp = 12, characterEncoding = "UTF-8")
            ),
            isOriginal = true
        )
        val base12Bytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt,
            SystemPreferences(
                receiptFontSizeSp = 12,
                printerConfig = ThermalPrinterConfig(soldItemFontSizeSp = 12, characterEncoding = "UTF-8")
            ),
            isOriginal = true
        )
        val base14LargeSoldBytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt,
            SystemPreferences(
                receiptFontSizeSp = 14,
                printerConfig = ThermalPrinterConfig(soldItemFontSizeSp = 18, characterEncoding = "UTF-8")
            ),
            isOriginal = true
        )
        val base16Bytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt,
            SystemPreferences(
                receiptFontSizeSp = 16,
                printerConfig = ThermalPrinterConfig(soldItemFontSizeSp = 12, characterEncoding = "UTF-8")
            ),
            isOriginal = true
        )

        // 10sp selects Font B (ESC M 1 = 0x1B 0x4D 0x01)
        assertTrue(containsSeq(base10Bytes, byteArrayOf(0x1B, 0x4D, 0x01)))
        // 12sp selects Font A (0x1B 0x4D 0x00) without double-height metadata
        assertTrue(containsSeq(base12Bytes, byteArrayOf(0x1B, 0x4D, 0x00)))
        assertFalse(containsSeq(base12Bytes, byteArrayOf(0x1D, 0x21, 0x01)))
        // 14sp selects Font A and double-height body (0x1D 0x21 0x01)
        assertTrue(containsSeq(base14LargeSoldBytes, byteArrayOf(0x1B, 0x4D, 0x00)))
        assertTrue(containsSeq(base14LargeSoldBytes, byteArrayOf(0x1D, 0x21, 0x01)))
        // 16sp selects double-width + double-height body (0x1D 0x21 0x11) even when sold item is 12sp
        assertTrue(containsSeq(base16Bytes, byteArrayOf(0x1D, 0x21, 0x11)))

        // Enlarged TOTAL line: GS ! 0x11 immediately precedes "TOTAL" on every ticket
        val enlargedTotalMarker = byteArrayOf(0x1D, 0x21, 0x11) + "TOTAL".toByteArray(Charsets.UTF_8)
        assertTrue("TOTAL line must print enlarged (double W+H)", containsSeq(base10Bytes, enlargedTotalMarker))
        assertTrue("TOTAL line must print enlarged (double W+H)", containsSeq(base12Bytes, enlargedTotalMarker))
        assertTrue("TOTAL line must print enlarged (double W+H)", containsSeq(base14LargeSoldBytes, enlargedTotalMarker))

        // Validate all 4 roll sizes have strictly increasing dimensions and dot widths divisible by 8
        val rolls = ThermalRollSize.entries
        assertEquals(4, rolls.size)
        for (i in 0 until rolls.lastIndex) {
            assertTrue(rolls[i].widthMm < rolls[i + 1].widthMm)
            assertTrue(rolls[i].columnsPerLine < rolls[i + 1].columnsPerLine)
            assertTrue(rolls[i].bitmapWidthPx < rolls[i + 1].bitmapWidthPx)
            assertTrue(rolls[i].thermalHeadDotsWidth < rolls[i + 1].thermalHeadDotsWidth)
        }
        rolls.forEach { roll ->
            assertEquals("Thermal head dot width must be divisible by 8", 0, roll.thermalHeadDotsWidth % 8)
        }
    }

    @Test
    fun bluetoothFilterStrictlyReturnsOnlyPrintersAndExcludesNonPrinters() {
        // Real printers: Imaging/Printer CoD (0x0600 / 0x0680) and Uncategorized (0x1F00) with thermal printer names
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("Generic BT", 0x0600, 0x0680))
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("BlueTooth Printer", 0x1F00, 0x1F00))
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("POS-5805DD", 0x1F00, 0x1F00))
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("RPP02N", 0x0000, 0x0000))
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("Epson TM-P20", 0x0600, 0x0680))
        assertTrue(ThermalPrinterManager.isBluetoothPrinterDevice("Xprinter XP-P300", 0x1F00, 0x1F00))

        // Non-printers: headphones, speakers, cars, phones, smartwatches, laptops, generic unknown BT gadgets
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("AirPods Pro", 0x0400, 0x0404))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("JBL Flip 6", 0x0400, 0x0414))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("Toyota HandsFree", 0x0400, 0x0408))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("Galaxy Watch 6", 0x0700, 0x0704))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("Pixel 9 Pro", 0x0200, 0x020C))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("MacBook Pro", 0x0100, 0x010C))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("BT-Speaker-58", 0x0400, 0x0414))
        assertFalse(ThermalPrinterManager.isBluetoothPrinterDevice("Mi Smart Scale", 0x1F00, 0x1F00))
    }

    @Test
    fun escPosTicketPrintsSellerSubtitleReprintOnlyBelowSubtitleAndEditableIdNotice() {
        val customSubtitle = "Banca La Suerte - Oficial"
        val customNotice = "Presente su ID fisico en caja"

        val prefs = SystemPreferences(
            receiptHeaderText = customSubtitle,
            printerConfig = ThermalPrinterConfig(
                paperRollSize = ThermalRollSize.MM_80,
                characterEncoding = "UTF-8",
                ticketIdNoticeText = customNotice
            )
        )

        // 1. Original ticket: subtitle appears, NO "BOLETO ORIGINAL", NO "REIMPRESO", custom notice appears
        val origText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 0), prefs, isOriginal = true),
            Charsets.UTF_8
        )
        assertTrue(origText.contains(customSubtitle))
        assertFalse(origText.contains("BOLETO ORIGINAL"))
        assertFalse(origText.contains("REIMPRESO"))
        assertTrue(origText.contains(customNotice))
        assertFalse(origText.contains(ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE))

        // 2. Reprinted ticket: subtitle appears AND "REIMPRESO #2" appears directly below subtitle
        val reprintText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 2), prefs, isOriginal = false),
            Charsets.UTF_8
        )
        val idxSubtitle = reprintText.indexOf(customSubtitle)
        val idxReprint = reprintText.indexOf("REIMPRESO #2")
        assertTrue("Subtitle must be present on reprint", idxSubtitle >= 0)
        assertTrue("Reprint legend must be present on reprint", idxReprint >= 0)
        assertTrue("Reprint legend must appear below subtitle", idxReprint > idxSubtitle)
        assertFalse(reprintText.contains("BOLETO ORIGINAL"))

        // 3. Blank notice omits the ID notice line cleanly
        val prefsBlankNotice = prefs.copy(
            printerConfig = prefs.printerConfig.copy(ticketIdNoticeText = "")
        )
        val blankNoticeText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 0), prefsBlankNotice, isOriginal = true),
            Charsets.UTF_8
        )
        assertFalse(blankNoticeText.contains(customNotice))
        assertFalse(blankNoticeText.contains("Conserve el ID"))
    }

    @Test
    fun testPagePrintsNonSystemDemoInvoiceWithoutRaffleOrLotteryData() {
        val prefs = SystemPreferences(
            customBrandName = "Rifa Secreta VIP",
            receiptFontSizeSp = 18,
            receiptFontFamily = ReceiptPrintFont.GROTESK.key,
            receiptFooterText = "Gracias por su visita",
            printerConfig = ThermalPrinterConfig(
                connectionType = PrinterConnectionType.NETWORK_TCP,
                networkHost = "192.168.1.100",
                paperRollSize = ThermalRollSize.MM_80,
                soldItemFontSizeSp = 22,
                printFooter = true,
                feedLinesAfterPrint = 4,
                autoCut = false,
                characterEncoding = "UTF-8"
            )
        )
        val bytes = EscPosFormatter.buildTestPageEscPosBytes(
            prefs = prefs,
            raffleName = "La Diaria Oro",
            boothName = "Puesto Central 01",
            sellerName = "María López"
        )
        val text = String(bytes, Charsets.UTF_8)

        // Must clearly be a generic non-system demo invoice
        assertTrue("Test invoice must show demo merchant title", text.contains("COMERCIO DEMO - PRUEBA"))
        assertTrue("Test invoice must show test invoice banner", text.contains("FACTURA DE PRUEBA"))
        assertTrue("Test invoice must state it is outside the raffle system", text.contains("NO PERTENECE AL SISTEMA DE RIFAS"))
        assertTrue("Test invoice must contain non-lottery items", text.contains("Cafe Negro") && text.contains("Pan Dulce"))
        assertTrue("Test invoice must include TOTAL C$ 150.00", text.contains("TOTAL") && text.contains("150.00"))
        assertTrue("Test invoice must report configured post-footer lines", text.contains("4 linea(s)"))

        // Must NOT contain real system raffle/booth/seller/lottery ticket data
        assertFalse("Test invoice must NOT print raffle name", text.contains("La Diaria Oro", ignoreCase = true))
        assertFalse("Test invoice must NOT print custom brand name", text.contains("Rifa Secreta VIP", ignoreCase = true))
        assertFalse("Test invoice must NOT print booth name", text.contains("Puesto Central 01"))
        assertFalse("Test invoice must NOT print seller name", text.contains("María López"))
        assertFalse("Test invoice must NOT print lottery numbers", text.contains("No. 07"))
        assertFalse("Test invoice must NOT print system winning IDs", text.contains("NUM-TEST"))
        assertFalse("Test invoice must NOT print system QR prefix", text.contains("PR1-"))
    }

    @Test
    fun postFooterBlankSpaceLinesAreHonoredFromZeroToEightLines() {
        val receipt = sampleReceipt(reprintCount = 0)
        fun countTrailingNewlines(bytes: ByteArray): Int {
            var count = 0
            for (i in bytes.lastIndex downTo 0) {
                if (bytes[i] == '\n'.code.toByte()) count++ else break
            }
            return count
        }

        val zeroSpaceBytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt = receipt,
            prefs = SystemPreferences(
                receiptFooterText = "Pie de prueba",
                printerConfig = ThermalPrinterConfig(
                    feedLinesAfterPrint = 0,
                    autoCut = false,
                    printFooter = true,
                    characterEncoding = "UTF-8"
                )
            ),
            isOriginal = true
        )
        val fourSpaceBytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt = receipt,
            prefs = SystemPreferences(
                receiptFooterText = "Pie de prueba",
                printerConfig = ThermalPrinterConfig(
                    feedLinesAfterPrint = 4,
                    autoCut = false,
                    printFooter = true,
                    characterEncoding = "UTF-8"
                )
            ),
            isOriginal = true
        )
        val eightSpaceBytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt = receipt,
            prefs = SystemPreferences(
                receiptFooterText = "Pie de prueba",
                printerConfig = ThermalPrinterConfig(
                    feedLinesAfterPrint = 8,
                    autoCut = false,
                    printFooter = true,
                    characterEncoding = "UTF-8"
                )
            ),
            isOriginal = true
        )

        // Last footer line ends with 1 '\n', plus exact feedLinesAfterPrint blank lines
        assertEquals(1, countTrailingNewlines(zeroSpaceBytes))
        assertEquals(5, countTrailingNewlines(fourSpaceBytes))
        assertEquals(9, countTrailingNewlines(eightSpaceBytes))
    }

    @Test
    fun physicalQrSizesAndEscPosModuleSizesAreLargeAndScannable() {
        ThermalRollSize.entries.forEach { roll ->
            assertTrue("QR size for ${roll.name} must be medium and scannable (300..460px)", roll.qrSizePx in 300..460)
            assertTrue("QR size for ${roll.name} must fit within roll bitmap width", roll.qrSizePx < roll.bitmapWidthPx)
            val shortMod = EscPosFormatter.resolveAdaptiveQrModuleSize(roll, payloadLength = 45)
            val longMod = EscPosFormatter.resolveAdaptiveQrModuleSize(roll, payloadLength = 190)
            assertTrue("Short payload QR module size for ${roll.name} must be 6..8", shortMod in 6..8)
            assertTrue("Long payload QR module size for ${roll.name} must be 5..7", longMod in 5..7)
        }

        // Verify ESC/POS QR bytes for a 58mm ticket emit GS ( k module size >= 6
        val receipt = sampleReceipt(reprintCount = 0)
        val payload = receipt.physicalQrPayload
        val expectedMod = EscPosFormatter.resolveAdaptiveQrModuleSize(ThermalRollSize.MM_58, payload.length).toByte()
        val qrCmdPrefix = byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, expectedMod)
        val bytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt = receipt,
            prefs = SystemPreferences(
                printerConfig = ThermalPrinterConfig(
                    paperRollSize = ThermalRollSize.MM_58,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            ),
            isOriginal = true
        )
        var found = false
        for (i in 0..(bytes.size - qrCmdPrefix.size)) {
            if (qrCmdPrefix.indices.all { j -> bytes[i + j] == qrCmdPrefix[j] }) {
                found = true
                break
            }
        }
        assertTrue("ESC/POS ticket must include enlarged QR module size command ($expectedMod)", found)
    }

    @Test
    fun physicalTicketLeavesExactSingleBlankLinesAfterSubtitleLastNumberAndBeforeQr() {
        val receipt = sampleReceipt(reprintCount = 0)
        val subtitle = "Subtitulo Oficial"
        val lastUid = TicketNumberIdCodec.formatSoldNumberUniqueId("sale-id-2222-bbbb")
        val bytes = EscPosFormatter.buildTicketEscPosBytes(
            receipt = receipt,
            prefs = SystemPreferences(
                receiptHeaderText = subtitle,
                printerConfig = ThermalPrinterConfig(
                    paperRollSize = ThermalRollSize.MM_80,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            ),
            isOriginal = true
        )
        val text = String(bytes, Charsets.UTF_8)

        // 1. No extra blank line below subtitle (subtitle\n directly followed by Sorteo)
        val afterSubtitle = text.substringAfter(subtitle).substringBefore("Sorteo")
        assertEquals(
            "Expected no extra blank line below subtitle",
            1,
            afterSubtitle.count { it == '\n' }
        )

        // 2. 1 empty line after the last sold number (ID line\n + \n before separator)
        val afterLastItem = text.substringAfter(lastUid).substringBefore("-".repeat(48))
        assertEquals(
            "Expected 1 empty line after the last sold number",
            2,
            afterLastItem.count { it == '\n' }
        )

        // 3. No extra blank line above QR (only the newline ending the TOTAL line before GS ( k)
        val totalIdx = text.indexOf("TOTAL")
        val qrCmdIdx = text.indexOf("\u001D(k")
        assertTrue("TOTAL and QR must exist", totalIdx >= 0 && qrCmdIdx > totalIdx)
        val betweenTotalAndQr = text.substring(totalIdx, qrCmdIdx)
        assertEquals(
            "Expected no extra blank line above QR code",
            1,
            betweenTotalAndQr.count { it == '\n' }
        )
    }

    @Test
    fun multiDrawAndDateReplicationGeneratesIndependentInvoicesPerDrawAndDate() {
        val tz = java.util.TimeZone.getTimeZone("America/Managua")
        val calToday = java.util.Calendar.getInstance(tz).apply {
            set(2026, java.util.Calendar.NOVEMBER, 28, 10, 30, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val serverNow = calToday.timeInMillis
        val calTomorrow = java.util.Calendar.getInstance(tz).apply {
            timeInMillis = serverNow
            add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        val tomorrowMillis = calTomorrow.timeInMillis
        val calYesterday = java.util.Calendar.getInstance(tz).apply {
            timeInMillis = serverNow
            add(java.util.Calendar.DAY_OF_YEAR, -1)
        }

        val booth = BoothEntity(
            id = "b1",
            tenantId = "t1",
            name = "Puesto Central",
            location = "Centro",
            adminId = "a1",
            assignedSellerId = "s1",
            salesRegime = SalesRegime.FREE_CAPPED.name,
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d_morning,d_night",
            drawSalesLimitsCsv = "d_morning:50000.0,d_night:50000.0"
        )
        val drawMorning = DrawEntity(
            id = "d_morning",
            tenantId = "t1",
            name = "Sorteo Mañana",
            colorHex = 0xFF0F766EL,
            cutoffTime = "11:00",
            payoutMultiplier = 70.0,
            maxTotalRiskCap = 100000.0
        )
        val drawNight = DrawEntity(
            id = "d_night",
            tenantId = "t1",
            name = "Sorteo Noche",
            colorHex = 0xFF1D4ED8L,
            cutoffTime = "21:00",
            payoutMultiplier = 70.0,
            maxTotalRiskCap = 100000.0
        )
        val items = listOf(CartLineItem("07", 25.0), CartLineItem("42", 25.0))

        // Today candidates: both Morning and Night are available before 11:00
        val todayCandidates = com.example.data.repository.TicketReplicationEvaluator.buildAvailableDrawCandidatesForDate(
            booth = booth,
            tenantDraws = listOf(drawMorning, drawNight),
            items = items,
            allTenantNumberRules = emptyList(),
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = serverNow,
            targetDateMillis = serverNow,
            timeZone = tz
        )
        assertEquals(2, todayCandidates.size)
        assertTrue(todayCandidates.all { it.isEligible && it.drawDateKey == "2026-11-28" })

        // Tomorrow candidates: both draws available for 2026-11-29 even if today's cap were full
        val tomorrowCandidates = com.example.data.repository.TicketReplicationEvaluator.buildAvailableDrawCandidatesForDate(
            booth = booth,
            tenantDraws = listOf(drawMorning, drawNight),
            items = items,
            allTenantNumberRules = emptyList(),
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = serverNow,
            targetDateMillis = tomorrowMillis,
            timeZone = tz
        )
        assertEquals(2, tomorrowCandidates.size)
        assertTrue(tomorrowCandidates.all { it.isEligible && it.drawDateKey == "2026-11-29" })

        // Past date must return no available candidates
        val pastCandidates = com.example.data.repository.TicketReplicationEvaluator.buildAvailableDrawCandidatesForDate(
            booth = booth,
            tenantDraws = listOf(drawMorning, drawNight),
            items = items,
            allTenantNumberRules = emptyList(),
            allTenantTickets = emptyList(),
            dailyRegistryEntries = emptyList(),
            serverNowMillis = serverNow,
            targetDateMillis = calYesterday.timeInMillis,
            timeZone = tz
        )
        assertTrue("Past dates must not be selectable", pastCandidates.isEmpty())

        // Charge summary across 3 selected (draw, date) combinations orders chronologically
        val selected = listOf(tomorrowCandidates[0], todayCandidates[1], todayCandidates[0])
        val sourceTicket = com.example.data.repository.ScannedInternalTicket(
            folioUuid = "src-folio-0001",
            qrCodeHash = "PR1-SRC-0001",
            tenantId = "t1",
            originalDrawId = "d_morning",
            originalDrawName = "Sorteo Mañana",
            originalBoothId = "b1",
            originalBoothName = "Puesto Central",
            originalSellerId = "s1",
            originalSellerName = "María",
            originalSellerRoleLabel = "Vendedor",
            originalCustomerName = "Venta Anónima",
            originalPaymentMethod = PaymentMethod.CASH,
            originalCreatedAt = serverNow,
            items = items,
            unitTicketTotal = 50.0
        )
        val summary = com.example.data.repository.TicketReplicationEvaluator.buildChargeSummary(
            sourceTicket = sourceTicket,
            selectedCandidates = selected,
            booth = booth,
            serverNowMillis = serverNow,
            timeZone = tz
        )
        assertEquals(3, summary.totalDrawsCount)
        assertEquals(150.0, summary.grandTotalToCharge, 0.001)
        assertEquals("2026-11-28", summary.selectedDraws[0].drawDateKey)
        assertEquals("Sorteo Mañana", summary.selectedDraws[0].draw.name)
        assertEquals("2026-11-28", summary.selectedDraws[1].drawDateKey)
        assertEquals("Sorteo Noche", summary.selectedDraws[1].draw.name)
        assertEquals("2026-11-29", summary.selectedDraws[2].drawDateKey)
        assertTrue(summary.dateDisplay.contains("28/11/2026") && summary.dateDisplay.contains("29/11/2026"))

        // Independent ESC/POS payloads: 3 receipts -> 3 completely separate cut invoices (never merged)
        val receipts = listOf(
            sampleReceipt().copy(
                folioUuid = "AAAA1111-0000-0000-0000-000000000001",
                drawName = "Sorteo Mañana",
                drawDateKey = "2026-11-28",
                drawDateDisplay = "28/11/2026",
                qrVerificationCode = "PR1-MORN-28"
            ),
            sampleReceipt().copy(
                folioUuid = "BBBB2222-0000-0000-0000-000000000002",
                drawName = "Sorteo Noche",
                drawDateKey = "2026-11-28",
                drawDateDisplay = "28/11/2026",
                qrVerificationCode = "PR1-NIGH-28"
            ),
            sampleReceipt().copy(
                folioUuid = "CCCC3333-0000-0000-0000-000000000003",
                drawName = "Sorteo Mañana",
                drawDateKey = "2026-11-29",
                drawDateDisplay = "29/11/2026",
                qrVerificationCode = "PR1-MORN-29"
            )
        )
        val prefs = SystemPreferences(
            printerConfig = ThermalPrinterConfig(
                paperRollSize = ThermalRollSize.MM_80,
                autoCut = true,
                characterEncoding = "UTF-8"
            )
        )
        val payloads = ThermalPrinterManager.buildIndependentEscPosPayloadsForReceipts(
            receipts = receipts,
            prefs = prefs,
            isOriginal = true
        )
        assertEquals(3, payloads.size)

        val text0 = String(payloads[0].second, Charsets.UTF_8)
        val text1 = String(payloads[1].second, Charsets.UTF_8)
        val text2 = String(payloads[2].second, Charsets.UTF_8)

        assertTrue(text0.contains("Sorteo Mañana") && text0.contains("28/11/2026") && text0.contains("AAAA1111"))
        assertFalse(text0.contains("Sorteo Noche") || text0.contains("29/11/2026") || text0.contains("BBBB2222"))

        assertTrue(text1.contains("Sorteo Noche") && text1.contains("28/11/2026") && text1.contains("BBBB2222"))
        assertFalse(text1.contains("Sorteo Mañana") || text1.contains("29/11/2026") || text1.contains("CCCC3333"))

        assertTrue(text2.contains("Sorteo Mañana") && text2.contains("29/11/2026") && text2.contains("CCCC3333"))
        assertFalse(text2.contains("28/11/2026") || text2.contains("AAAA1111"))
    }

    @Test
    fun immutableQrConfigurationIgnoresAllUserPrintFormatSizeAndDensityChanges() {
        val receipt = sampleReceipt(reprintCount = 0)
        val payload = receipt.physicalQrPayload

        // 1. Locked +10% QR size (264 thermal dots, module size 7) maps consistently on every roll
        assertEquals(264, ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE)
        assertEquals(7, ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE)
        ThermalRollSize.entries.forEach { roll ->
            val lockedPx = ImmutableQrPrintSpec.lockedBitmapQrSizePx(roll)
            val mappedDots = lockedPx.toFloat() * (roll.thermalHeadDotsWidth.toFloat() / roll.bitmapWidthPx.toFloat())
            assertTrue(
                "Locked QR thermal dots for ${roll.name} must stay fixed near ${ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE} dots (got $mappedDots)",
                kotlin.math.abs(mappedDots - ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE) <= 2.0f
            )
            assertEquals(
                "ESC/POS QR module size must remain locked for ${roll.name}",
                ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE,
                EscPosFormatter.resolveAdaptiveQrModuleSize(roll, payload.length)
            )
        }

        // 2. Direct buildEscPosQrBytes ignores custom moduleSize attempts and enforces the locked module thickness
        val qrDefault = EscPosFormatter.buildEscPosQrBytes(payload)
        val qrAttemptSmall = EscPosFormatter.buildEscPosQrBytes(payload, moduleSize = 3)
        val qrAttemptHuge = EscPosFormatter.buildEscPosQrBytes(payload, moduleSize = 12)
        assertTrue("Small moduleSize override must be ignored", qrDefault.contentEquals(qrAttemptSmall))
        assertTrue("Large moduleSize override must be ignored", qrDefault.contentEquals(qrAttemptHuge))

        // 3. Changing printStyle, fontFamily, baseFontSize, soldItemFontSize, density, rollType, and rollSize
        //    must emit the EXACT same immutable QR command block and omit the numeric 'QR: ...' legend.
        val expectedQrSection = EscPosFormatter.buildEscPosQrBytes(payload)

        fun containsBytes(haystack: ByteArray, needle: ByteArray): Boolean {
            if (needle.isEmpty() || haystack.size < needle.size) return false
            outer@ for (i in 0..(haystack.size - needle.size)) {
                for (j in needle.indices) {
                    if (haystack[i + j] != needle[j]) continue@outer
                }
                return true
            }
            return false
        }

        val variedConfigs = listOf(
            SystemPreferences(
                receiptFontFamily = ReceiptPrintFont.CONDENSED.key,
                receiptFontSizeSp = 10,
                printerConfig = ThermalPrinterConfig(
                    paperRollSize = ThermalRollSize.MM_58,
                    paperRollType = ThermalRollType.STANDARD_WHITE,
                    printStyle = ThermalTicketPrintStyle.COMPACT_EXPRESS,
                    printDensity = PrinterDensity.LIGHT,
                    soldItemFontSizeSp = 12,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            ),
            SystemPreferences(
                receiptFontFamily = ReceiptPrintFont.SERIF.key,
                receiptFontSizeSp = 16,
                printerConfig = ThermalPrinterConfig(
                    paperRollSize = ThermalRollSize.MM_80,
                    paperRollType = ThermalRollType.TWO_PLY_COPY,
                    printStyle = ThermalTicketPrintStyle.EXECUTIVE_FRAMED,
                    printDensity = PrinterDensity.DARK,
                    soldItemFontSizeSp = 24,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            ),
            SystemPreferences(
                receiptFontFamily = ReceiptPrintFont.GROTESK.key,
                receiptFontSizeSp = 20,
                printerConfig = ThermalPrinterConfig(
                    paperRollSize = ThermalRollSize.MM_112,
                    paperRollType = ThermalRollType.ADHESIVE_LABEL,
                    printStyle = ThermalTicketPrintStyle.CLASSIC_POS,
                    printDensity = PrinterDensity.NORMAL,
                    soldItemFontSizeSp = 28,
                    printQrCode = true,
                    characterEncoding = "UTF-8"
                )
            )
        )

        variedConfigs.forEachIndexed { idx, prefs ->
            val ticketBytes = EscPosFormatter.buildTicketEscPosBytes(receipt, prefs, isOriginal = true)
            val ticketText = String(ticketBytes, Charsets.UTF_8)
            assertTrue(
                "Config #$idx must emit the exact immutable QR command sequence",
                containsBytes(ticketBytes, expectedQrSection)
            )
            assertFalse(
                "Config #$idx must NOT print the numeric 'QR:' text legend below the QR code",
                ticketText.contains("QR: ${receipt.qrVerificationCode}")
            )
        }

        // 4. Raw ZXing BitMatrix builds cleanly for vector / integer-module rendering
        val matrix = com.example.ui.components.QrCodeUtility.encodeQrBitMatrix(payload)
        assertTrue("QR BitMatrix must be non-null and square", matrix != null && matrix.width == matrix.height && matrix.width >= 25)
    }

    @Test
    fun reprintedTicketNeverPrintsQrCodeEvenWhenQrSettingIsEnabled() {
        val prefsWithQrEnabled = SystemPreferences(
            receiptHeaderText = "Banca Oficial",
            receiptFooterText = "Gracias por jugar",
            printerConfig = ThermalPrinterConfig(
                paperRollSize = ThermalRollSize.MM_80,
                printQrCode = true,
                printFooter = true,
                characterEncoding = "UTF-8"
            )
        )

        // 1. Original ticket (isOriginal = true, reprintCount = 0) DOES include the QR command and Sold-Number IDs
        val originalReceipt = sampleReceipt(reprintCount = 0)
        val firstUid = TicketNumberIdCodec.formatSoldNumberUniqueId("sale-id-1111-aaaa")
        val secondUid = TicketNumberIdCodec.formatSoldNumberUniqueId("sale-id-2222-bbbb")
        val originalText = String(
            EscPosFormatter.buildTicketEscPosBytes(originalReceipt, prefsWithQrEnabled, isOriginal = true),
            Charsets.UTF_8
        )
        assertTrue("Original ticket must emit QR when printQrCode is enabled", originalText.contains("\u001D(k"))
        assertTrue("Original ticket must include sold-number IDs", originalText.contains("ID No: $firstUid") && originalText.contains("ID No: $secondUid"))
        assertFalse("Original ticket must not show REIMPRESO", originalText.contains("REIMPRESO"))

        // 2. Reprinted ticket (isOriginal = false, reprintCount = 1) prints full invoice WITHOUT QR and WITHOUT sold-number IDs
        val reprintText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 1), prefsWithQrEnabled, isOriginal = false),
            Charsets.UTF_8
        )
        assertFalse("Reprinted ticket must NEVER emit QR command even if printQrCode is true", reprintText.contains("\u001D(k"))
        assertFalse("Reprinted ticket must NEVER print sold-number ID label", reprintText.contains("ID No:"))
        assertFalse("Reprinted ticket must NEVER print sold-number ID value", reprintText.contains(firstUid) || reprintText.contains(secondUid) || reprintText.contains("NUM-"))
        assertTrue("Reprinted ticket must still print invoice header, numbers, TOTAL, and REIMPRESO banner",
            reprintText.contains("LA DIARIA ORO") &&
                reprintText.contains("REIMPRESO #1") &&
                reprintText.contains("No. 07") &&
                reprintText.contains("TOTAL") &&
                reprintText.contains("Gracias por jugar")
        )

        // 3. Even if caller passes isOriginal = true with reprintCount > 0, QR and sold-number IDs are STILL strictly blocked
        val reprintCountOnlyText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 2), prefsWithQrEnabled, isOriginal = true),
            Charsets.UTF_8
        )
        assertFalse("Ticket with reprintCount > 0 must NEVER emit QR", reprintCountOnlyText.contains("\u001D(k"))
        assertFalse("Ticket with reprintCount > 0 must NEVER print sold-number IDs", reprintCountOnlyText.contains("ID No:") || reprintCountOnlyText.contains("NUM-"))
        assertTrue(reprintCountOnlyText.contains("REIMPRESO #2"))

        // 4. Even if caller passes isOriginal = false with reprintCount == 0, QR and sold-number IDs are STILL strictly blocked
        val nonOriginalFlagText = String(
            EscPosFormatter.buildTicketEscPosBytes(sampleReceipt(reprintCount = 0), prefsWithQrEnabled, isOriginal = false),
            Charsets.UTF_8
        )
        assertFalse("Ticket with isOriginal = false must NEVER emit QR", nonOriginalFlagText.contains("\u001D(k"))
        assertFalse("Ticket with isOriginal = false must NEVER print sold-number IDs", nonOriginalFlagText.contains("ID No:") || nonOriginalFlagText.contains("NUM-"))
        assertTrue(nonOriginalFlagText.contains("REIMPRESO #1"))

        // 5. Plain-text thermal fallback ALSO omits BOTH sold-number IDs and QR on reprints, while preserving them on original
        val originalPlainText = com.example.ui.components.ReceiptImageHelper.buildPhysicalThermalPlainText(
            receipt = originalReceipt,
            prefs = prefsWithQrEnabled,
            isOriginal = true
        )
        assertTrue(originalPlainText.contains("ID Nº: $firstUid"))
        assertTrue(originalPlainText.contains("QR: ${originalReceipt.qrVerificationCode}"))

        val reprintPlainText = com.example.ui.components.ReceiptImageHelper.buildPhysicalThermalPlainText(
            receipt = sampleReceipt(reprintCount = 1),
            prefs = prefsWithQrEnabled,
            isOriginal = false
        )
        assertFalse("Plain-text reprint must NEVER expose sold-number IDs", reprintPlainText.contains("ID Nº:") || reprintPlainText.contains("NUM-"))
        assertFalse("Plain-text reprint must NEVER expose QR code", reprintPlainText.contains("QR:"))
    }

    @Test
    fun unprintedOriginalInvoicesExcludesUnfinalizedPosDraftTickets() {
        val draftRow = TicketSaleEntity(
            id = "draft-1",
            ticketFolioUuid = "draft-folio-0001",
            tenantId = "t1",
            drawId = "d1",
            boothId = "b1",
            boothCode = "P-01",
            boothName = "Puesto 1",
            sellerId = "s1",
            customerId = null,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "14",
            amount = 20.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "${TicketSaleEntity.POS_DRAFT_QR_PREFIX}DRAFT001",
            physicalPrinted = false,
            originalPrinted = false
        )
        val emittedUnprintedRow = TicketSaleEntity(
            id = "emitted-1",
            ticketFolioUuid = "emitted-folio-0001",
            tenantId = "t1",
            drawId = "d1",
            boothId = "b1",
            boothCode = "P-01",
            boothName = "Puesto 1",
            sellerId = "s1",
            customerId = null,
            customerNameEnc = "",
            customerPhoneEnc = "",
            number = "25",
            amount = 30.0,
            paymentMethod = PaymentMethod.CASH.name,
            qrCodeHash = "PR1-REALQR001",
            physicalPrinted = true,
            originalPrinted = false,
            lastPrintError = "Sin conexión"
        )
        assertTrue("Draft row must report isPosDraft = true", draftRow.isPosDraft)
        assertFalse("Emitted row must report isPosDraft = false", emittedUnprintedRow.isPosDraft)

        val draw = DrawEntity(id = "d1", tenantId = "t1", name = "11 AM", colorHex = 0xFF000000L, cutoffTime = "11:00")
        val booth = BoothEntity(
            id = "b1",
            tenantId = "t1",
            name = "Puesto 1",
            location = "Centro",
            adminId = "a1",
            assignedSellerId = "s1",
            salesLimit = 500.0,
            baselineSalesLimit = 500.0,
            permittedDrawIdsCsv = "d1"
        )
        val seller = UserEntity(
            id = "s1",
            tenantId = "t1",
            username = "v1",
            passwordHash = "h",
            passwordSalt = "salt",
            twoFactorCode = "123456",
            fullName = "Vendedor",
            role = UserRole.SELLER.name
        )

        val unprinted = ThermalPrinterManager.buildUnprintedOriginalInvoices(
            tickets = listOf(draftRow, emittedUnprintedRow),
            drawsById = mapOf(draw.id to draw),
            boothsById = mapOf(booth.id to booth),
            usersById = mapOf(seller.id to seller),
            filterBoothId = "b1",
            filterSellerId = "s1"
        )
        assertEquals(1, unprinted.size)
        assertEquals("emitted-folio-0001", unprinted.first().folioUuid)
    }

    @Test
    fun escPosAndPlainTextOmitRaffleNameWhenBoothDisablesIt() {
        val enabledReceipt = sampleReceipt(reprintCount = 0).copy(printRaffleNameEnabled = true)
        val disabledReceipt = sampleReceipt(reprintCount = 0).copy(printRaffleNameEnabled = false)

        ThermalTicketPrintStyle.entries.forEach { style ->
            val prefs = SystemPreferences(
                customBrandName = "Marca Fallback Secreta",
                printerConfig = ThermalPrinterConfig(
                    connectionType = PrinterConnectionType.NETWORK_TCP,
                    networkHost = "192.168.1.100",
                    paperRollSize = ThermalRollSize.MM_80,
                    printStyle = style,
                    characterEncoding = "UTF-8"
                )
            )
            val enabledText = String(
                EscPosFormatter.buildTicketEscPosBytes(enabledReceipt, prefs, isOriginal = true),
                Charsets.UTF_8
            )
            val disabledText = String(
                EscPosFormatter.buildTicketEscPosBytes(disabledReceipt, prefs, isOriginal = true),
                Charsets.UTF_8
            )

            assertTrue("Raffle name must print when enabled ($style)", enabledText.contains("LA DIARIA ORO"))
            assertFalse("Raffle name must be omitted when disabled ($style)", disabledText.contains("LA DIARIA ORO", ignoreCase = true))
            assertFalse("Must not fall back to customBrandName when disabled ($style)", disabledText.contains("Marca Fallback Secreta", ignoreCase = true))
            assertFalse("Rifa label must be omitted when disabled ($style)", disabledText.contains("Rifa:") || disabledText.contains("RIFA    :"))
            assertTrue("Booth name must still print when raffle name is disabled ($style)", disabledText.contains("Puesto Central 01"))
            assertTrue("Seller name must still print when raffle name is disabled ($style)", disabledText.contains("María López"))
        }

        val plainPrefs = SystemPreferences(customBrandName = "Marca Fallback Secreta")
        val plainEnabled = com.example.ui.components.ReceiptImageHelper.buildPhysicalThermalPlainText(enabledReceipt, plainPrefs, isOriginal = true)
        val plainDisabled = com.example.ui.components.ReceiptImageHelper.buildPhysicalThermalPlainText(disabledReceipt, plainPrefs, isOriginal = true)
        assertTrue(plainEnabled.contains("RIFA: LA DIARIA ORO"))
        assertFalse(plainDisabled.contains("RIFA:"))
        assertFalse(plainDisabled.contains("LA DIARIA ORO", ignoreCase = true))
        assertFalse(plainDisabled.contains("Marca Fallback Secreta", ignoreCase = true))
        assertTrue(plainDisabled.contains("PUESTO: Puesto Central 01"))
    }
}

