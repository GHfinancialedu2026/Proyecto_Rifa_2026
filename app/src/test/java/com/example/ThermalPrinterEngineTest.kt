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

        // 1. Only 1 empty line after subtitle (subtitle\n + \n before Sorteo)
        val afterSubtitle = text.substringAfter(subtitle).substringBefore("Sorteo")
        assertEquals(
            "Expected strictly 1 empty line after subtitle",
            2,
            afterSubtitle.count { it == '\n' }
        )

        // 2. 1 empty line after the last sold number (ID line\n + \n before separator)
        val afterLastItem = text.substringAfter(lastUid).substringBefore("-".repeat(48))
        assertEquals(
            "Expected 1 empty line after the last sold number",
            2,
            afterLastItem.count { it == '\n' }
        )

        // 3. 1 empty line between TOTAL line and QR command
        val totalIdx = text.indexOf("TOTAL")
        val qrCmdIdx = text.indexOf("\u001D(k")
        assertTrue("TOTAL and QR must exist", totalIdx >= 0 && qrCmdIdx > totalIdx)
        val betweenTotalAndQr = text.substring(totalIdx, qrCmdIdx)
        assertEquals(
            "Expected 1 empty line between TOTAL and QR code",
            2,
            betweenTotalAndQr.count { it == '\n' }
        )
    }
}



