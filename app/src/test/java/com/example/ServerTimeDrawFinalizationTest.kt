package com.example

import com.example.data.local.DrawEntity
import com.example.data.repository.DrawLiveStatus
import com.example.data.repository.FinishedDrawSnapshotBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.ServerClockState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ServerTimeDrawFinalizationTest {

    private val utcTz: TimeZone = TimeZone.getTimeZone("UTC")

    private fun utcMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utcTz).apply {
            clear()
            set(year, month - 1, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun sampleDraw(cutoff: String = "15:00"): DrawEntity = DrawEntity(
        id = "draw_tarde",
        tenantId = "TENANT_INTERNAL",
        name = "Tarde",
        cutoffTime = cutoff,
        colorHex = 0xFF0F766EL,
        payoutMultiplier = 80.0
    )

    @Test
    fun unsyncedClock_neverFinalizesDrawUsingLocalDeviceTime() {
        val draw = sampleDraw(cutoff = "00:01") // Always past cutoff on local device clock
        val unsyncedClock = ServerClockState(
            anchorServerMillis = 0L,
            anchorElapsedRealtimeMs = 0L,
            isSyncedWithServer = false,
            authoritativeTimeZoneId = "UTC"
        )

        assertFalse(
            "Draw must NOT finalize by cutoff when internet server time is not verified",
            RestrictedNumberValidator.isDrawFinalizedByServerTime(draw, unsyncedClock, nowElapsedRealtimeMs = 100_000L)
        )
        assertTrue(
            "Draw must remain open when internet server time is not verified",
            RestrictedNumberValidator.isDrawSellingOpenByServerClock(draw, unsyncedClock, nowElapsedRealtimeMs = 100_000L)
        )
        assertEquals(
            DrawLiveStatus.ACTIVE,
            RestrictedNumberValidator.computeDrawLiveStatusWithServerClock(draw, unsyncedClock, nowElapsedRealtimeMs = 100_000L)
        )
    }

    @Test
    fun syncedInternetServerTime_beforeCutoff_ignoresManipulatedLocalClockAhead() {
        val draw = sampleDraw(cutoff = "15:00")
        val internetServerTime = utcMillis(2026, 12, 4, 14, 10) // 14:10 UTC (50 min before 15:00)
        val manipulatedLocalDeviceTime = utcMillis(2026, 12, 4, 18, 30) // Local phone moved 4h20m AHEAD past cutoff
        val anchorElapsed = 50_000L

        val syncedClock = ServerClockState(
            anchorServerMillis = internetServerTime,
            anchorElapsedRealtimeMs = anchorElapsed,
            offsetMillis = internetServerTime - manipulatedLocalDeviceTime,
            isSyncedWithServer = true,
            authoritativeTimeZoneId = "UTC"
        )

        assertFalse(
            "Draw must stay OPEN because internet server time (14:10) is before 15:00 cutoff despite local clock at 18:30",
            RestrictedNumberValidator.isDrawFinalizedByServerTime(draw, syncedClock, nowElapsedRealtimeMs = anchorElapsed + 5_000L)
        )
        assertEquals(
            DrawLiveStatus.ACTIVE,
            RestrictedNumberValidator.computeDrawLiveStatusWithServerClock(draw, syncedClock, nowElapsedRealtimeMs = anchorElapsed + 5_000L)
        )
    }

    @Test
    fun syncedInternetServerTime_atOrAfterCutoff_finalizesDrawEvenWhenLocalClockIsBehind() {
        val draw = sampleDraw(cutoff = "15:00")
        val internetServerTime = utcMillis(2026, 12, 4, 14, 59) // 14:59 UTC
        val manipulatedLocalDeviceTime = utcMillis(2026, 12, 4, 10, 0) // Local phone moved 5h BEHIND
        val anchorElapsed = 100_000L

        val syncedClock = ServerClockState(
            anchorServerMillis = internetServerTime,
            anchorElapsedRealtimeMs = anchorElapsed,
            offsetMillis = internetServerTime - manipulatedLocalDeviceTime,
            isSyncedWithServer = true,
            authoritativeTimeZoneId = "UTC"
        )

        // 30 seconds later -> 14:59:30 UTC (still open, closing soon)
        assertFalse(
            RestrictedNumberValidator.isDrawFinalizedByServerTime(draw, syncedClock, nowElapsedRealtimeMs = anchorElapsed + 30_000L)
        )
        assertEquals(
            DrawLiveStatus.CLOSING_SOON,
            RestrictedNumberValidator.computeDrawLiveStatusWithServerClock(draw, syncedClock, nowElapsedRealtimeMs = anchorElapsed + 30_000L)
        )

        // 65 seconds later -> 15:00:05 UTC (passed 15:00 cutoff on internet server time -> FINALIZED!)
        val finalizedElapsed = anchorElapsed + 65_000L
        assertTrue(
            "Draw must finalize once internet server time passes 15:00 cutoff even though local clock is 10:00",
            RestrictedNumberValidator.isDrawFinalizedByServerTime(draw, syncedClock, nowElapsedRealtimeMs = finalizedElapsed)
        )
        assertEquals(
            DrawLiveStatus.CLOSED,
            RestrictedNumberValidator.computeDrawLiveStatusWithServerClock(draw, syncedClock, nowElapsedRealtimeMs = finalizedElapsed)
        )

        val verifiedServerNow = syncedClock.strictOnlineServerMillis(finalizedElapsed)!!
        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(verifiedServerNow, utcTz)
        assertTrue(
            FinishedDrawSnapshotBuilder.isShiftFinished(
                draw = draw,
                shiftDayKey = todayKey,
                todayKey = todayKey,
                serverNowMillis = verifiedServerNow,
                timeZone = utcTz
            )
        )
    }

    @Test
    fun shiftMatrixLoadRule_triggersExactlyOneMinuteBeforeDrawFinishes() {
        val draw = sampleDraw(cutoff = "15:00")
        val anchorServer = utcMillis(2026, 12, 4, 14, 58) // 14:58:00 UTC (2 minutes before 15:00)
        val anchorElapsed = 200_000L

        val syncedClock = ServerClockState(
            anchorServerMillis = anchorServer,
            anchorElapsedRealtimeMs = anchorElapsed,
            isSyncedWithServer = true,
            authoritativeTimeZoneId = "UTC"
        )

        // 14:58:59 UTC (61 seconds left) -> NOT ready to load matrix yet
        val sixtyOneSecBefore = anchorElapsed + 59_000L
        assertFalse(
            "Matrix must NOT load at 61 seconds before cutoff",
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = sixtyOneSecBefore
            )
        )
        assertFalse(
            RestrictedNumberValidator.isDrawInShiftMatrixPreloadWindow(
                draw = draw,
                serverNowMillis = syncedClock.strictOnlineServerMillis(sixtyOneSecBefore)!!,
                timeZone = utcTz
            )
        )

        // 14:59:00 UTC (exactly 60 seconds / 1 minute left) -> READY to load matrix, draw itself NOT yet finalized
        val exactOneMinBefore = anchorElapsed + 60_000L
        assertTrue(
            "Matrix MUST load exactly 1 minute before draw finishes",
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = exactOneMinBefore
            )
        )
        assertTrue(
            RestrictedNumberValidator.isDrawInShiftMatrixPreloadWindow(
                draw = draw,
                serverNowMillis = syncedClock.strictOnlineServerMillis(exactOneMinBefore)!!,
                timeZone = utcTz
            )
        )
        assertFalse(
            "Draw itself must remain unfinalized until exact cutoff time",
            RestrictedNumberValidator.isDrawFinalizedByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = exactOneMinBefore
            )
        )

        // 14:59:30 UTC (30 seconds left) -> still ready & inside active 1-minute preload window
        val thirtySecBefore = anchorElapsed + 90_000L
        assertTrue(
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = thirtySecBefore
            )
        )
        assertTrue(
            RestrictedNumberValidator.isDrawInShiftMatrixPreloadWindow(
                draw = draw,
                serverNowMillis = syncedClock.strictOnlineServerMillis(thirtySecBefore)!!,
                timeZone = utcTz
            )
        )

        // 15:00:05 UTC (5 seconds after cutoff) -> ready for matrix AND finalized, but outside startup preload window
        val fiveSecAfter = anchorElapsed + 125_000L
        assertTrue(
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = fiveSecAfter
            )
        )
        assertTrue(
            RestrictedNumberValidator.isDrawFinalizedByServerTime(
                draw = draw,
                serverClock = syncedClock,
                nowElapsedRealtimeMs = fiveSecAfter
            )
        )
        assertFalse(
            "Previously finished draws past cutoff must not retroactively re-trigger startup preload window",
            RestrictedNumberValidator.isDrawInShiftMatrixPreloadWindow(
                draw = draw,
                serverNowMillis = syncedClock.strictOnlineServerMillis(fiveSecAfter)!!,
                timeZone = utcTz
            )
        )
    }

    @Test
    fun shiftMatrixLoadRule_unsyncedClockNeverLoadsByLocalTime_andManualCloseHonored() {
        val openDraw = sampleDraw(cutoff = "00:01")
        val unsyncedClock = ServerClockState(
            anchorServerMillis = 0L,
            anchorElapsedRealtimeMs = 0L,
            isSyncedWithServer = false,
            authoritativeTimeZoneId = "UTC"
        )
        assertFalse(
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = openDraw,
                serverClock = unsyncedClock,
                nowElapsedRealtimeMs = 100_000L
            )
        )

        val manuallyClosedDraw = openDraw.copy(isClosed = true)
        assertTrue(
            RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
                draw = manuallyClosedDraw,
                serverClock = unsyncedClock,
                nowElapsedRealtimeMs = 100_000L
            )
        )
    }
}
