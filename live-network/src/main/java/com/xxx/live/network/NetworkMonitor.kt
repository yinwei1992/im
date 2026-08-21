package com.xxx.live.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest

/**
 * Monitors network connection status and type.
 */
class NetworkMonitor(
    context: Context
) {
    enum class NetworkType {
        NONE,
        WIFI,
        CELLULAR,
        ETHERNET,
        OTHER
    }

    interface NetworkListener {
        fun onNetworkAvailable(type: NetworkType)
        fun onNetworkLost()
    }

    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private var listener: NetworkListener? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun setListener(listener: NetworkListener) {
        this.listener = listener
    }

    fun start() {
        val cm = connectivityManager ?: return
        val builder = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val type = when {
                    caps == null -> NetworkType.NONE
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
                    else -> NetworkType.OTHER
                }
                listener?.onNetworkAvailable(type)
            }

            override fun onLost(network: Network) {
                listener?.onNetworkLost()
            }
        }

        try {
            cm.registerNetworkCallback(builder.build(), networkCallback!!)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun stop() {
        networkCallback?.let {
            try {
                connectivityManager?.unregisterNetworkCallback(it)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        networkCallback = null
        listener = null
    }
}
