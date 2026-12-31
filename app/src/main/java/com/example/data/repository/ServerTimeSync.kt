package com.example.data.repository

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.TimeZone

/**
 * Immutable snapshot of the synchronized authoritative online server clock.
 * Uses [anchorElapsedRealtimeMs] so the server time advances monotonically even if
 * the user alters the local device wall clock, and locks [authoritativeTimeZoneId]
 * so changing the device timezone cannot shift draw cutoffs.
 */
data class ServerClockState(
    val anchorServerMillis: Long = 0L,
    val anchorElapsedRealtimeMs: Long = 0L,
    val offsetMillis: Long = 0L,
    val isSyncedWithServer: Boolean = false,
    val authoritativeTimeZoneId: String = TimeZone.getDefault().id
) {
    /**
     * Returns authoritative server epoch millis when synced, or local wall clock as display fallback
     * (used only for display / Offline-type users). For non-Offline ticket sales & deletions,
     * callers MUST use [strictOnlineServerMillis] which never falls back to the local device clock.
     */
    fun currentServerMillis(
        nowSystemMillis: Long = System.currentTimeMillis(),
        nowElapsedRealtimeMs: Long = safeElapsedRealtime()
    ): Long {
        return strictOnlineServerMillis(nowElapsedRealtimeMs) ?: (nowSystemMillis + offsetMillis)
    }

    /**
     * Strictly returns online server time anchored to monotonic elapsedRealtime,
     * or null if the clock has NOT been verified against an online server.
     * Never falls back to the local device wall clock.
     */
    fun strictOnlineServerMillis(
        nowElapsedRealtimeMs: Long = safeElapsedRealtime()
    ): Long? {
        if (!isSyncedWithServer || anchorServerMillis <= 0L) return null
        val delta = (nowElapsedRealtimeMs - anchorElapsedRealtimeMs).coerceAtLeast(0L)
        return anchorServerMillis + delta
    }

    /**
     * Elapsed milliseconds since the last successful online server time sync, or Long.MAX_VALUE if never synced.
     */
    fun millisSinceLastSync(nowElapsedRealtimeMs: Long = safeElapsedRealtime()): Long {
        if (!isSyncedWithServer || anchorServerMillis <= 0L) return Long.MAX_VALUE
        return (nowElapsedRealtimeMs - anchorElapsedRealtimeMs).coerceAtLeast(0L)
    }

    /**
     * Signed drift (local wall clock minus authoritative server clock) in milliseconds.
     * Null if not synced with server.
     */
    fun localClockDriftMillis(
        nowSystemMillis: Long = System.currentTimeMillis(),
        nowElapsedRealtimeMs: Long = safeElapsedRealtime()
    ): Long? {
        val serverNow = strictOnlineServerMillis(nowElapsedRealtimeMs) ?: return null
        return nowSystemMillis - serverNow
    }

    fun authoritativeTimeZone(): TimeZone = TimeZone.getTimeZone(authoritativeTimeZoneId)

    companion object {
        fun safeElapsedRealtime(): Long =
            runCatching { SystemClock.elapsedRealtime() }.getOrElse { System.currentTimeMillis() }
    }
}

/**
 * Synchronizes authoritative UTC server time via lightweight HTTPS HEAD requests
 * (reading the RFC 7231 HTTP `Date` header and compensating for half round-trip latency).
 */
object ServerTimeSync {
    private val fetchMutex = kotlinx.coroutines.sync.Mutex()
    @Volatile
    private var lastSuccessfulClock: ServerClockState? = null

    private val timeEndpoints = listOf(
        "https://www.google.com/generate_204",
        "https://clients3.google.com/generate_204",
        "https://1.1.1.1/"
    )

    suspend fun fetchServerClock(
        lockedTimeZoneId: String = TimeZone.getDefault().id
    ): ServerClockState = withContext(Dispatchers.IO) {
        val cached = lastSuccessfulClock
        if (cached != null && cached.isSyncedWithServer && cached.authoritativeTimeZoneId == lockedTimeZoneId && cached.millisSinceLastSync() < 15_000L) {
            return@withContext cached
        }
        fetchMutex.lock()
        try {
            val rechecked = lastSuccessfulClock
            if (rechecked != null && rechecked.isSyncedWithServer && rechecked.authoritativeTimeZoneId == lockedTimeZoneId && rechecked.millisSinceLastSync() < 15_000L) {
                return@withContext rechecked
            }
            for (endpoint in timeEndpoints) {
                val synced = queryEndpointDate(endpoint, lockedTimeZoneId)
                if (synced != null) {
                    lastSuccessfulClock = synced
                    return@withContext synced
                }
            }
            ServerClockState(
                isSyncedWithServer = false,
                authoritativeTimeZoneId = lockedTimeZoneId
            )
        } finally {
            fetchMutex.unlock()
        }
    }

    private fun queryEndpointDate(urlStr: String, lockedTimeZoneId: String): ServerClockState? {
        var connection: HttpURLConnection? = null
        return try {
            val beforeElapsed = ServerClockState.safeElapsedRealtime()
            connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 1_800
                readTimeout = 1_800
                useCaches = false
                instanceFollowRedirects = false
            }
            connection.connect()
            val afterElapsed = ServerClockState.safeElapsedRealtime()
            val serverDateHeaderMs = connection.date
            if (serverDateHeaderMs > 0L) {
                val halfRttMs = ((afterElapsed - beforeElapsed).coerceAtLeast(0L)) / 2L
                val adjustedServerMs = serverDateHeaderMs + halfRttMs
                val localWallMs = System.currentTimeMillis()
                ServerClockState(
                    anchorServerMillis = adjustedServerMs,
                    anchorElapsedRealtimeMs = afterElapsed,
                    offsetMillis = adjustedServerMs - localWallMs,
                    isSyncedWithServer = true,
                    authoritativeTimeZoneId = lockedTimeZoneId
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}
