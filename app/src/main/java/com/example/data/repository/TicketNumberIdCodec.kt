package com.example.data.repository

/**
 * Deterministic encoder/decoder for per-sold-number unique verification IDs (`TicketSaleEntity.id`).
 *
 * Security design:
 * - Each sold number line has its own unique `TicketSaleEntity.id` (UUID) separate from the ticket's
 *   `ticketFolioUuid` and `qrCodeHash`.
 * - The human-readable unique number code (`NUM-XXXX-XXXX`) is NEVER displayed digitally when selling
 *   or browsing tickets/winners. It is printed ONLY on the physical ticket and embedded inside the
 *   ticket's scannable QR payload (`PR1-XXXXXX-YYYYYY|N:15=NUM-XXXX-XXXX,...`).
 * - Manual winner verification requires the winning number's unique ID and explicitly rejects
 *   ticket Folio IDs (`#XXXXXXXX` / UUID) or QR codes (`PR1-...`).
 * - QR-based winner verification extracts and validates the embedded winning number ID directly
 *   from the scanned QR payload.
 */
object TicketNumberIdCodec {

    private const val PREFIX = "NUM"
    private const val PAYLOAD_MARKER = "|N:"

    fun formatSoldNumberUniqueId(ticketSaleId: String): String {
        val hex = cleanAlphanumeric(ticketSaleId)
        val hex8 = hex.take(8).padEnd(8, '0')
        return "$PREFIX-${hex8.substring(0, 4)}-${hex8.substring(4, 8)}"
    }

    fun matchesSoldNumberUniqueId(rawInput: String, ticketSaleId: String): Boolean {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank() || ticketSaleId.isBlank()) return false
        // Reject explicit ticket folio notation (#XXXXXXXX) or QR code notation (PR1-...)
        if (trimmed.startsWith("#") || trimmed.startsWith("PR1-", ignoreCase = true)) {
            return false
        }
        val cleanInput = cleanAlphanumeric(trimmed)
        val cleanSaleId = cleanAlphanumeric(ticketSaleId)
        if (cleanSaleId.isBlank()) return false

        // 1. Full UUID match
        if (cleanInput.length >= 16 && cleanInput == cleanSaleId) {
            return true
        }
        // 2. Formatted NUM-XXXX-XXXX (with or without hyphens/spaces)
        val hex8 = cleanSaleId.take(8).padEnd(8, '0')
        if (cleanInput == "$PREFIX$hex8") {
            return true
        }
        // 3. Raw 8-character hex body matching the formatted code
        if (cleanInput.length == 8 && cleanInput == hex8) {
            return true
        }
        return false
    }

    fun looksLikeTicketQrCode(rawInput: String): Boolean {
        val trimmed = rawInput.trim()
        return trimmed.startsWith("PR1-", ignoreCase = true) ||
            trimmed.startsWith("QR:", ignoreCase = true) ||
            trimmed.contains(PAYLOAD_MARKER, ignoreCase = true)
    }

    fun isTicketFolioOrQrCode(
        rawInput: String,
        folioUuid: String,
        qrCodeHash: String
    ): Boolean {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return false
        if (looksLikeTicketQrCode(trimmed)) return true
        if (qrCodeHash.isNotBlank() && trimmed.equals(qrCodeHash.trim(), ignoreCase = true)) {
            return true
        }
        val cleanFolio = cleanAlphanumeric(folioUuid)
        if (cleanFolio.isBlank()) return false
        val withoutHash = trimmed.removePrefix("#").trim()
        val cleanInput = cleanAlphanumeric(withoutHash)
        if (cleanInput.length < 6) return false
        return cleanInput == cleanFolio ||
            cleanFolio.startsWith(cleanInput) ||
            (trimmed.startsWith("#") && cleanInput == cleanFolio.take(8))
    }

    /**
     * Builds the scannable QR payload that remains 100% compatible with
     * [TicketReplicationEvaluator.extractTicketCodeFromQrPayload] (`PR1-...` prefix) while
     * embedding every sold number's unique ID for QR-based winner verification.
     */
    fun buildQrPayload(
        qrCodeHash: String,
        numberAndSaleIds: List<Pair<String, String>>
    ): String {
        val base = qrCodeHash.trim()
        if (base.isBlank() || numberAndSaleIds.isEmpty()) return base
        val encodedPairs = numberAndSaleIds.joinToString(",") { (num, saleId) ->
            "${num.trim().padStart(2, '0')}=${formatSoldNumberUniqueId(saleId)}"
        }
        return "$base$PAYLOAD_MARKER$encodedPairs"
    }

    fun hasEmbeddedNumberIds(rawQrPayload: String): Boolean {
        return rawQrPayload.contains(PAYLOAD_MARKER, ignoreCase = true)
    }

    fun extractEmbeddedNumberIds(rawQrPayload: String): List<Pair<String, String>> {
        val idx = rawQrPayload.indexOf(PAYLOAD_MARKER, ignoreCase = true)
        if (idx < 0) return emptyList()
        val section = rawQrPayload.substring(idx + PAYLOAD_MARKER.length)
            .substringBefore('|')
            .trim()
        if (section.isBlank()) return emptyList()
        return section.split(",")
            .mapNotNull { entry ->
                val parts = entry.split("=")
                if (parts.size != 2) return@mapNotNull null
                val num = parts[0].trim().padStart(2, '0')
                val code = parts[1].trim().uppercase()
                if (num.isBlank() || code.isBlank()) null else num to code
            }
    }

    /**
     * Validates that [rawQrPayload] contains an embedded sold-number unique ID matching
     * [winningNumber] and one of the authoritative [winningLineIds] stored in the database.
     * Returns the verified formatted ID (`NUM-XXXX-XXXX`) or `null` if absent or mismatched.
     */
    fun extractMatchingWinningNumberIdFromQr(
        rawQrPayload: String,
        winningNumber: String,
        winningLineIds: List<String>
    ): String? {
        if (winningLineIds.isEmpty()) return null
        val targetNum = winningNumber.trim().padStart(2, '0')
        val embedded = extractEmbeddedNumberIds(rawQrPayload)
        if (embedded.isEmpty()) return null
        for ((num, code) in embedded) {
            if (num != targetNum) continue
            val matchedSaleId = winningLineIds.firstOrNull { saleId ->
                matchesSoldNumberUniqueId(code, saleId)
            }
            if (matchedSaleId != null) {
                return formatSoldNumberUniqueId(matchedSaleId)
            }
        }
        return null
    }

    private fun cleanAlphanumeric(value: String): String {
        return value.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }
    }
}
