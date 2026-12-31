package com.example

import com.example.data.local.AdminBoothMessageEntity
import com.example.data.local.AdminMessageCategory
import com.example.data.local.BoothEntity
import com.example.data.local.RotatorBoothAssignmentEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.AdminBoothMessagingEngine
import com.example.data.repository.RotatorAssignmentEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class AdminBoothMessagingEngineTest {

    private val tz = TimeZone.getTimeZone("America/Managua")
    private val nowMillis = 1_760_000_000_000L

    private fun user(
        id: String,
        role: UserRole,
        fullName: String = id,
        tenantId: String = "tenant-1",
        adminId: String = "",
        boothId: String = ""
    ) = UserEntity(
        id = id,
        tenantId = tenantId,
        username = id,
        passwordHash = "hash",
        passwordSalt = "salt",
        twoFactorCode = "000000",
        fullName = fullName,
        role = role.name,
        administratorId = adminId,
        assignedBoothId = boothId
    )

    private fun booth(
        id: String,
        name: String,
        adminId: String,
        sellerId: String,
        tenantId: String = "tenant-1"
    ) = BoothEntity(
        id = id,
        tenantId = tenantId,
        name = name,
        location = "Centro",
        assignedSellerId = sellerId,
        adminId = adminId,
        salesLimit = 5000.0,
        baselineSalesLimit = 5000.0,
        permittedDrawIdsCsv = "",
        drawSalesLimitsCsv = ""
    )

    @Test
    fun broadcastMessageReachesOnlySellersAssignedToThatAdministrator() {
        val adminA = user("admin-A", UserRole.ADMINISTRATOR, "Admin A")
        val adminB = user("admin-B", UserRole.ADMINISTRATOR, "Admin B")
        val sellerA1 = user("seller-A1", UserRole.SELLER, "Vendedor A1", adminId = "admin-A", boothId = "booth-A1")
        val sellerA2 = user("seller-A2", UserRole.SELLER, "Vendedor A2", adminId = "admin-A", boothId = "booth-A2")
        val sellerB1 = user("seller-B1", UserRole.SELLER, "Vendedor B1", adminId = "admin-B", boothId = "booth-B1")

        val booths = listOf(
            booth("booth-A1", "Puesto Norte", "admin-A", "seller-A1"),
            booth("booth-A2", "Puesto Sur", "admin-A", "seller-A2"),
            booth("booth-B1", "Puesto Oeste", "admin-B", "seller-B1")
        )

        val msgFromA = AdminBoothMessageEntity(
            id = "msg-1",
            tenantId = "tenant-1",
            adminId = adminA.id,
            adminName = adminA.fullName,
            title = "Orientación de Cierre",
            body = "Reportar caja 15 minutos antes del cierre.",
            category = AdminMessageCategory.ORIENTACION.name,
            isPriority = true,
            targetAllBooths = true,
            targetBoothIdsCsv = "",
            targetBoothNamesSummary = "Todos los puestos (2)",
            createdAt = nowMillis
        )

        val ownedByA = AdminBoothMessagingEngine.resolveAdminOwnedBooths(adminA, booths)
        assertEquals(listOf("booth-A1", "booth-A2"), ownedByA.map { it.id })
        assertEquals(0, AdminBoothMessagingEngine.messagesSentByAdmin(adminB, listOf(msgFromA)).size)
        assertEquals(1, AdminBoothMessagingEngine.messagesSentByAdmin(adminA, listOf(msgFromA)).size)

        assertEquals(1, AdminBoothMessagingEngine.messagesForSeller(sellerA1, listOf(msgFromA), booths).size)
        assertEquals(1, AdminBoothMessagingEngine.messagesForSeller(sellerA2, listOf(msgFromA), booths).size)
        assertEquals(0, AdminBoothMessagingEngine.messagesForSeller(sellerB1, listOf(msgFromA), booths).size)

        // Priority unread queue immediately contains the message for Admin A's sellers only
        assertEquals(1, AdminBoothMessagingEngine.unreadPriorityMessagesForSeller(sellerA1, listOf(msgFromA), booths).size)
        assertEquals(0, AdminBoothMessagingEngine.unreadPriorityMessagesForSeller(sellerB1, listOf(msgFromA), booths).size)
    }

    @Test
    fun specificBoothTargetReachesOnlySelectedBoothSeller() {
        val sellerA1 = user("seller-A1", UserRole.SELLER, "Vendedor A1", adminId = "admin-A", boothId = "booth-A1")
        val sellerA2 = user("seller-A2", UserRole.SELLER, "Vendedor A2", adminId = "admin-A", boothId = "booth-A2")
        val booths = listOf(
            booth("booth-A1", "Puesto Norte", "admin-A", "seller-A1"),
            booth("booth-A2", "Puesto Sur", "admin-A", "seller-A2")
        )

        val targetedMsg = AdminBoothMessageEntity(
            id = "msg-target",
            tenantId = "tenant-1",
            adminId = "admin-A",
            adminName = "Admin A",
            title = "Cambio de Rollo",
            body = "Retirar rollo térmico en oficina.",
            category = AdminMessageCategory.URGENTE.name,
            isPriority = true,
            targetAllBooths = false,
            targetBoothIdsCsv = "booth-A1",
            targetBoothNamesSummary = "Puesto Norte",
            createdAt = nowMillis
        )

        assertEquals(1, AdminBoothMessagingEngine.messagesForSeller(sellerA1, listOf(targetedMsg), booths).size)
        assertEquals(0, AdminBoothMessagingEngine.messagesForSeller(sellerA2, listOf(targetedMsg), booths).size)
    }

    @Test
    fun acknowledgmentRemovesFromUnreadPriorityAndIsIdempotent() {
        val seller = user("seller-A1", UserRole.SELLER, "María López", adminId = "admin-A", boothId = "booth-A1")
        val booths = listOf(booth("booth-A1", "Puesto Norte", "admin-A", "seller-A1"))

        val original = AdminBoothMessageEntity(
            id = "msg-ack",
            tenantId = "tenant-1",
            adminId = "admin-A",
            adminName = "Admin A",
            title = "Regla Nueva",
            body = "Verificar boletos antes de imprimir.",
            category = AdminMessageCategory.AVISO_OPERATIVO.name,
            isPriority = true,
            targetAllBooths = true,
            targetBoothIdsCsv = "",
            targetBoothNamesSummary = "Todos los puestos (1)",
            createdAt = nowMillis
        )

        assertFalse(original.isAcknowledgedBy(seller.id))
        assertEquals(1, AdminBoothMessagingEngine.unreadPriorityMessagesForSeller(seller, listOf(original), booths).size)

        val acknowledged = AdminBoothMessagingEngine.appendAcknowledgment(original, seller, nowMillis + 5_000L)
        assertTrue(acknowledged.isAcknowledgedBy(seller.id))
        assertEquals(1, acknowledged.acknowledgedUserIds.size)
        assertEquals("María López", acknowledged.readReceipts.first().userName)

        // Calling acknowledge twice must not duplicate receipts
        val acknowledgedTwice = AdminBoothMessagingEngine.appendAcknowledgment(acknowledged, seller, nowMillis + 9_000L)
        assertEquals(1, acknowledgedTwice.acknowledgedUserIds.size)
        assertEquals(1, acknowledgedTwice.readReceipts.size)

        // Still appears in history, no longer in unread priority popup queue
        assertEquals(1, AdminBoothMessagingEngine.messagesForSeller(seller, listOf(acknowledgedTwice), booths).size)
        assertEquals(0, AdminBoothMessagingEngine.unreadPriorityMessagesForSeller(seller, listOf(acknowledgedTwice), booths).size)
    }

    @Test
    fun rotatorReceivesPriorityMessagesForActivelyAssignedBooth() {
        val todayKey = RotatorAssignmentEngine.dayKeyOf(nowMillis, tz)
        val rotator = user("rot-1", UserRole.ROTATOR, "Rotador 1", adminId = "admin-A")
        val booths = listOf(
            booth("booth-A1", "Puesto Norte", "admin-A", "seller-A1"),
            booth("booth-A2", "Puesto Sur", "admin-A", "seller-A2")
        )
        val assignment = RotatorBoothAssignmentEntity(
            id = "asgn-1",
            tenantId = "tenant-1",
            adminId = "admin-A",
            adminName = "Admin A",
            boothId = "booth-A1",
            boothName = "Puesto Norte",
            previousSellerId = "seller-A1",
            previousSellerName = "Vendedor A1",
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            allDraws = true,
            targetDrawIdsCsv = "",
            targetDrawNames = "Todos",
            startDateKey = todayKey,
            endDateKey = todayKey,
            status = RotatorBoothAssignmentEntity.STATUS_ACTIVE,
            createdAt = nowMillis - 1000L
        )
        val msgForBoothA1 = AdminBoothMessageEntity(
            id = "msg-rot-1",
            tenantId = "tenant-1",
            adminId = "admin-A",
            adminName = "Admin A",
            title = "Instrucción Puesto Norte",
            body = "Confirmar efectivo inicial.",
            category = AdminMessageCategory.ORIENTACION.name,
            isPriority = true,
            targetAllBooths = false,
            targetBoothIdsCsv = "booth-A1",
            targetBoothNamesSummary = "Puesto Norte",
            createdAt = nowMillis
        )
        val msgForBoothA2 = msgForBoothA1.copy(
            id = "msg-rot-2",
            targetBoothIdsCsv = "booth-A2",
            targetBoothNamesSummary = "Puesto Sur"
        )

        val visible = AdminBoothMessagingEngine.messagesForSeller(
            seller = rotator,
            allMessages = listOf(msgForBoothA1, msgForBoothA2),
            tenantBooths = booths,
            rotatorAssignments = listOf(assignment),
            serverNowMillis = nowMillis,
            timeZone = tz
        )
        assertEquals(listOf("msg-rot-1"), visible.map { it.id })
    }
}
