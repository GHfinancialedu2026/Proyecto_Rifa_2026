package com.example.data.repository

import com.example.data.local.AdminBoothMessageEntity
import com.example.data.local.BoothEntity
import com.example.data.local.RotatorBoothAssignmentEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import java.util.TimeZone

/**
 * Pure scoping, targeting, priority-filtering, and read-receipt engine for
 * Administrator-to-Booth/Seller messages & orientations.
 *
 * Isolation Guarantees:
 * - Each Administrator can only target booths they manage within their tenant.
 * - Each Seller/Rotator ONLY sees messages sent by their assigned Administrator(s)
 *   and targeted either to all of that Admin's booths or specifically to a booth
 *   assigned to that Seller/Rotator.
 */
object AdminBoothMessagingEngine {

    fun resolveAdminOwnedBooths(
        admin: UserEntity,
        allBooths: List<BoothEntity>
    ): List<BoothEntity> {
        return allBooths
            .filter { it.tenantId == admin.tenantId && it.adminId == admin.id }
            .sortedBy { it.name.lowercase() }
    }

    fun resolveExpectedRecipientCount(
        message: AdminBoothMessageEntity,
        adminBooths: List<BoothEntity>,
        tenantUsers: List<UserEntity>
    ): Int {
        val relevantBooths = if (message.targetAllBooths) {
            adminBooths
        } else {
            val ids = message.targetBoothIds
            adminBooths.filter { it.id in ids }
        }
        val assignedSellerIds = relevantBooths
            .map { it.assignedSellerId }
            .filter { it.isNotBlank() }
            .toMutableSet()

        if (message.targetAllBooths) {
            tenantUsers
                .filter {
                    it.tenantId == message.tenantId &&
                        it.roleEnum.isStandardSeller &&
                        it.isActive &&
                        (it.administratorId == message.adminId || it.createdByUserId == message.adminId)
                }
                .forEach { assignedSellerIds.add(it.id) }
        }
        return assignedSellerIds.size
    }

    fun resolveAssignedAdminIdsForSeller(
        seller: UserEntity,
        tenantBooths: List<BoothEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Set<String> {
        val adminIds = linkedSetOf<String>()
        if (seller.administratorId.isNotBlank()) {
            adminIds.add(seller.administratorId)
        }
        if (seller.roleEnum == UserRole.SELLER) {
            tenantBooths
                .filter {
                    it.tenantId == seller.tenantId &&
                        (it.assignedSellerId == seller.id ||
                            (seller.assignedBoothId.isNotBlank() && it.id == seller.assignedBoothId))
                }
                .forEach { booth ->
                    if (booth.adminId.isNotBlank()) adminIds.add(booth.adminId)
                }
        } else if (seller.roleEnum == UserRole.ROTATOR) {
            val todayKey = RotatorAssignmentEngine.dayKeyOf(serverNowMillis, timeZone)
            rotatorAssignments
                .filter {
                    it.tenantId == seller.tenantId &&
                        it.rotatorId == seller.id &&
                        it.isActiveStatus &&
                        todayKey >= it.startDateKey &&
                        todayKey <= it.endDateKey
                }
                .forEach { assignment ->
                    if (assignment.adminId.isNotBlank()) adminIds.add(assignment.adminId)
                }
        }
        return adminIds
    }

    fun resolveRelevantBoothIdsForSeller(
        seller: UserEntity,
        tenantBooths: List<BoothEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Set<String> {
        val boothIds = linkedSetOf<String>()
        if (seller.roleEnum == UserRole.SELLER) {
            if (seller.assignedBoothId.isNotBlank()) {
                boothIds.add(seller.assignedBoothId)
            }
            tenantBooths
                .filter { it.tenantId == seller.tenantId && it.assignedSellerId == seller.id }
                .forEach { boothIds.add(it.id) }
        } else if (seller.roleEnum == UserRole.ROTATOR) {
            val todayKey = RotatorAssignmentEngine.dayKeyOf(serverNowMillis, timeZone)
            rotatorAssignments
                .filter {
                    it.tenantId == seller.tenantId &&
                        it.rotatorId == seller.id &&
                        it.isActiveStatus &&
                        todayKey >= it.startDateKey &&
                        todayKey <= it.endDateKey
                }
                .forEach { boothIds.add(it.boothId) }
        }
        return boothIds
    }

    /**
     * Returns all messages & orientations from the seller/rotator's assigned Administrator(s)
     * that apply to their assigned booth(s) or to all booths of that Administrator.
     */
    fun messagesForSeller(
        seller: UserEntity,
        allMessages: List<AdminBoothMessageEntity>,
        tenantBooths: List<BoothEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<AdminBoothMessageEntity> {
        if (!seller.roleEnum.isStandardSeller) return emptyList()
        val assignedAdminIds = resolveAssignedAdminIdsForSeller(
            seller = seller,
            tenantBooths = tenantBooths,
            rotatorAssignments = rotatorAssignments,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        if (assignedAdminIds.isEmpty()) return emptyList()

        val relevantBoothIds = resolveRelevantBoothIdsForSeller(
            seller = seller,
            tenantBooths = tenantBooths,
            rotatorAssignments = rotatorAssignments,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        return allMessages
            .filter { msg ->
                msg.tenantId == seller.tenantId &&
                    msg.adminId in assignedAdminIds &&
                    (msg.targetAllBooths || msg.targetBoothIds.any { it in relevantBoothIds })
            }
            .sortedByDescending { it.createdAt }
    }

    /**
     * Returns unread priority messages that must be displayed as top priority to the seller/rotator.
     */
    fun unreadPriorityMessagesForSeller(
        seller: UserEntity,
        allMessages: List<AdminBoothMessageEntity>,
        tenantBooths: List<BoothEntity>,
        rotatorAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<AdminBoothMessageEntity> {
        return messagesForSeller(
            seller = seller,
            allMessages = allMessages,
            tenantBooths = tenantBooths,
            rotatorAssignments = rotatorAssignments,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        ).filter { it.isPriority && !it.isAcknowledgedBy(seller.id) }
    }

    fun messagesSentByAdmin(
        admin: UserEntity,
        allMessages: List<AdminBoothMessageEntity>
    ): List<AdminBoothMessageEntity> {
        return allMessages
            .filter { it.tenantId == admin.tenantId && it.adminId == admin.id }
            .sortedByDescending { it.createdAt }
    }

    fun appendAcknowledgment(
        message: AdminBoothMessageEntity,
        user: UserEntity,
        acknowledgedAt: Long
    ): AdminBoothMessageEntity {
        if (message.isAcknowledgedBy(user.id)) return message
        val updatedIds = (message.acknowledgedUserIds + user.id).joinToString(",")
        val safeName = user.fullName.replace("|", " ").replace(";", " ").trim()
        val newEntry = "${user.id}|$safeName|$acknowledgedAt"
        val updatedDetails = if (message.acknowledgedDetailsCsv.isBlank()) {
            newEntry
        } else {
            "${message.acknowledgedDetailsCsv};$newEntry"
        }
        return message.copy(
            acknowledgedByUserIdsCsv = updatedIds,
            acknowledgedDetailsCsv = updatedDetails
        )
    }
}
