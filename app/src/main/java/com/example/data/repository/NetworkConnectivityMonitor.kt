package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConnectivityStatus(
    val isConnected: Boolean = true,
    val transportLabel: String = "Conectado",
    val lastCheckedAt: Long = System.currentTimeMillis()
)

/**
 * Real-time Android internet connectivity monitor powered by ConnectivityManager.NetworkCallback.
 * Verifies both NET_CAPABILITY_INTERNET and NET_CAPABILITY_VALIDATED so Wi-Fi networks
 * without actual internet access are accurately detected as disconnected.
 */
class NetworkConnectivityMonitor(context: Context) {

    private val connectivityManager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _status = MutableStateFlow(evaluateCurrentStatus())
    val status: StateFlow<ConnectivityStatus> = _status.asStateFlow()

    @Volatile
    private var testOverrideConnected: Boolean? = null

    private var callbackRegistered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateFromSystem()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (testOverrideConnected != null) return
            runCatching {
                val activeNet = connectivityManager?.activeNetwork
                if (activeNet == null || activeNet == network) {
                    _status.value = buildStatusFromCapabilities(networkCapabilities)
                } else {
                    updateFromSystem()
                }
            }
        }

        override fun onLost(network: Network) {
            if (testOverrideConnected != null) return
            val cm = connectivityManager
            if (cm == null) {
                _status.value = ConnectivityStatus(
                    isConnected = false,
                    transportLabel = "Sin conexión",
                    lastCheckedAt = System.currentTimeMillis()
                )
                return
            }
            val active = runCatching { cm.activeNetwork }.getOrNull()
            if (active == null || active == network) {
                _status.value = ConnectivityStatus(
                    isConnected = false,
                    transportLabel = "Sin conexión",
                    lastCheckedAt = System.currentTimeMillis()
                )
            } else {
                updateFromSystem()
            }
        }

        override fun onUnavailable() {
            if (testOverrideConnected != null) return
            _status.value = ConnectivityStatus(
                isConnected = false,
                transportLabel = "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
        }
    }

    init {
        start()
    }

    fun start() {
        if (callbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
        }
        updateFromSystem()
    }

    fun stop() {
        if (!callbackRegistered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.unregisterNetworkCallback(networkCallback)
        }
        callbackRegistered = false
    }

    /**
     * Synchronously re-evaluates real-time internet connectivity right before critical actions
     * such as ticket sales or ticket deletions.
     */
    fun refreshNow(): Boolean {
        val override = testOverrideConnected
        if (override != null) {
            _status.value = ConnectivityStatus(
                isConnected = override,
                transportLabel = if (override) "Conexión activa" else "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
            return override
        }
        val current = evaluateCurrentStatus()
        _status.value = current
        return current.isConnected
    }

    /**
     * Allows JVM/Robolectric tests to deterministically test online/offline enforcement
     * without altering production behavior.
     */
    fun setTestOverride(isConnected: Boolean?) {
        testOverrideConnected = isConnected
        refreshNow()
    }

    private fun updateFromSystem() {
        if (testOverrideConnected != null) return
        _status.value = evaluateCurrentStatus()
    }

    private fun evaluateCurrentStatus(): ConnectivityStatus {
        val override = testOverrideConnected
        if (override != null) {
            return ConnectivityStatus(
                isConnected = override,
                transportLabel = if (override) "Conexión activa" else "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
        }
        return runCatching {
            val cm = connectivityManager ?: return@runCatching ConnectivityStatus(
                isConnected = false,
                transportLabel = "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
            val activeNetwork = cm.activeNetwork ?: return@runCatching ConnectivityStatus(
                isConnected = false,
                transportLabel = "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching ConnectivityStatus(
                isConnected = false,
                transportLabel = "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
            buildStatusFromCapabilities(caps)
        }.getOrElse {
            ConnectivityStatus(
                isConnected = false,
                transportLabel = "Sin conexión",
                lastCheckedAt = System.currentTimeMillis()
            )
        }
    }

    private fun buildStatusFromCapabilities(caps: NetworkCapabilities): ConnectivityStatus {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val connected = hasInternet && isValidated
        val transport = when {
            !connected -> "Sin conexión"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos móviles"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Conectado"
        }
        return ConnectivityStatus(
            isConnected = connected,
            transportLabel = transport,
            lastCheckedAt = System.currentTimeMillis()
        )
    }
}
