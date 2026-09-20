package com.echo.yatra.database

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStreamReader

object DestinationRepository {

    private const val TAG = "DestinationRepository"
    private const val PRELOADED_ASSET_FILE = "destinations_preloaded.json"
    private val gson = Gson()

    /**
     * Ensure the local Room database is pre-seeded with all destinations from the bundled assets.
     */
    suspend fun ensurePrepopulated(context: Context, force: Boolean = false) = withContext(Dispatchers.IO) {
        try {
            val db = DestinationDatabase.getInstance(context)
            val dao = db.destinationDao()
            val count = dao.destinationCount

            val sp = context.getSharedPreferences("yatra_room_sync", Context.MODE_PRIVATE)
            val lastSyncTime = sp.getLong("last_asset_sync_time", 0L)
            val currentTime = System.currentTimeMillis()

            // If already initialized and not forced, only throttle within 3 seconds of last sync
            if (count > 0 && !force && (currentTime - lastSyncTime < 3000L)) {
                Log.d(TAG, "Room destinations database already fresh ($count records).")
                return@withContext
            }

            Log.d(TAG, "Syncing local Room database from asset: $PRELOADED_ASSET_FILE...")
            context.assets.open(PRELOADED_ASSET_FILE).use { inputStream ->
                InputStreamReader(inputStream, Charsets.UTF_8).use { reader ->
                    val jsonArray = JsonParser.parseReader(reader).asJsonArray
                    val entities = mutableListOf<DestinationEntity>()

                    for (elem in jsonArray) {
                        val obj = elem.asJsonObject
                        val entity = parseDestinationEntityFromJson(context, obj)
                        if (entity.id.isNotBlank()) {
                            entities.add(entity)
                        }
                    }

                    dao.insertAll(entities)
                    sp.edit().putLong("last_asset_sync_time", System.currentTimeMillis()).apply()
                    Log.d(TAG, "Successfully seeded ${entities.size} destinations into Room database.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error prepopulating Room destinations database", e)
        }
    }

    data class SyncResult(
        val success: Boolean,
        val count: Int,
        val source: String,
        val message: String
    )

    /**
     * Parses a JsonObject from Admin Web Portal REST API or local asset into a DestinationEntity.
     */
    fun parseDestinationEntityFromJson(context: Context, obj: JsonObject): DestinationEntity {
        return DestinationEntity().apply {
            id = obj.get("id")?.asString?.lowercase()?.trim() ?: ""
            name = obj.get("name")?.asString ?: ""
            location = obj.get("location")?.asString ?: ""
            category = obj.get("category")?.asString ?: ""
            rating = obj.get("rating")?.asString ?: "★ 4.8"
            budget = obj.get("budget")?.asString ?: "Rs. 15,000"

            latitude = obj.get("latitude")?.asDouble ?: 20.5937
            longitude = obj.get("longitude")?.asDouble ?: 78.9629

            val rawCover = obj.get("coverImage")?.asString ?: ""
            coverImage = sanitizeImageUri(context, rawCover, id)

            val rawHero = obj.get("heroImage")?.asString ?: rawCover
            heroImage = sanitizeImageUri(context, rawHero, id)

            val rawImages = obj.get("images")
            if (rawImages != null && rawImages.isJsonArray) {
                val sanitizedArray = JsonArray()
                for (img in rawImages.asJsonArray) {
                    if (img.isJsonPrimitive) {
                        val s = sanitizeImageUri(context, img.asString, id)
                        if (s.isNotBlank()) sanitizedArray.add(s)
                    }
                }
                if (coverImage.isNotBlank() && !sanitizedArray.contains(com.google.gson.JsonPrimitive(coverImage))) {
                    val withCover = JsonArray()
                    withCover.add(coverImage)
                    sanitizedArray.forEach { withCover.add(it) }
                    imagesJson = withCover.toString()
                } else {
                    imagesJson = sanitizedArray.toString()
                }
            } else {
                imagesJson = if (coverImage.isNotBlank()) "[\"$coverImage\"]" else "[]"
            }

            wikiSummary = obj.get("wikiSummary")?.asString ?: ""
            travelInfo = obj.get("travelInfo")?.asString ?: ""

            weatherCondition = obj.get("weatherCondition")?.asString ?: "Pleasant"
            weatherTempC = obj.get("weatherTempC")?.asInt ?: 22

            youtubeGuideId = obj.get("youtubeGuideId")?.asString ?: ""
            youtubeShortId = obj.get("youtubeShortId")?.asString ?: ""

            placesToVisitJson = obj.get("placesToVisit")?.toString() ?: "[]"
            hotelsJson = obj.get("hotels")?.toString() ?: "[]"
            restaurantsJson = obj.get("restaurants")?.toString() ?: "[]"

            updatedAt = obj.get("updatedAt")?.asLong ?: System.currentTimeMillis()
        }
    }

    /**
     * Synchronizes Room Database directly from the Admin Web Portal REST API over the network.
     * Tries candidate hosts:
     * 1) customHost (if provided by user in Settings)
     * 2) localhost:8000 (when connected via ADB reverse tcp:8000)
     * 3) 192.168.1.40:8000 (standard Wi-Fi host)
     * 4) 10.0.2.2:8000 (Android emulator host)
     *
     * If reachable: downloads all latest destinations, parses and upserts into Room DB.
     * If unreachable: falls back to re-seeding Room DB from local bundled asset (force = true).
     */
    suspend fun syncWithAdminServer(context: Context, customHost: String? = null): SyncResult = withContext(Dispatchers.IO) {
        val candidates = mutableListOf<String>()
        if (!customHost.isNullOrBlank()) {
            val trimmed = customHost.trim().removeSuffix("/")
            val withHttp = if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) "http://$trimmed" else trimmed
            candidates.add(withHttp)
        }
        candidates.add("http://localhost:8000")
        candidates.add("http://192.168.1.40:8000")
        candidates.add("http://10.0.2.2:8000")

        val db = DestinationDatabase.getInstance(context)
        val dao = db.destinationDao()

        var lastError: String? = null
        for (baseUrl in candidates.distinct()) {
            val targetUrl = "$baseUrl/api/admin/destinations?limit=300"
            try {
                Log.d(TAG, "Attempting Room DB sync from Admin API: $targetUrl")
                val url = java.net.URL(targetUrl)
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "GET"
                conn.connectTimeout = 3000
                conn.readTimeout = 4000
                conn.setRequestProperty("Accept", "application/json")

                val responseCode = conn.responseCode
                if (responseCode == 200) {
                    val jsonStr = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val rootObj = JsonParser.parseString(jsonStr).asJsonObject
                    val destArray = rootObj.getAsJsonArray("destinations")
                    if (destArray != null && destArray.size() > 0) {
                        val entities = mutableListOf<DestinationEntity>()
                        for (elem in destArray) {
                            val obj = elem.asJsonObject
                            val entity = parseDestinationEntityFromJson(context, obj)
                            if (entity.id.isNotBlank()) {
                                entities.add(entity)
                            }
                        }

                        if (entities.isNotEmpty()) {
                            dao.insertAll(entities)
                            val sp = context.getSharedPreferences("yatra_room_sync", Context.MODE_PRIVATE)
                            sp.edit().putLong("last_asset_sync_time", System.currentTimeMillis()).apply()
                            Log.d(TAG, "Successfully synced ${entities.size} destinations from $baseUrl into Room DB.")
                            return@withContext SyncResult(
                                success = true,
                                count = entities.size,
                                source = "Admin Web Portal ($baseUrl)",
                                message = "Successfully synced ${entities.size} destinations from Admin Web Portal!"
                            )
                        }
                    }
                } else {
                    lastError = "HTTP $responseCode from $baseUrl"
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not reach $targetUrl: ${e.message}")
                lastError = e.message
            }
        }

        // Fallback: Re-seed Room DB from bundled assets
        try {
            ensurePrepopulated(context, force = true)
            val count = dao.destinationCount
            return@withContext SyncResult(
                success = true,
                count = count,
                source = "Preloaded Room DB Asset",
                message = "Live Admin Server not reachable. Reseeded Room DB from local preloaded asset ($count destinations)."
            )
        } catch (e: Exception) {
            return@withContext SyncResult(
                success = false,
                count = 0,
                source = "None",
                message = "Failed to sync Room DB: ${e.message ?: lastError ?: "Unknown error"}"
            )
        }
    }

    /**
     * Retrieve a destination by ID, name, or slug with fallback searches.
     */
    suspend fun getDestination(
        context: Context,
        id: String?,
        name: String? = null
    ): DestinationEntity? = withContext(Dispatchers.IO) {
        val db = DestinationDatabase.getInstance(context)
        val dao = db.destinationDao()

        // If database is empty, seed it first
        if (dao.destinationCount == 0) {
            ensurePrepopulated(context)
        }

        val cleanId = id?.trim()?.lowercase()?.replace(" ", "_")
        if (!cleanId.isNullOrEmpty()) {
            val byId = dao.getDestinationByIdIgnoreCase(cleanId)
            if (byId != null) return@withContext byId
        }

        val cleanName = name?.trim()
        if (!cleanName.isNullOrEmpty()) {
            val byName = dao.getDestinationByName(cleanName)
            if (byName != null) return@withContext byName

            val bySearch = dao.searchSingleDestination(cleanName)
            if (bySearch != null) return@withContext bySearch
        }

        if (!cleanId.isNullOrEmpty()) {
            val bySearchId = dao.searchSingleDestination(cleanId)
            if (bySearchId != null) return@withContext bySearchId
        }

        return@withContext null
    }

    /**
     * Convert DestinationEntity to a JsonObject matching the exact schema expected by populateEnrichmentUi.
     */
    fun toEnrichmentJsonObject(entity: DestinationEntity): JsonObject {
        val enrichData = JsonObject()

        // 1. Wikipedia summary
        enrichData.addProperty("wikipedia_summary", entity.wikiSummary)

        // 2. Weather
        val weatherObj = JsonObject()
        weatherObj.addProperty("temperature_c", entity.weatherTempC)
        weatherObj.addProperty("condition", entity.weatherCondition)
        enrichData.add("weather", weatherObj)

        // 3. YouTube Media
        if (entity.youtubeGuideId.isNotBlank()) {
            enrichData.addProperty("youtube_guide_id", entity.youtubeGuideId)
        }
        if (entity.youtubeShortId.isNotBlank()) {
            enrichData.addProperty("youtube_short_id", entity.youtubeShortId)
        }

        // 4. Travel Info
        enrichData.addProperty("travel_info", entity.travelInfo)

        // 5. Nearby (Places to Visit, Hotels, Restaurants)
        val nearbyObj = JsonObject()
        try {
            nearbyObj.add("places_to_visit", JsonParser.parseString(entity.placesToVisitJson).asJsonArray)
        } catch (e: Exception) {
            nearbyObj.add("places_to_visit", JsonArray())
        }

        try {
            nearbyObj.add("hotels", JsonParser.parseString(entity.hotelsJson).asJsonArray)
        } catch (e: Exception) {
            nearbyObj.add("hotels", JsonArray())
        }

        try {
            nearbyObj.add("restaurants", JsonParser.parseString(entity.restaurantsJson).asJsonArray)
        } catch (e: Exception) {
            nearbyObj.add("restaurants", JsonArray())
        }

        enrichData.add("nearby", nearbyObj)
        return enrichData
    }

    /**
     * Parse images list from entity.imagesJson.
     */
    fun getImagesList(entity: DestinationEntity): List<String> {
        val list = mutableListOf<String>()
        try {
            val array = JsonParser.parseString(entity.imagesJson).asJsonArray
            for (elem in array) {
                if (elem.isJsonPrimitive) {
                    list.add(elem.asString)
                }
            }
        } catch (e: Exception) {
            if (entity.coverImage.isNotBlank()) {
                list.add(entity.coverImage)
            }
        }
        return list
    }

    /**
     * Manually add an image URL / path to a destination in the Room database.
     */
    suspend fun addImage(context: Context, destinationId: String, imageUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = DestinationDatabase.getInstance(context)
            val dao = db.destinationDao()
            val entity = getDestination(context, destinationId) ?: return@withContext false

            val currentImages = getImagesList(entity).toMutableList()
            if (!currentImages.contains(imageUrl)) {
                currentImages.add(imageUrl)
                val jsonArray = JsonArray()
                currentImages.forEach { jsonArray.add(it) }
                entity.imagesJson = jsonArray.toString()
                if (entity.coverImage.isBlank()) {
                    entity.coverImage = imageUrl
                }
                entity.updatedAt = System.currentTimeMillis()
                dao.insert(entity)
                Log.d(TAG, "Added image to ${entity.name}: $imageUrl")
                return@withContext true
            }
            return@withContext false
        } catch (e: Exception) {
            Log.e(TAG, "Error adding image to destination $destinationId", e)
            return@withContext false
        }
    }

    /**
     * Manually remove an image URL / path from a destination in the Room database.
     */
    suspend fun removeImage(context: Context, destinationId: String, imageUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = DestinationDatabase.getInstance(context)
            val dao = db.destinationDao()
            val entity = getDestination(context, destinationId) ?: return@withContext false

            val currentImages = getImagesList(entity).toMutableList()
            val removed = currentImages.remove(imageUrl)
            if (removed) {
                val jsonArray = JsonArray()
                currentImages.forEach { jsonArray.add(it) }
                entity.imagesJson = jsonArray.toString()
                if (entity.coverImage == imageUrl) {
                    entity.coverImage = currentImages.firstOrNull() ?: ""
                }
                entity.updatedAt = System.currentTimeMillis()
                dao.insert(entity)
                Log.d(TAG, "Removed image from ${entity.name}: $imageUrl")
                return@withContext true
            }
            return@withContext false
        } catch (e: Exception) {
            Log.e(TAG, "Error removing image from destination $destinationId", e)
            return@withContext false
        }
    }

    /**
     * Manually set or change the primary cover image for a destination in Room database.
     */
    suspend fun setCoverImage(context: Context, destinationId: String, imageUrl: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val db = DestinationDatabase.getInstance(context)
            val dao = db.destinationDao()
            val entity = getDestination(context, destinationId) ?: return@withContext false

            entity.coverImage = imageUrl
            val currentImages = getImagesList(entity).toMutableList()
            if (!currentImages.contains(imageUrl)) {
                currentImages.add(0, imageUrl)
                val jsonArray = JsonArray()
                currentImages.forEach { jsonArray.add(it) }
                entity.imagesJson = jsonArray.toString()
            }
            entity.updatedAt = System.currentTimeMillis()
            dao.insert(entity)
            Log.d(TAG, "Updated cover image for ${entity.name} to: $imageUrl")
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Error setting cover image for destination $destinationId", e)
            return@withContext false
        }
    }

    /**
     * Force re-import all destinations and images from assets/destinations_preloaded.json
     * into the local Room database, updating existing records.
     */
    suspend fun reseedFromAssets(context: Context) = withContext(Dispatchers.IO) {
        ensurePrepopulated(context, force = true)
    }

    private fun sanitizeImageUri(context: Context, rawUri: String, destId: String): String {
        if (rawUri.isBlank()) return ""
        val trimmed = rawUri.trim()
        if (trimmed.contains(":\\") || trimmed.contains(":/")) {
            var cleanName = trimmed.substringAfterLast("/").substringAfterLast("\\")
            if (cleanName.contains(".")) {
                cleanName = cleanName.substringBeforeLast(".")
            }
            cleanName = cleanName.lowercase().replace(" ", "_").replace("-", "_")

            val resId = context.resources.getIdentifier(cleanName, "drawable", context.packageName)
            if (resId != 0) {
                return "android.resource://${context.packageName}/drawable/$cleanName"
            }
            if (destId.contains("ajanta") || cleanName.contains("ajanta")) {
                return "android.resource://${context.packageName}/drawable/ajanta_ellora"
            }
        }
        return trimmed
    }
}
