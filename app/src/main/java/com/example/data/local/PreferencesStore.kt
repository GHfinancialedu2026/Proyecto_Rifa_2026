package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "prueba2_system_prefs")

data class SystemPreferences(
    val globalOperationsPaused: Boolean = false,
    val capitalBancaBalance: Double = 25000.0,
    val benefitsReserveBalance: Double = 6500.0,
    val inactivityTimeoutMinutes: Int = 15,
    val customBrandName: String = "Proyecto Rifa",
    val customLogoUri: String = "",
    val customBackgroundUri: String = "",
    val globalPhysicalPrintEnabled: Boolean = true,
    val lastBackupTimestamp: Long = 0L,
    val withdrawalLimit: Double = 5000.0,
    val receiptHeaderText: String = "Comprobante Oficial de Sorteo",
    val receiptFooterText: String = "Conserve su boleto QR para reclamo de premios. Único estado válido.",
    val receiptFontSizeSp: Int = 14,
    val receiptFontFamily: String = "MONO", // MONO, SANS, SERIF, GROTESK, CONDENSED
    val autoCutPrinter: Boolean = true,
    val loyaltyPointsPerTicket: Int = 10,
    val loyaltyRedeemThreshold: Int = 50,
    val lastCachePurgeTs: Long = 0L,
    val lastReindexTs: Long = 0L,
    val lastIntegrityCheckTs: Long = 0L,
    val sellerThemeKey: String = "ROLE_DEFAULT",
    val lastDynamicCapValidationDayKey: String = "",
    val printerConfig: ThermalPrinterConfig = ThermalPrinterConfig()
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val GLOBAL_PAUSED = booleanPreferencesKey("global_paused")
        val CAPITAL_BANCA = doublePreferencesKey("capital_banca")
        val BENEFITS_RESERVE = doublePreferencesKey("benefits_reserve")
        val INACTIVITY_TIMEOUT_MIN = intPreferencesKey("inactivity_timeout_min")
        val BRAND_NAME = stringPreferencesKey("brand_name")
        val LOGO_URI = stringPreferencesKey("logo_uri")
        val BG_URI = stringPreferencesKey("bg_uri")
        val GLOBAL_PRINT_ENABLED = booleanPreferencesKey("global_print_enabled")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_ts")
        val WITHDRAWAL_LIMIT = doublePreferencesKey("withdrawal_limit")
        val RECEIPT_HEADER = stringPreferencesKey("receipt_header")
        val RECEIPT_FOOTER = stringPreferencesKey("receipt_footer")
        val RECEIPT_FONT_SIZE = intPreferencesKey("receipt_font_size")
        val RECEIPT_FONT_FAMILY = stringPreferencesKey("receipt_font_family")
        val AUTO_CUT_PRINTER = booleanPreferencesKey("auto_cut_printer")
        val LOYALTY_PTS_PER_TICKET = intPreferencesKey("loyalty_pts_per_ticket")
        val LOYALTY_REDEEM_THRESHOLD = intPreferencesKey("loyalty_redeem_threshold")
        val LAST_CACHE_PURGE = longPreferencesKey("last_cache_purge")
        val LAST_REINDEX = longPreferencesKey("last_reindex")
        val LAST_INTEGRITY = longPreferencesKey("last_integrity")
        val SELLER_THEME_KEY = stringPreferencesKey("seller_theme_key")
        val LAST_DYNAMIC_CAP_VALIDATION_DAY = stringPreferencesKey("last_dynamic_cap_validation_day")

        // Device-wide Thermal Printer Configuration
        val PRINTER_CONNECTION_TYPE = stringPreferencesKey("printer_connection_type")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_BT_ADDRESS = stringPreferencesKey("printer_bt_address")
        val PRINTER_NET_HOST = stringPreferencesKey("printer_net_host")
        val PRINTER_NET_PORT = intPreferencesKey("printer_net_port")
        val PRINTER_ROLL_TYPE = stringPreferencesKey("printer_roll_type")
        val PRINTER_ROLL_SIZE = stringPreferencesKey("printer_roll_size")
        val PRINTER_DENSITY = stringPreferencesKey("printer_density")
        val PRINTER_PRINT_STYLE = stringPreferencesKey("printer_print_style")
        val PRINTER_LOGO_POSITION = stringPreferencesKey("printer_logo_position")
        val PRINTER_SOLD_ITEM_FONT_SIZE_SP = intPreferencesKey("printer_sold_item_font_size_sp")
        val PRINTER_PRINT_FOOTER = booleanPreferencesKey("printer_print_footer")
        val PRINTER_COPIES = intPreferencesKey("printer_copies")
        val PRINTER_FEED_LINES = intPreferencesKey("printer_feed_lines")
        val PRINTER_PRINT_QR = booleanPreferencesKey("printer_print_qr")
        val PRINTER_PRINT_LOGO = booleanPreferencesKey("printer_print_logo")
        val PRINTER_OPEN_DRAWER = booleanPreferencesKey("printer_open_drawer")
        val PRINTER_AUTO_PRINT_SALE = booleanPreferencesKey("printer_auto_print_sale")
        val PRINTER_CHAR_ENCODING = stringPreferencesKey("printer_char_encoding")
        val PRINTER_TICKET_ID_NOTICE = stringPreferencesKey("printer_ticket_id_notice")
    }

    val preferencesFlow: Flow<SystemPreferences> = context.dataStore.data.map { prefs ->
        val autoCutVal = prefs[Keys.AUTO_CUT_PRINTER] ?: true
        val printerCfg = ThermalPrinterConfig(
            connectionType = PrinterConnectionType.fromKey(prefs[Keys.PRINTER_CONNECTION_TYPE]),
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            bluetoothAddress = prefs[Keys.PRINTER_BT_ADDRESS] ?: "",
            networkHost = prefs[Keys.PRINTER_NET_HOST] ?: "",
            networkPort = (prefs[Keys.PRINTER_NET_PORT] ?: 9100).coerceIn(1, 65535),
            paperRollType = ThermalRollType.fromKey(prefs[Keys.PRINTER_ROLL_TYPE]),
            paperRollSize = ThermalRollSize.fromKey(prefs[Keys.PRINTER_ROLL_SIZE]),
            printDensity = PrinterDensity.fromKey(prefs[Keys.PRINTER_DENSITY]),
            printStyle = ThermalTicketPrintStyle.fromKey(prefs[Keys.PRINTER_PRINT_STYLE]),
            logoPosition = BoothLogoPosition.fromKey(prefs[Keys.PRINTER_LOGO_POSITION]),
            soldItemFontSizeSp = (prefs[Keys.PRINTER_SOLD_ITEM_FONT_SIZE_SP] ?: 18).coerceIn(12, 28),
            printFooter = prefs[Keys.PRINTER_PRINT_FOOTER] ?: true,
            copiesCount = (prefs[Keys.PRINTER_COPIES] ?: 1).coerceIn(1, 3),
            feedLinesAfterPrint = (prefs[Keys.PRINTER_FEED_LINES] ?: 3).coerceIn(0, 10),
            autoCut = autoCutVal,
            printQrCode = prefs[Keys.PRINTER_PRINT_QR] ?: true,
            printLogoHeader = prefs[Keys.PRINTER_PRINT_LOGO] ?: true,
            openCashDrawer = prefs[Keys.PRINTER_OPEN_DRAWER] ?: false,
            autoPrintOnSale = prefs[Keys.PRINTER_AUTO_PRINT_SALE] ?: true,
            characterEncoding = prefs[Keys.PRINTER_CHAR_ENCODING] ?: "CP850",
            ticketIdNoticeText = prefs[Keys.PRINTER_TICKET_ID_NOTICE] ?: ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE
        )
        SystemPreferences(
            globalOperationsPaused = prefs[Keys.GLOBAL_PAUSED] ?: false,
            capitalBancaBalance = prefs[Keys.CAPITAL_BANCA] ?: 25000.0,
            benefitsReserveBalance = prefs[Keys.BENEFITS_RESERVE] ?: 6500.0,
            inactivityTimeoutMinutes = prefs[Keys.INACTIVITY_TIMEOUT_MIN] ?: 15,
            customBrandName = prefs[Keys.BRAND_NAME] ?: "Proyecto Rifa",
            customLogoUri = prefs[Keys.LOGO_URI] ?: "",
            customBackgroundUri = prefs[Keys.BG_URI] ?: "",
            globalPhysicalPrintEnabled = prefs[Keys.GLOBAL_PRINT_ENABLED] ?: true,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TS] ?: 0L,
            withdrawalLimit = prefs[Keys.WITHDRAWAL_LIMIT] ?: 5000.0,
            receiptHeaderText = prefs[Keys.RECEIPT_HEADER] ?: "Comprobante Oficial de Sorteo",
            receiptFooterText = prefs[Keys.RECEIPT_FOOTER] ?: "Conserve su boleto QR para reclamo de premios. Único estado válido.",
            receiptFontSizeSp = (prefs[Keys.RECEIPT_FONT_SIZE] ?: 14).coerceIn(10, 24),
            receiptFontFamily = prefs[Keys.RECEIPT_FONT_FAMILY] ?: "MONO",
            autoCutPrinter = autoCutVal,
            loyaltyPointsPerTicket = prefs[Keys.LOYALTY_PTS_PER_TICKET] ?: 10,
            loyaltyRedeemThreshold = prefs[Keys.LOYALTY_REDEEM_THRESHOLD] ?: 50,
            lastCachePurgeTs = prefs[Keys.LAST_CACHE_PURGE] ?: 0L,
            lastReindexTs = prefs[Keys.LAST_REINDEX] ?: 0L,
            lastIntegrityCheckTs = prefs[Keys.LAST_INTEGRITY] ?: 0L,
            sellerThemeKey = prefs[Keys.SELLER_THEME_KEY] ?: "ROLE_DEFAULT",
            lastDynamicCapValidationDayKey = prefs[Keys.LAST_DYNAMIC_CAP_VALIDATION_DAY] ?: "",
            printerConfig = printerCfg
        )
    }

    suspend fun setGlobalOperationsPaused(paused: Boolean) {
        context.dataStore.edit { it[Keys.GLOBAL_PAUSED] = paused }
    }

    suspend fun updateCapitalBanca(newBalance: Double) {
        context.dataStore.edit { it[Keys.CAPITAL_BANCA] = newBalance.coerceAtLeast(0.0) }
    }

    suspend fun adjustCapitalBanca(delta: Double) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CAPITAL_BANCA] ?: 25000.0
            prefs[Keys.CAPITAL_BANCA] = (current + delta).coerceAtLeast(0.0)
        }
    }

    suspend fun adjustBenefitsReserve(delta: Double) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BENEFITS_RESERVE] ?: 6500.0
            prefs[Keys.BENEFITS_RESERVE] = (current + delta).coerceAtLeast(0.0)
        }
    }

    suspend fun setInactivityTimeout(minutes: Int) {
        context.dataStore.edit { it[Keys.INACTIVITY_TIMEOUT_MIN] = minutes.coerceIn(1, 120) }
    }

    suspend fun updateBranding(brandName: String, logoUri: String, bgUri: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BRAND_NAME] = brandName.ifBlank { "Proyecto Rifa" }
            prefs[Keys.LOGO_URI] = logoUri
            prefs[Keys.BG_URI] = bgUri
        }
    }

    suspend fun setGlobalPhysicalPrint(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GLOBAL_PRINT_ENABLED] = enabled }
    }

    suspend fun recordBackupTimestamp(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_BACKUP_TS] = timestamp }
    }

    suspend fun setWithdrawalLimit(limit: Double) {
        context.dataStore.edit { it[Keys.WITHDRAWAL_LIMIT] = limit.coerceAtLeast(100.0) }
    }

    suspend fun updateReceiptConfig(
        header: String,
        footer: String,
        fontSizeSp: Int,
        fontFamily: String,
        autoCut: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RECEIPT_HEADER] = header.ifBlank { "Comprobante Oficial de Sorteo" }
            prefs[Keys.RECEIPT_FOOTER] = footer.ifBlank { "Conserve su boleto QR." }
            prefs[Keys.RECEIPT_FONT_SIZE] = fontSizeSp.coerceIn(10, 24)
            prefs[Keys.RECEIPT_FONT_FAMILY] = fontFamily
            prefs[Keys.AUTO_CUT_PRINTER] = autoCut
        }
    }

    suspend fun updateThermalPrinterConfig(
        config: ThermalPrinterConfig,
        headerText: String? = null,
        footerText: String? = null,
        fontSizeSp: Int? = null,
        fontFamily: String? = null
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRINTER_CONNECTION_TYPE] = config.connectionType.name
            prefs[Keys.PRINTER_NAME] = config.printerName.trim()
            prefs[Keys.PRINTER_BT_ADDRESS] = config.bluetoothAddress.trim()
            prefs[Keys.PRINTER_NET_HOST] = config.networkHost.trim()
            prefs[Keys.PRINTER_NET_PORT] = config.networkPort.coerceIn(1, 65535)
            prefs[Keys.PRINTER_ROLL_TYPE] = config.paperRollType.name
            prefs[Keys.PRINTER_ROLL_SIZE] = config.paperRollSize.name
            prefs[Keys.PRINTER_DENSITY] = config.printDensity.name
            prefs[Keys.PRINTER_PRINT_STYLE] = config.printStyle.name
            prefs[Keys.PRINTER_LOGO_POSITION] = config.logoPosition.name
            prefs[Keys.PRINTER_SOLD_ITEM_FONT_SIZE_SP] = config.soldItemFontSizeSp.coerceIn(12, 28)
            prefs[Keys.PRINTER_PRINT_FOOTER] = config.printFooter
            prefs[Keys.PRINTER_COPIES] = config.copiesCount.coerceIn(1, 3)
            prefs[Keys.PRINTER_FEED_LINES] = config.feedLinesAfterPrint.coerceIn(0, 10)
            prefs[Keys.AUTO_CUT_PRINTER] = config.autoCut
            prefs[Keys.PRINTER_PRINT_QR] = config.printQrCode
            prefs[Keys.PRINTER_PRINT_LOGO] = config.printLogoHeader
            prefs[Keys.PRINTER_OPEN_DRAWER] = config.openCashDrawer
            prefs[Keys.PRINTER_AUTO_PRINT_SALE] = config.autoPrintOnSale
            prefs[Keys.PRINTER_CHAR_ENCODING] = config.characterEncoding.ifBlank { "CP850" }
            prefs[Keys.PRINTER_TICKET_ID_NOTICE] = config.ticketIdNoticeText.trim()
            if (headerText != null) {
                prefs[Keys.RECEIPT_HEADER] = headerText.trim()
            }
            if (footerText != null) {
                prefs[Keys.RECEIPT_FOOTER] = footerText.trim()
            }
            if (fontSizeSp != null) {
                prefs[Keys.RECEIPT_FONT_SIZE] = fontSizeSp.coerceIn(10, 24)
            }
            if (fontFamily != null) {
                prefs[Keys.RECEIPT_FONT_FAMILY] = ReceiptPrintFont.fromKey(fontFamily).key
            }
        }
    }

    suspend fun updateLoyaltyConfig(pointsPerTicket: Int, redeemThreshold: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LOYALTY_PTS_PER_TICKET] = pointsPerTicket.coerceIn(1, 100)
            prefs[Keys.LOYALTY_REDEEM_THRESHOLD] = redeemThreshold.coerceIn(10, 1000)
        }
    }

    suspend fun recordMaintenanceTimestamps(
        cachePurge: Long? = null,
        reindex: Long? = null,
        integrity: Long? = null
    ) {
        context.dataStore.edit { prefs ->
            if (cachePurge != null) prefs[Keys.LAST_CACHE_PURGE] = cachePurge
            if (reindex != null) prefs[Keys.LAST_REINDEX] = reindex
            if (integrity != null) prefs[Keys.LAST_INTEGRITY] = integrity
        }
    }

    suspend fun setSellerThemeKey(themeKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELLER_THEME_KEY] = themeKey.ifBlank { "ROLE_DEFAULT" }
        }
    }

    suspend fun setLastDynamicCapValidationDayKey(dayKey: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_DYNAMIC_CAP_VALIDATION_DAY] = dayKey.trim()
        }
    }
}
