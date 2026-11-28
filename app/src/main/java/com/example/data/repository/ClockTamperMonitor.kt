package com.example.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class ClockTamperType(val auditAction: String, val labelEs: String) {
    TIME_CHANGED("CLOCK_TIME_ALTERED", "Alteración de Hora/Fecha Local"),
    TIMEZONE_CHANGED("TIMEZONE_ALTERED", "Alteración de Zona Horaria"),
    CLOCK_DRIFT_DETECTED("CLOCK_DRIFT_DETECTED", "Desfase de Reloj Local vs. Servidor")
}

data class ClockTamperEvent(
    val type: ClockTamperType,
    val previousTimeZoneId: String,
    val currentTimeZoneId: String,
    val localWallMillis: Long,
    val serverMillis: Long?,
    val driftSeconds: Long?,
    val summaryEs: String,
    val detectedAtMillis: Long = System.currentTimeMillis()
)

data class ClockIntegrityState(
    val isTampered: Boolean = false,
    val tamperSummary: String = "",
    val baselineTimeZoneId: String = TimeZone.getDefault().id,
    val currentDeviceTimeZoneId: String = TimeZone.getDefault().id,
    val lastDetectedAtMillis: Long? = null
)

/**
 * Monitors local Android system clock and timezone alterations in real time via
 * ACTION_TIME_CHANGED and ACTION_TIMEZONE_CHANGED broadcasts, plus server-clock drift checks.
 * Any alteration is emitted immediately so the ViewModel can generate immutable audit reports
 * and alerts for Administrator, Management, and Owner.
 */
class ClockTamperMonitor(context: Context) {

    companion object {
        /** Drift threshold above which local phone wall clock is considered tampered vs. online server time. */
        const val CLOCK_DRIFT_THRESHOLD_MS: Long = 90_000L
    }

    private val appContext = context.applicationContext

    val baselineTimeZoneId: String = TimeZone.getDefault().id
    private val baselineRawOffsetMs: Int = TimeZone.getDefault().rawOffset

    private val _events = MutableSharedFlow<ClockTamperEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ClockTamperEvent> = _events.asSharedFlow()

    private val _integrityState = MutableStateFlow(
        ClockIntegrityState(
            isTampered = false,
            baselineTimeZoneId = baselineTimeZoneId,
            currentDeviceTimeZoneId = baselineTimeZoneId
        )
    )
    val integrityState: StateFlow<ClockIntegrityState> = _integrityState.asStateFlow()

    private var receiverRegistered = false

    private val systemClockReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val currentTz = TimeZone.getDefault()
            val nowLocal = System.currentTimeMillis()
            when (action) {
                Intent.ACTION_TIMEZONE_CHANGED -> {
                    val tzLabel = currentTz.id
                    val summary = "Cambio de zona horaria detectado en el dispositivo: de '$baselineTimeZoneId' a '$tzLabel'."
                    val event = ClockTamperEvent(
                        type = ClockTamperType.TIMEZONE_CHANGED,
                        previousTimeZoneId = baselineTimeZoneId,
                        currentTimeZoneId = tzLabel,
                        localWallMillis = nowLocal,
                        serverMillis = null,
                        driftSeconds = null,
                        summaryEs = summary
                    )
                    _integrityState.value = _integrityState.value.copy(
                        isTampered = true,
                        tamperSummary = summary,
                        currentDeviceTimeZoneId = tzLabel,
                        lastDetectedAtMillis = nowLocal
                    )
                    _events.tryEmit(event)
                }
                Intent.ACTION_TIME_CHANGED -> {
                    val localStr = formatTimestamp(nowLocal, TimeZone.getTimeZone(baselineTimeZoneId))
                    val summary = "Alteración manual de hora/fecha del dispositivo detectada (hora local modificada a $localStr)."
                    val event = ClockTamperEvent(
                        type = ClockTamperType.TIME_CHANGED,
                        previousTimeZoneId = baselineTimeZoneId,
                        currentTimeZoneId = currentTz.id,
                        localWallMillis = nowLocal,
                        serverMillis = null,
                        driftSeconds = null,
                        summaryEs = summary
                    )
                    _integrityState.value = _integrityState.value.copy(
                        isTampered = true,
                        tamperSummary = summary,
                        currentDeviceTimeZoneId = currentTz.id,
                        lastDetectedAtMillis = nowLocal
                    )
                    _events.tryEmit(event)
                }
            }
        }
    }

    init {
        start()
    }

    fun start() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                systemClockReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
    }

    fun stop() {
        if (!receiverRegistered) return
        runCatching {
            appContext.unregisterReceiver(systemClockReceiver)
        }
        receiverRegistered = false
    }

    /**
     * Evaluates current device timezone and local wall clock against the verified online [serverClock].
     * Returns a [ClockTamperEvent] if timezone alteration or significant local clock drift (>90s) is detected.
     */
    fun evaluateAgainstServerClock(serverClock: ServerClockState): ClockTamperEvent? {
        val currentTz = TimeZone.getDefault()
        val nowLocal = System.currentTimeMillis()
        val serverNow = serverClock.strictOnlineServerMillis()

        // 1. Check timezone tampering first
        val tzAltered = currentTz.id != baselineTimeZoneId || currentTz.rawOffset != baselineRawOffsetMs
        if (tzAltered) {
            val summary = "Zona horaria local alterada: zona base '$baselineTimeZoneId' cambiada a '${currentTz.id}'."
            val event = ClockTamperEvent(
                type = ClockTamperType.TIMEZONE_CHANGED,
                previousTimeZoneId = baselineTimeZoneId,
                currentTimeZoneId = currentTz.id,
                localWallMillis = nowLocal,
                serverMillis = serverNow,
                driftSeconds = serverNow?.let { (nowLocal - it) / 1000L },
                summaryEs = summary
            )
            _integrityState.value = _integrityState.value.copy(
                isTampered = true,
                tamperSummary = summary,
                currentDeviceTimeZoneId = currentTz.id,
                lastDetectedAtMillis = nowLocal
            )
            return event
        }

        // 2. Check local wall clock drift vs verified online server time
        val driftMs = serverClock.localClockDriftMillis(nowLocal)
        if (driftMs != null && abs(driftMs) > CLOCK_DRIFT_THRESHOLD_MS) {
            val driftSec = driftMs / 1000L
            val direction = if (driftMs < 0) "atrasado" else "adelantado"
            val absMins = abs(driftSec) / 60L
            val absRemSec = abs(driftSec) % 60L
            val tz = serverClock.authoritativeTimeZone()
            val localStr = formatTimestamp(nowLocal, tz)
            val serverStr = serverNow?.let { formatTimestamp(it, tz) } ?: "N/D"
            val summary = "Reloj del dispositivo $direction ${absMins}m ${absRemSec}s respecto al servidor en línea (Local: $localStr vs. Servidor: $serverStr)."
            val event = ClockTamperEvent(
                type = ClockTamperType.CLOCK_DRIFT_DETECTED,
                previousTimeZoneId = baselineTimeZoneId,
                currentTimeZoneId = currentTz.id,
                localWallMillis = nowLocal,
                serverMillis = serverNow,
                driftSeconds = driftSec,
                summaryEs = summary
            )
            _integrityState.value = _integrityState.value.copy(
                isTampered = true,
                tamperSummary = summary,
                currentDeviceTimeZoneId = currentTz.id,
                lastDetectedAtMillis = nowLocal
            )
            return event
        }

        // Clear tampered flag when both timezone and clock match online server cleanly
        if (_integrityState.value.isTampered && serverNow != null) {
            _integrityState.value = _integrityState.value.copy(
                isTampered = false,
                tamperSummary = "",
                currentDeviceTimeZoneId = currentTz.id
            )
        }
        return null
    }

    private fun formatTimestamp(epochMillis: Long, tz: TimeZone): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).apply { timeZone = tz }
        return fmt.format(Date(epochMillis))
    }
}
