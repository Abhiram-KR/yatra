package com.echo.yatra.utils

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

object DestinationCacheManager {
    private const val PREFS_NAME = "spot_destination_cache"
    private const val EXPIRY_MS = 12 * 60 * 60 * 1000L // 12 hours temporary cache validity

    /**
     * Retrieve cached destination enrichment data from temporary local storage.
     * Checks the internal application cache file first, then falls back to SharedPreferences.
     */
    fun getCachedEnrichment(context: Context, destinationId: String): JsonObject? {
        val normalizedId = destinationId.lowercase().replace(" ", "_")

        // 1. Try CacheDir file
        try {
            val cacheFile = File(context.cacheDir, "${normalizedId}_enrichment.json")
            if (cacheFile.exists()) {
                val jsonStr = cacheFile.readText()
                if (jsonStr.isNotBlank()) {
                    return JsonParser.parseString(jsonStr).asJsonObject
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Try SharedPreferences fallback
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val jsonStr = prefs.getString("enrichment_$normalizedId", null)
            if (!jsonStr.isNullOrBlank()) {
                return JsonParser.parseString(jsonStr).asJsonObject
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return null
    }

    /**
     * Store generated destination enrichment data in temporary local storage.
     * Persists in context.cacheDir (system-managed temporary files) and SharedPreferences.
     */
    fun saveEnrichment(context: Context, destinationId: String, data: JsonObject) {
        val normalizedId = destinationId.lowercase().replace(" ", "_")
        val jsonStr = data.toString()

        // 1. Save to cacheDir
        try {
            val cacheFile = File(context.cacheDir, "${normalizedId}_enrichment.json")
            cacheFile.writeText(jsonStr)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Save to SharedPreferences with timestamp
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString("enrichment_$normalizedId", jsonStr)
                .putLong("enrichment_time_$normalizedId", System.currentTimeMillis())
                .apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Checks if cached enrichment data exists and was updated within the expiration threshold.
     */
    fun isCacheValid(context: Context, destinationId: String): Boolean {
        val normalizedId = destinationId.lowercase().replace(" ", "_")
        val cacheFile = File(context.cacheDir, "${normalizedId}_enrichment.json")
        if (cacheFile.exists() && (System.currentTimeMillis() - cacheFile.lastModified() < EXPIRY_MS)) {
            return true
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val timestamp = prefs.getLong("enrichment_time_$normalizedId", 0L)
        return (System.currentTimeMillis() - timestamp < EXPIRY_MS)
    }

    /**
     * Clears cached enrichment data for a specific destination.
     */
    fun clearCache(context: Context, destinationId: String) {
        val normalizedId = destinationId.lowercase().replace(" ", "_")
        try {
            val cacheFile = File(context.cacheDir, "${normalizedId}_enrichment.json")
            if (cacheFile.exists()) {
                cacheFile.delete()
            }
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .remove("enrichment_$normalizedId")
                .remove("enrichment_time_$normalizedId")
                .apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
