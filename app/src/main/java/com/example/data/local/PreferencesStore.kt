package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.dataStore by preferencesDataStore(name = "prueba2_system_prefs")

/**
 * Watermark representing the newest unprinted invoice(s) that a user chose to silence on the Sales screen.
 * The alert remains hidden across navigation and app restarts until a brand-new unprinted invoice is generated.
 */
data class UnprintedAlertSilenceWatermark(
    val maxCreatedAt: Long = 0L,
    val silencedFolioUuids: Set<String> = emptySet()
) {
    fun hasNewUnprintedInvoices(currentUnprinted: List<Pair<String, Long>>): Boolean {
        if (currentUnprinted.isEmpty()) return false
        if (maxCreatedAt <= 0L && silencedFolioUuids.isEmpty()) return true
        return currentUnprinted.any { (folioUuid, createdAt) ->
            createdAt > maxCreatedAt || (createdAt == maxCreatedAt && folioUuid !in silencedFolioUuids)
        }
    }

    fun encode(): String {
        val cleanIds = silencedFolioUuids
            .map { it.replace("|", "").replace(",", "").replace(";", "").replace("=", "").trim() }
            .filter { it.isNotEmpty() }
            .take(50)
            .joinToString(",")
        return "$maxCreatedAt|$cleanIds"
    }

    companion object {
        fun decode(raw: String?): UnprintedAlertSilenceWatermark {
            if (raw.isNullOrBlank()) return UnprintedAlertSilenceWatermark()
            val parts = raw.split("|", limit = 2)
            val maxTs = parts.getOrNull(0)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val ids = parts.getOrNull(1)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet()
            return UnprintedAlertSilenceWatermark(
                maxCreatedAt = maxTs,
                silencedFolioUuids = ids
            )
        }

        fun fromCurrentInvoices(currentUnprinted: List<Pair<String, Long>>): UnprintedAlertSilenceWatermark {
            val maxTs = currentUnprinted.maxOfOrNull { it.second } ?: 0L
            val idsAtMax = currentUnprinted
                .filter { it.second == maxTs }
                .map { it.first }
                .toSet()
            return UnprintedAlertSilenceWatermark(
                maxCreatedAt = maxTs,
                silencedFolioUuids = idsAtMax
            )
        }
    }
}

enum class MenuDockPosition(val labelEs: String) {
    BOTTOM("Abajo"),
    TOP("Arriba"),
    LEFT("Izquierda"),
    RIGHT("Derecha");

    val isVertical: Boolean
        get() = this == LEFT || this == RIGHT

    companion object {
        fun fromKey(raw: String?, fallback: MenuDockPosition): MenuDockPosition =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: fallback
    }
}

/**
 * Per-user persisted navigation layout configuration:
 * - [mainMenuDock]: placement of the main app navigation bar/rail (null = automatic responsive default).
 * - [submenuDock]: placement of screen submenus (TOP, BOTTOM, LEFT, RIGHT).
 * - [mainMenuOrder]: custom ordered list of AppSection route keys.
 * - [submenuOrders]: per-screen custom ordered list of submenu item keys.
 */
data class UserMenuLayoutPreferences(
    val mainMenuDock: MenuDockPosition? = null,
    val submenuDock: MenuDockPosition = MenuDockPosition.TOP,
    val mainMenuOrder: List<String> = emptyList(),
    val submenuOrders: Map<String, List<String>> = emptyMap()
) {
    fun encode(): String {
        val mainDockStr = mainMenuDock?.name ?: "AUTO"
        val subDockStr = submenuDock.name
        val mainOrderStr = mainMenuOrder
            .map { sanitizeToken(it) }
            .filter { it.isNotEmpty() }
            .joinToString(",")
        val subOrdersStr = submenuOrders.entries
            .mapNotNull { (screenKey, keys) ->
                val cleanScreen = sanitizeToken(screenKey)
                val cleanKeys = keys.map { sanitizeToken(it) }.filter { it.isNotEmpty() }
                if (cleanScreen.isNotEmpty() && cleanKeys.isNotEmpty()) {
                    "$cleanScreen:${cleanKeys.joinToString(",")}"
                } else null
            }
            .joinToString("~")
        return "$mainDockStr|$subDockStr|$mainOrderStr|$subOrdersStr"
    }

    companion object {
        private fun sanitizeToken(raw: String): String =
            raw.replace("|", "")
                .replace(";", "")
                .replace("=", "")
                .replace("~", "")
                .replace(":", "")
                .replace(",", "")
                .trim()

        fun decode(raw: String?): UserMenuLayoutPreferences {
            if (raw.isNullOrBlank()) return UserMenuLayoutPreferences()
            val parts = raw.split("|", limit = 4)
            val mainDockRaw = parts.getOrNull(0)?.trim().orEmpty()
            val mainDock = if (mainDockRaw.equals("AUTO", ignoreCase = true) || mainDockRaw.isBlank()) {
                null
            } else {
                MenuDockPosition.entries.firstOrNull { it.name.equals(mainDockRaw, ignoreCase = true) }
            }
            val subDock = MenuDockPosition.fromKey(parts.getOrNull(1), MenuDockPosition.TOP)
            val mainOrder = parts.getOrNull(2)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
            val subOrders = LinkedHashMap<String, List<String>>()
            parts.getOrNull(3)
                ?.split("~")
                ?.forEach { entry ->
                    val sep = entry.indexOf(':')
                    if (sep > 0 && sep < entry.length - 1) {
                        val screenKey = entry.substring(0, sep).trim()
                        val keys = entry.substring(sep + 1)
                            .split(",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        if (screenKey.isNotEmpty() && keys.isNotEmpty()) {
                            subOrders[screenKey] = keys
                        }
                    }
                }
            return UserMenuLayoutPreferences(
                mainMenuDock = mainDock,
                submenuDock = subDock,
                mainMenuOrder = mainOrder,
                submenuOrders = subOrders
            )
        }
    }
}

data class SystemPreferences(
    val globalOperationsPaused: Boolean = false,
    val capitalBancaBalance: Double = 0.0,
    val benefitsReserveBalance: Double = 0.0,
    val loanFundBalance: Double = 0.0,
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
    val lastAutoRiskRestrictDayKey: String = "",
    val autoRiskRestrictedPairsCsv: String = "",
    val adminBoothUncollectedCashLimits: Map<String, Double> = emptyMap(),
    val boothSpecificUncollectedCashLimits: Map<String, Double> = emptyMap(),
    val activeSellerBoothSessions: Map<String, String> = emptyMap(),
    val adminProjectionGoals: Map<String, String> = emptyMap(),
    val silencedUnprintedAlertByUser: Map<String, String> = emptyMap(),
    val userMenuLayoutsByUser: Map<String, String> = emptyMap(),
    val printerConfig: ThermalPrinterConfig = ThermalPrinterConfig()
) {
    fun silencedUnprintedAlertWatermarkForUser(userId: String): UnprintedAlertSilenceWatermark =
        UnprintedAlertSilenceWatermark.decode(silencedUnprintedAlertByUser[userId])

    fun menuLayoutForUser(userId: String): UserMenuLayoutPreferences =
        UserMenuLayoutPreferences.decode(userMenuLayoutsByUser[userId])

    fun boothUncollectedLimitForAdmin(adminId: String): Double =
        adminBoothUncollectedCashLimits[adminId] ?: DEFAULT_BOOTH_UNCOLLECTED_CASH_LIMIT

    fun boothUncollectedLimitForBooth(adminId: String, boothId: String): Double =
        boothSpecificUncollectedCashLimits[boothId] ?: boothUncollectedLimitForAdmin(adminId)

    fun projectionGoalForAdmin(adminId: String): com.example.data.repository.AdminProjectionGoalConfig {
        val raw = adminProjectionGoals[adminId] ?: return com.example.data.repository.AdminProjectionGoalConfig()
        val parts = raw.split("|")
        if (parts.size < 4) return com.example.data.repository.AdminProjectionGoalConfig()
        val targetAmt = parts[0].toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val startKey = parts[1].trim()
        val endKey = parts[2].trim()
        val basis = com.example.data.repository.ProjectionGoalBasis.entries
            .firstOrNull { it.name == parts[3].trim() }
            ?: com.example.data.repository.ProjectionGoalBasis.COMMISSION_PAY_ONLY
        return com.example.data.repository.AdminProjectionGoalConfig(
            targetPaymentAmount = targetAmt,
            goalStartDateKey = startKey,
            goalEndDateKey = endKey,
            goalBasis = basis
        )
    }

    companion object {
        const val DEFAULT_BOOTH_UNCOLLECTED_CASH_LIMIT: Double = 5000.0
    }
}

class PreferencesStore(private val context: Context) {
    private object Keys {
        val GLOBAL_PAUSED = booleanPreferencesKey("global_paused")
        val CAPITAL_BANCA = doublePreferencesKey("capital_banca")
        val BENEFITS_RESERVE = doublePreferencesKey("benefits_reserve")
        val LOAN_FUND_BALANCE = doublePreferencesKey("loan_fund_balance")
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
        val LAST_AUTO_RISK_RESTRICT_DAY = stringPreferencesKey("last_auto_risk_restrict_day")
        val AUTO_RISK_RESTRICTED_PAIRS = stringPreferencesKey("auto_risk_restricted_pairs")
        val ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS = stringPreferencesKey("admin_booth_uncollected_cash_limits")
        val BOOTH_SPECIFIC_UNCOLLECTED_CASH_LIMITS = stringPreferencesKey("booth_specific_uncollected_cash_limits")
        val ACTIVE_SELLER_BOOTH_SESSIONS = stringPreferencesKey("active_seller_booth_sessions")
        val ADMIN_PROJECTION_GOALS = stringPreferencesKey("admin_projection_goals")
        val SILENCED_UNPRINTED_ALERT_BY_USER = stringPreferencesKey("silenced_unprinted_alert_by_user")
        val USER_MENU_LAYOUTS_BY_USER = stringPreferencesKey("user_menu_layouts_by_user")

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
        val PRINTER_LOGO_SIZE = stringPreferencesKey("printer_logo_size")
        val PRINTER_LOGO_COLOR_MODE = stringPreferencesKey("printer_logo_color_mode")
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
        val FACTORY_RESET_EPOCH = intPreferencesKey("factory_reset_epoch")
    }

    val preferencesFlow: Flow<SystemPreferences> = context.dataStore.data
        .catch { cause ->
            if (cause is IOException) {
                emit(emptyPreferences())
            } else {
                emit(emptyPreferences())
            }
        }
        .map { prefs ->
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
            logoSize = BoothLogoSize.fromKey(prefs[Keys.PRINTER_LOGO_SIZE]),
            logoColorMode = BoothLogoColorMode.fromKey(prefs[Keys.PRINTER_LOGO_COLOR_MODE]),
            soldItemFontSizeSp = (prefs[Keys.PRINTER_SOLD_ITEM_FONT_SIZE_SP] ?: 18).coerceIn(12, 28),
            printFooter = prefs[Keys.PRINTER_PRINT_FOOTER] ?: true,
            copiesCount = (prefs[Keys.PRINTER_COPIES] ?: 1).coerceIn(1, 3),
            feedLinesAfterPrint = (prefs[Keys.PRINTER_FEED_LINES] ?: 3).coerceIn(0, 10),
            autoCut = autoCutVal,
            printQrCode = ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED,
            printLogoHeader = prefs[Keys.PRINTER_PRINT_LOGO] ?: true,
            openCashDrawer = prefs[Keys.PRINTER_OPEN_DRAWER] ?: false,
            autoPrintOnSale = prefs[Keys.PRINTER_AUTO_PRINT_SALE] ?: true,
            characterEncoding = prefs[Keys.PRINTER_CHAR_ENCODING] ?: "CP850",
            ticketIdNoticeText = prefs[Keys.PRINTER_TICKET_ID_NOTICE] ?: ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE
        )
        SystemPreferences(
            globalOperationsPaused = prefs[Keys.GLOBAL_PAUSED] ?: false,
            capitalBancaBalance = prefs[Keys.CAPITAL_BANCA] ?: 0.0,
            benefitsReserveBalance = prefs[Keys.BENEFITS_RESERVE] ?: 0.0,
            loanFundBalance = prefs[Keys.LOAN_FUND_BALANCE] ?: 0.0,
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
            lastAutoRiskRestrictDayKey = prefs[Keys.LAST_AUTO_RISK_RESTRICT_DAY] ?: "",
            autoRiskRestrictedPairsCsv = prefs[Keys.AUTO_RISK_RESTRICTED_PAIRS] ?: "",
            adminBoothUncollectedCashLimits = parseCashLimitsMap(prefs[Keys.ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS].orEmpty()),
            boothSpecificUncollectedCashLimits = parseCashLimitsMap(prefs[Keys.BOOTH_SPECIFIC_UNCOLLECTED_CASH_LIMITS].orEmpty()),
            activeSellerBoothSessions = parseStringMap(prefs[Keys.ACTIVE_SELLER_BOOTH_SESSIONS].orEmpty()),
            adminProjectionGoals = parseStringMap(prefs[Keys.ADMIN_PROJECTION_GOALS].orEmpty()),
            silencedUnprintedAlertByUser = parseStringMap(prefs[Keys.SILENCED_UNPRINTED_ALERT_BY_USER].orEmpty()),
            userMenuLayoutsByUser = parseStringMap(prefs[Keys.USER_MENU_LAYOUTS_BY_USER].orEmpty()),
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
            val current = prefs[Keys.CAPITAL_BANCA] ?: 0.0
            prefs[Keys.CAPITAL_BANCA] = (current + delta).coerceAtLeast(0.0)
        }
    }

    suspend fun adjustBenefitsReserve(delta: Double) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.BENEFITS_RESERVE] ?: 0.0
            prefs[Keys.BENEFITS_RESERVE] = (current + delta).coerceAtLeast(0.0)
        }
    }

    suspend fun adjustLoanFundBalance(delta: Double): Double {
        var updated = 0.0
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LOAN_FUND_BALANCE] ?: 0.0
            updated = (current + delta).coerceAtLeast(0.0)
            prefs[Keys.LOAN_FUND_BALANCE] = updated
        }
        return updated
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
            prefs[Keys.PRINTER_LOGO_SIZE] = config.logoSize.name
            prefs[Keys.PRINTER_LOGO_COLOR_MODE] = config.logoColorMode.name
            prefs[Keys.PRINTER_SOLD_ITEM_FONT_SIZE_SP] = config.soldItemFontSizeSp.coerceIn(12, 28)
            prefs[Keys.PRINTER_PRINT_FOOTER] = config.printFooter
            prefs[Keys.PRINTER_COPIES] = config.copiesCount.coerceIn(1, 3)
            prefs[Keys.PRINTER_FEED_LINES] = config.feedLinesAfterPrint.coerceIn(0, 10)
            prefs[Keys.AUTO_CUT_PRINTER] = config.autoCut
            prefs[Keys.PRINTER_PRINT_QR] = ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED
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

    suspend fun recordAutoRiskRestrictionRun(dayKey: String, restrictedPairsCsv: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_AUTO_RISK_RESTRICT_DAY] = dayKey.trim()
            prefs[Keys.AUTO_RISK_RESTRICTED_PAIRS] = restrictedPairsCsv
        }
    }

    suspend fun setAdminBoothUncollectedCashLimit(adminId: String, limit: Double) {
        val cleanId = adminId.trim()
        if (cleanId.isEmpty()) return
        val safeLimit = limit.coerceAtLeast(1.0)
        context.dataStore.edit { prefs ->
            val current = parseCashLimitsMap(prefs[Keys.ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS].orEmpty()).toMutableMap()
            current[cleanId] = safeLimit
            prefs[Keys.ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS] = serializeCashLimitsMap(current)
        }
    }

    suspend fun updateAdminAndBoothUncollectedCashLimits(
        adminId: String,
        defaultLimit: Double,
        boothOverrides: Map<String, Double?>
    ) {
        val cleanId = adminId.trim()
        if (cleanId.isEmpty()) return
        val safeDefault = defaultLimit.coerceAtLeast(1.0)
        context.dataStore.edit { prefs ->
            val adminMap = parseCashLimitsMap(prefs[Keys.ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS].orEmpty()).toMutableMap()
            adminMap[cleanId] = safeDefault
            prefs[Keys.ADMIN_BOOTH_UNCOLLECTED_CASH_LIMITS] = serializeCashLimitsMap(adminMap)

            val boothMap = parseCashLimitsMap(prefs[Keys.BOOTH_SPECIFIC_UNCOLLECTED_CASH_LIMITS].orEmpty()).toMutableMap()
            boothOverrides.forEach { (boothId, customLimit) ->
                val cleanBoothId = boothId.trim()
                if (cleanBoothId.isNotEmpty()) {
                    if (customLimit != null && customLimit >= 1.0) {
                        boothMap[cleanBoothId] = customLimit
                    } else {
                        boothMap.remove(cleanBoothId)
                    }
                }
            }
            prefs[Keys.BOOTH_SPECIFIC_UNCOLLECTED_CASH_LIMITS] = serializeCashLimitsMap(boothMap)
        }
    }

    private fun parseCashLimitsMap(raw: String): Map<String, Double> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, Double>()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0 && idx < entry.length - 1) {
                val id = entry.substring(0, idx).trim()
                val amount = entry.substring(idx + 1).trim().toDoubleOrNull()
                if (id.isNotEmpty() && amount != null && amount >= 1.0) {
                    result[id] = amount
                }
            }
        }
        return result
    }

    suspend fun setActiveSellerBoothSession(boothId: String, sellerId: String) {
        val cleanBooth = boothId.trim()
        val cleanSeller = sellerId.trim()
        if (cleanBooth.isEmpty() || cleanSeller.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.ACTIVE_SELLER_BOOTH_SESSIONS].orEmpty()).toMutableMap()
            current[cleanBooth] = cleanSeller
            prefs[Keys.ACTIVE_SELLER_BOOTH_SESSIONS] = serializeStringMap(current)
        }
    }

    suspend fun clearActiveSellerBoothSessionForSeller(sellerId: String) {
        val cleanSeller = sellerId.trim()
        if (cleanSeller.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.ACTIVE_SELLER_BOOTH_SESSIONS].orEmpty()).toMutableMap()
            val updated = current.filterValues { it != cleanSeller }
            prefs[Keys.ACTIVE_SELLER_BOOTH_SESSIONS] = serializeStringMap(updated)
        }
    }

    suspend fun saveAdminProjectionGoal(
        adminId: String,
        goal: com.example.data.repository.AdminProjectionGoalConfig
    ) {
        val cleanId = adminId.trim()
        if (cleanId.isEmpty()) return
        val encoded = "${"%.2f".format(java.util.Locale.US, goal.targetPaymentAmount.coerceAtLeast(0.0))}|" +
            "${goal.goalStartDateKey.trim()}|" +
            "${goal.goalEndDateKey.trim()}|" +
            goal.goalBasis.name
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.ADMIN_PROJECTION_GOALS].orEmpty()).toMutableMap()
            if (goal.targetPaymentAmount <= 0.005) {
                current.remove(cleanId)
            } else {
                current[cleanId] = encoded
            }
            prefs[Keys.ADMIN_PROJECTION_GOALS] = serializeStringMap(current)
        }
    }

    suspend fun setSilencedUnprintedAlertWatermark(
        userId: String,
        watermark: UnprintedAlertSilenceWatermark
    ) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.SILENCED_UNPRINTED_ALERT_BY_USER].orEmpty()).toMutableMap()
            if (watermark.maxCreatedAt <= 0L && watermark.silencedFolioUuids.isEmpty()) {
                current.remove(cleanId)
            } else {
                current[cleanId] = watermark.encode()
            }
            prefs[Keys.SILENCED_UNPRINTED_ALERT_BY_USER] = serializeStringMap(current)
        }
    }

    suspend fun saveUserMenuLayout(
        userId: String,
        layout: UserMenuLayoutPreferences
    ) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.USER_MENU_LAYOUTS_BY_USER].orEmpty()).toMutableMap()
            current[cleanId] = layout.encode()
            prefs[Keys.USER_MENU_LAYOUTS_BY_USER] = serializeStringMap(current)
        }
    }

    suspend fun resetUserMenuLayout(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = parseStringMap(prefs[Keys.USER_MENU_LAYOUTS_BY_USER].orEmpty()).toMutableMap()
            current.remove(cleanId)
            prefs[Keys.USER_MENU_LAYOUTS_BY_USER] = serializeStringMap(current)
        }
    }

    private fun parseStringMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        raw.split(";").forEach { entry ->
            val idx = entry.indexOf('=')
            if (idx > 0 && idx < entry.length - 1) {
                val key = entry.substring(0, idx).trim()
                val value = entry.substring(idx + 1).trim()
                if (key.isNotEmpty() && value.isNotEmpty()) {
                    result[key] = value
                }
            }
        }
        return result
    }

    private fun serializeStringMap(map: Map<String, String>): String =
        map.entries.joinToString(";") { (k, v) ->
            "${k.replace(";", "").replace("=", "")}=${v.replace(";", "").replace("=", "")}"
        }

    private fun serializeCashLimitsMap(map: Map<String, Double>): String =
        map.entries.joinToString(";") { (id, amount) ->
            "${id.replace(";", "").replace("=", "")}=${"%.2f".format(java.util.Locale.US, amount)}"
        }

    suspend fun getFactoryResetEpoch(): Int =
        context.dataStore.data
            .catch { emit(emptyPreferences()) }
            .first()[Keys.FACTORY_RESET_EPOCH] ?: 0

    suspend fun resetAllPreferencesToFactory(epoch: Int) {
        context.dataStore.edit { prefs ->
            prefs.clear()
            prefs[Keys.FACTORY_RESET_EPOCH] = epoch
        }
    }

    companion object {
        const val CURRENT_FACTORY_RESET_EPOCH: Int = 2
    }
}
