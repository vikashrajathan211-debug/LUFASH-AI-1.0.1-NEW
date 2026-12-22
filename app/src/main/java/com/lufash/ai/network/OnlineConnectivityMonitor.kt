package com.lufash.ai.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Exact user-facing online connection states for Lufash AI.
 * Never reports offline simply because no local AI model is installed.
 */
enum class OnlineConnectionState(val label: String) {
    ONLINE("ONLINE"),
    CONNECTING("CONNECTING"),
    INTERNET_UNAVAILABLE("INTERNET UNAVAILABLE"),
    SERVER_UNAVAILABLE("SERVER UNAVAILABLE"),
    WEBSITE_CONNECTION_REQUIRED("WEBSITE CONNECTION REQUIRED"),
}

enum class NetworkTransportType(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Mobile Data (4G/5G)"),
    ETHERNET("Ethernet"),
    VPN("VPN"),
    NONE("No Network"),
}

data class ConnectivitySnapshot(
    val hasInternet: Boolean = false,
    val isValidated: Boolean = false,
    val transport: NetworkTransportType = NetworkTransportType.NONE,
    val isChecking: Boolean = false,
) {
    val transportLabel: String get() = transport.label

    fun resolveAppState(
        isWebsiteConnected: Boolean,
        isWebsiteReachable: Boolean = true,
        isConnecting: Boolean = false,
    ): OnlineConnectionState = when {
        isConnecting || isChecking -> OnlineConnectionState.CONNECTING
        !hasInternet -> OnlineConnectionState.INTERNET_UNAVAILABLE
        !isWebsiteConnected -> OnlineConnectionState.WEBSITE_CONNECTION_REQUIRED
        !isWebsiteReachable -> OnlineConnectionState.SERVER_UNAVAILABLE
        else -> OnlineConnectionState.ONLINE
    }
}

/**
 * Real Android ConnectivityManager monitor supporting Wi-Fi, 4G/5G mobile data, and Ethernet.
 * Never fakes or simulates connectivity.
 */
class OnlineConnectivityMonitor(context: Context) {
    private val appContext = context.applicationContext
    private val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _snapshot = MutableStateFlow(readCurrentSnapshot())
    val snapshot: StateFlow<ConnectivitySnapshot> = _snapshot.asStateFlow()

    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _snapshot.value = readCurrentSnapshot()
        }

        override fun onLost(network: Network) {
            _snapshot.value = readCurrentSnapshot()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _snapshot.value = readCurrentSnapshot()
        }

        override fun onUnavailable() {
            _snapshot.value = ConnectivitySnapshot(
                hasInternet = false,
                isValidated = false,
                transport = NetworkTransportType.NONE,
            )
        }
    }

    fun start() {
        val manager = cm ?: return
        if (registered) return
        runCatching {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            manager.registerNetworkCallback(request, callback)
            registered = true
        }
        _snapshot.value = readCurrentSnapshot()
    }

    fun stop() {
        val manager = cm ?: return
        if (!registered) return
        runCatching { manager.unregisterNetworkCallback(callback) }
        registered = false
    }

    fun refreshNow(): ConnectivitySnapshot {
        val current = readCurrentSnapshot()
        _snapshot.value = current
        return current
    }

    private fun readCurrentSnapshot(): ConnectivitySnapshot {
        val manager = cm ?: return ConnectivitySnapshot()
        val activeNetwork = manager.activeNetwork ?: return ConnectivitySnapshot()
        val caps = manager.getNetworkCapabilities(activeNetwork) ?: return ConnectivitySnapshot()

        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransportType.VPN
            hasInternet -> NetworkTransportType.WIFI
            else -> NetworkTransportType.NONE
        }
        return ConnectivitySnapshot(
            hasInternet = hasInternet,
            isValidated = isValidated,
            transport = transport,
        )
    }

    companion object {
        fun hasActiveInternet(context: Context): Boolean {
            val manager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = manager.activeNetwork ?: return false
            val caps = manager.getNetworkCapabilities(network) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
    }
}
