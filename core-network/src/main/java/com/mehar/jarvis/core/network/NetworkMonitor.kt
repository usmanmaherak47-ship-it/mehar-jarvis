package com.mehar.jarvis.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NetworkStatus(
    val isOnline: Boolean,
    val transportLabel: String
)

/**
 * Observes the device's default network using ConnectivityManager callbacks and exposes an
 * honest StateFlow. Call [start] when the observer is needed and [stop]/[close] when done.
 */
class NetworkMonitor(context: Context) : AutoCloseable {

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _status = MutableStateFlow(readStatus(appContext))
    val status: StateFlow<NetworkStatus> = _status.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: android.net.Network) {
            refresh()
        }

        override fun onLost(network: android.net.Network) {
            refresh()
        }

        override fun onCapabilitiesChanged(
            network: android.net.Network,
            networkCapabilities: NetworkCapabilities
        ) {
            refresh()
        }
    }

    @Synchronized
    fun start() {
        if (registered) return
        val manager = connectivityManager ?: return
        runCatching {
            manager.registerDefaultNetworkCallback(callback)
            registered = true
        }
        refresh()
    }

    @Synchronized
    fun stop() {
        if (!registered) return
        val manager = connectivityManager ?: return
        runCatching { manager.unregisterNetworkCallback(callback) }
        registered = false
    }

    override fun close() {
        stop()
    }

    private var registered: Boolean = false

    private fun refresh() {
        _status.value = readStatus(appContext)
    }

    companion object {
        fun readStatus(context: Context): NetworkStatus {
            val cm = context.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return NetworkStatus(false, "Offline")
            val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
                ?: return NetworkStatus(false, "Offline")
            val online = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (!online) return NetworkStatus(false, "Offline")
            val label = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Online (Wi-Fi)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Online (Cellular)"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Online (Ethernet)"
                else -> "Online"
            }
            return NetworkStatus(true, label)
        }
    }
}
