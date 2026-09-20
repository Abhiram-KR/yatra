package com.echo.yatra.ai

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper

/**
 * SpotModeManager coordinates the dual-engine state of SPOT AI:
 * - ONLINE (Green/Teal): Cloud backend with Gemini reasoning.
 * - OFFLINE (Blue): Instant on-device engine powered by local Room DB and heuristics.
 *
 * Supports both automatic network-loss switching and manual 3-second user overrides.
 */
object SpotModeManager {

    private const val PREFS_NAME = "spot_ai_mode_prefs"
    private const val KEY_MANUAL_OFFLINE_FORCED = "manual_offline_forced"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = mutableListOf<(isOffline: Boolean) -> Unit>()

    private var isNetworkAvailable = true
    private var isNetworkMonitoringStarted = false

    /**
     * Initializes network callback to automatically track device connectivity.
     */
    fun init(context: Context) {
        if (isNetworkMonitoringStarted) return
        isNetworkMonitoringStarted = true

        val connectivityManager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (connectivityManager != null) {
            // Check initial state
            val activeNetwork = connectivityManager.activeNetwork
            val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork)
            isNetworkAvailable = capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            val networkRequest = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            connectivityManager.registerNetworkCallback(networkRequest, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isNetworkAvailable = true
                    notifyStateChanged(context)
                }

                override fun onLost(network: Network) {
                    isNetworkAvailable = false
                    notifyStateChanged(context)
                }
            })
        }
    }

    fun isInternetConnected(context: Context): Boolean {
        val connectivityManager = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Returns true if SPOT should operate in Offline (Blue) mode.
     * Evaluates to true if:
     * 1. The device currently has no internet connection (Auto-Offline).
     * 2. The user manually switched to offline mode.
     */
    fun isOfflineMode(context: Context): Boolean {
        if (!isInternetConnected(context)) {
            return true
        }
        return isManualOfflineForced(context)
    }

    /**
     * Checks whether the user explicitly toggled manual offline mode.
     */
    fun isManualOfflineForced(context: Context): Boolean {
        val prefs = getPrefs(context)
        return prefs.getBoolean(KEY_MANUAL_OFFLINE_FORCED, false)
    }

    data class ToggleResult(
        val isOffline: Boolean,
        val couldNotSwitchOnlineDueToNoInternet: Boolean = false
    )

    /**
     * Toggles manual offline mode.
     * If user tries to toggle to Online, but internet is NOT present,
     * stays in Offline mode and marks couldNotSwitchOnlineDueToNoInternet = true.
     */
    fun toggleManualModeWithResult(context: Context): ToggleResult {
        val hasInternet = isInternetConnected(context)
        val currentEffectiveOffline = isOfflineMode(context)

        if (currentEffectiveOffline) {
            // User wants to switch to ONLINE
            if (!hasInternet) {
                setManualOfflineForced(context, true)
                notifyStateChanged(context)
                return ToggleResult(isOffline = true, couldNotSwitchOnlineDueToNoInternet = true)
            } else {
                setManualOfflineForced(context, false)
                notifyStateChanged(context)
                return ToggleResult(isOffline = false)
            }
        } else {
            // User wants to switch to OFFLINE
            setManualOfflineForced(context, true)
            notifyStateChanged(context)
            return ToggleResult(isOffline = true)
        }
    }

    /**
     * Backward-compatible toggle returning new effective offline state.
     */
    fun toggleManualMode(context: Context): Boolean {
        return toggleManualModeWithResult(context).isOffline
    }

    /**
     * Explicitly sets manual offline mode.
     */
    fun setManualOfflineForced(context: Context, forced: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_MANUAL_OFFLINE_FORCED, forced).apply()
        notifyStateChanged(context)
    }

    /**
     * Register a listener for real-time mode transitions.
     */
    fun addListener(listener: (isOffline: Boolean) -> Unit) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    /**
     * Remove a registered listener.
     */
    fun removeListener(listener: (isOffline: Boolean) -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyStateChanged(context: Context) {
        val offline = isOfflineMode(context)
        mainHandler.post {
            listeners.forEach { it.invoke(offline) }
        }
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
