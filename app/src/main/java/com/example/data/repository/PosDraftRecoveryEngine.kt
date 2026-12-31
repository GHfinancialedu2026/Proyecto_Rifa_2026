package com.example.data.repository

import com.example.data.local.PaymentMethod
import com.example.data.local.TicketSaleEntity
import java.util.TimeZone

/**
 * Snapshot of an interrupted, unfinalized POS sale (`isPosDraft == true`) persisted in Room
 * that can be automatically restored when the seller reopens the POS screen.
 */
data class RecoveredPosDraft(
    val folioUuid: String,
    val drawId: String,
    val lines: List<TicketSaleEntity>,
    val totalAmount: Double,
    val paymentMethod: PaymentMethod,
    val customerId: String?,
    val customerNameEnc: String,
    val customerPhoneEnc: String,
    val isLoyaltyFreeTicket: Boolean,
    val lastUpdatedAt: Long
)

/**
 * Resolution output distinguishing a live recoverable draft from stale/expired drafts
 * (from previous dates or draws that closed while the app was closed).
 */
data class PosDraftRecoveryResult(
    val recoverableDraft: RecoveredPosDraft?,
    val expiredDraftFolios: List<String>,
    val expiredTodayDrawIds: List<String>
)

object PosDraftRecoveryEngine {

    fun resolve(
        tickets: List<TicketSaleEntity>,
        sellerId: String,
        boothId: String,
        todayDateKey: String,
        openAuthorizedDrawIds: Set<String>,
        timeZone: TimeZone = TimeZone.getDefault(),
        ignoredFolios: Set<String> = emptySet()
    ): PosDraftRecoveryResult {
        if (sellerId.isBlank() || boothId.isBlank()) {
            return PosDraftRecoveryResult(null, emptyList(), emptyList())
        }

        val sellerDraftsByFolio = tickets
            .filter { t ->
                t.isPosDraft &&
                    !t.isVoided &&
                    t.sellerId == sellerId &&
                    t.boothId == boothId &&
                    t.ticketFolioUuid.isNotBlank() &&
                    t.ticketFolioUuid !in ignoredFolios
            }
            .groupBy { it.ticketFolioUuid }

        if (sellerDraftsByFolio.isEmpty()) {
            return PosDraftRecoveryResult(null, emptyList(), emptyList())
        }

        val recoverableCandidates = mutableListOf<RecoveredPosDraft>()
        val expiredFolios = mutableListOf<String>()
        val expiredTodayDraws = linkedSetOf<String>()

        sellerDraftsByFolio.forEach { (folioUuid, rows) ->
            val sorted = rows.sortedBy { it.createdAt }
            val latest = sorted.last()
            val draftDayKey = DailyDrawRegistryBuilder.dayKeyOf(latest.createdAt, timeZone)
            val isToday = draftDayKey == todayDateKey
            val isDrawStillOpen = latest.drawId in openAuthorizedDrawIds

            if (isToday && isDrawStillOpen) {
                recoverableCandidates.add(
                    RecoveredPosDraft(
                        folioUuid = folioUuid,
                        drawId = latest.drawId,
                        lines = sorted,
                        totalAmount = sorted.sumOf { it.amount },
                        paymentMethod = latest.paymentEnum,
                        customerId = latest.customerId?.takeIf { it.isNotBlank() },
                        customerNameEnc = latest.customerNameEnc,
                        customerPhoneEnc = latest.customerPhoneEnc,
                        isLoyaltyFreeTicket = latest.isLoyaltyFreeTicket,
                        lastUpdatedAt = latest.createdAt
                    )
                )
            } else {
                expiredFolios.add(folioUuid)
                if (isToday) {
                    expiredTodayDraws.add(latest.drawId)
                }
            }
        }

        val selectedDraft = recoverableCandidates.maxByOrNull { it.lastUpdatedAt }
        return PosDraftRecoveryResult(
            recoverableDraft = selectedDraft,
            expiredDraftFolios = expiredFolios,
            expiredTodayDrawIds = expiredTodayDraws.toList()
        )
    }
}
