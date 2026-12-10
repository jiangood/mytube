package com.jiangood.mytube.data.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities

/**
 * Tracks whether the device currently has a usable network connection.
 *
 * Downloads are paused while there is no network and resumed as soon as a
 * validated network is available again, instead of failing permanently when
 * Wi-Fi drops or the connection switches between Wi-Fi and mobile data.
 */
internal class NetworkMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val connectivity: ConnectivityManager? =
        appContext.getSystemService(ConnectivityManager::class.java)

    fun isOnline(): Boolean {
        val manager = connectivity ?: return true
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return false
        }
        // A captive portal has internet access but cannot serve downloads.
        if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)) {
            return false
        }
        // Prefer a validated network, but do not let networks that simply do
        // not report validation (some VPNs and emulators) block downloads.
        return true
    }

    /**
     * Registers for connectivity changes. [onAvailable] fires once for the
     * current network (if there is one) and again after every reconnection;
     * [onLost] fires when the default network disappears.
     */
    fun observe(onAvailable: () -> Unit, onLost: () -> Unit): AutoCloseable {
        val manager = connectivity ?: return AutoCloseable { }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onAvailable()
            }

            override fun onLost(network: Network) {
                onLost()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                if (networkCapabilities.hasCapability(
                        NetworkCapabilities.NET_CAPABILITY_VALIDATED,
                    )
                ) {
                    onAvailable()
                }
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        return AutoCloseable {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
    }
}
