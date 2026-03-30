package com.clothcam

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.PowerManager

class NetworkStateMonitor(
    context: Context,
    private val onChanged: (Boolean) -> Unit
) {
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onChanged(true)
        }

        override fun onLost(network: Network) {
            onChanged(isConnected())
        }
    }

    fun start() {
        onChanged(isConnected())
        connectivityManager.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
    }

    fun stop() {
        runCatching { connectivityManager.unregisterNetworkCallback(callback) }
    }

    private fun isConnected(): Boolean {
        val active = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

class ThermalStateMonitor(
    context: Context,
    private val onChanged: (Int) -> Unit
) {
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val listener = PowerManager.OnThermalStatusChangedListener { status ->
        onChanged(status)
    }

    fun start() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager.addThermalStatusListener(listener)
            onChanged(powerManager.currentThermalStatus)
        } else {
            onChanged(0)
        }
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { powerManager.removeThermalStatusListener(listener) }
        }
    }
}
