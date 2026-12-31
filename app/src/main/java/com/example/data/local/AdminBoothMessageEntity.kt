package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class AdminMessageCategory(val labelEs: String) {
    ORIENTACION("Orientación"),
    AVISO_OPERATIVO("Aviso Operativo"),
    URGENTE("Urgente")
}

data class MessageReadReceipt(
    val userId: String,
    val userName: String,
    val acknowledgedAt: Long
)

/**
 * Direct priority messages and orientations sent by an Administrator to their assigned booths/sellers.
 * Supports targeting all booths managed by the Administrator or a chosen subset of booths,
 * with per-seller read/acknowledgment tracking so each assigned seller sees unread messages as priority.
 */
@Entity(tableName = "admin_booth_messages")
data class AdminBoothMessageEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val adminName: String,
    val targetAllBooths: Boolean = true,
    val targetBoothIdsCsv: String = "",
    val targetBoothNamesSummary: String = "",
    val title: String,
    val body: String,
    val category: String = AdminMessageCategory.ORIENTACION.name,
    val isPriority: Boolean = true,
    val acknowledgedByUserIdsCsv: String = "",
    val acknowledgedDetailsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: AdminMessageCategory
        get() = AdminMessageCategory.entries.firstOrNull { it.name == category }
            ?: AdminMessageCategory.ORIENTACION

    val targetBoothIds: Set<String>
        get() = targetBoothIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    val acknowledgedUserIds: Set<String>
        get() = acknowledgedByUserIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    val readReceipts: List<MessageReadReceipt>
        get() = acknowledgedDetailsCsv
            .split(";")
            .mapNotNull { token ->
                val parts = token.split("|")
                if (parts.size < 3) return@mapNotNull null
                val uid = parts[0].trim()
                val name = parts[1].trim()
                val ts = parts[2].trim().toLongOrNull() ?: 0L
                if (uid.isEmpty()) null else MessageReadReceipt(uid, name, ts)
            }
            .sortedByDescending { it.acknowledgedAt }

    fun isAcknowledgedBy(userId: String): Boolean {
        if (userId.isBlank()) return false
        return userId in acknowledgedUserIds
    }
}
