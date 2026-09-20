package com.echo.yatra.ai

import android.content.Context
import com.echo.yatra.database.DestinationDatabase
import com.echo.yatra.database.DestinationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/**
 * OfflineSpotEngine — High-performance on-device AI engine with conversational memory.
 *
 * Runs locally on the smartphone's processor with zero network latency (< 20ms).
 * Features:
 *  1. Multi-turn Conversational Memory: Tracks active destination and duration across queries.
 *  2. Full Destination Knowledge Base from Room DB (wiki summary, travel info, weather, budget, coordinates).
 *  3. No URLs, links, or video references — purely clean, formatted offline travel data.
 *  4. Missing Location Intelligence: Detects when a user searches for an un-cached/unknown location
 *     and directs them to Spot Online.
 *  5. Diverse query types: Place Guides, Attractions, Hotels, Dining, Itineraries, Weather, Packing, SOS, Tips.
 */
object OfflineSpotEngine {

    // ── Session Conversational Memory ──────────────────────────────────────
    var activeDestination: DestinationEntity? = null
    var activeDestinationName: String? = null
    var activeDurationDays: Int = 3

    fun clearMemory() {
        activeDestination = null
        activeDestinationName = null
        activeDurationDays = 3
    }

    /**
     * Processes a user query completely on-device without any internet connection.
     */
    suspend fun processQuery(
        context: Context,
        query: String,
        destinationName: String?
    ): String = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val lower = trimmed.lowercase(Locale.getDefault())

        // 0. Update duration memory if mentioned in this turn
        val mentionedDays = extractDurationDays(lower)
        if (mentionedDays != null) {
            activeDurationDays = mentionedDays
        }

        // 1. Check if user mentioned or searched for an explicit location
        val candidateLocation = extractCandidateLocation(query, lower)
        if (candidateLocation != null) {
            val matchedEntity = findDestinationInDatabase(context, candidateLocation)
            if (matchedEntity != null) {
                // Found in local Room memory! Update active destination memory
                activeDestination = matchedEntity
                activeDestinationName = matchedEntity.name
            } else {
                // User searched for a location NOT in local storage!
                return@withContext generateLocationNotFoundResponse(candidateLocation)
            }
        } else if (activeDestination == null && !destinationName.isNullOrBlank()) {
            // Initialize from intent parameter if available
            val matchedEntity = findDestinationInDatabase(context, destinationName)
            if (matchedEntity != null) {
                activeDestination = matchedEntity
                activeDestinationName = matchedEntity.name
            } else {
                activeDestinationName = destinationName
            }
        }

        val currentEntity = activeDestination

        // 2. Query Type: List All Offline Places in Local Storage
        if (isListDestinationsQuery(lower)) {
            return@withContext generateOfflinePlacesList(context)
        }

        // 3. Query Type: AI Packing Checklist Generator
        if (isPackingQuery(lower)) {
            return@withContext generatePackingChecklist(
                context = context,
                durationDays = activeDurationDays,
                entity = currentEntity,
                fallbackPlaceName = activeDestinationName ?: "Your Destination"
            )
        }

        // 4. Query Type: Day-by-Day Itinerary Planner
        if (isItineraryQuery(lower)) {
            if (currentEntity != null) {
                return@withContext generateOfflineItinerary(currentEntity, activeDurationDays)
            } else {
                return@withContext "Which destination would you like an itinerary for? For example: *'2 day itinerary for Ooty'* or *'plan for Goa'*."
            }
        }

        // 5. Query Type: Attractions & Sightseeing Places to Visit
        if (isAttractionsQuery(lower)) {
            if (currentEntity != null) {
                return@withContext formatAttractionsGuide(currentEntity)
            } else {
                return@withContext "Which place's attractions would you like to explore? Type: *'places to visit in Munnar'* or *'attractions in Goa'*."
            }
        }

        // 6. Query Type: Hotels & Accommodations
        if (isHotelsQuery(lower)) {
            if (currentEntity != null) {
                return@withContext formatHotelsGuide(currentEntity)
            } else {
                return@withContext "Which destination are you looking for stays in? For example: *'hotels in Ooty'* or *'where to stay in Manali'*."
            }
        }

        // 7. Query Type: Dining & Local Cuisine
        if (isDiningQuery(lower)) {
            if (currentEntity != null) {
                return@withContext formatDiningGuide(currentEntity)
            } else {
                return@withContext "Which destination's food recommendations would you like? Type: *'food in Goa'* or *'restaurants in Jaipur'*."
            }
        }

        // 8. Query Type: Weather & Best Time to Visit
        if (isWeatherQuery(lower)) {
            if (currentEntity != null) {
                return@withContext formatWeatherGuide(currentEntity)
            } else {
                return@withContext "Which location's weather would you like to check? For example: *'weather in Ooty'*."
            }
        }

        // 9. Query Type: Budget & Cost Estimation
        if (isBudgetQuery(lower)) {
            if (currentEntity != null) {
                return@withContext formatBudgetGuide(currentEntity, activeDurationDays)
            } else {
                return@withContext "Which trip's budget would you like to estimate? For example: *'budget for Goa'*."
            }
        }

        // 10. Query Type: Place Guide / Overview
        if (isPlaceGuideQuery(lower) || candidateLocation != null) {
            if (currentEntity != null) {
                return@withContext formatFullPlaceGuide(currentEntity)
            }
        }

        // 11. Query Type: Emergency SOS & Helplines
        if (isEmergencyQuery(lower)) {
            return@withContext generateEmergencyResponse(activeDestinationName)
        }

        // 12. Query Type: Travel Tips & Hacks
        if (isTipsQuery(lower)) {
            return@withContext generateTravelTipsResponse()
        }

        // 13. Query Type: Gratitude
        if (isGratitudeQuery(lower)) {
            val placeMention = if (activeDestinationName != null) " Happy travels in **$activeDestinationName**! 🌟" else ""
            return@withContext "You're very welcome! I'm always here offline on your device processor whenever you need travel guidance.$placeMention"
        }

        // 14. Query Type: Greetings & Capabilities
        if (isGreetingQuery(lower)) {
            return@withContext generateGreetingResponse(activeDestinationName)
        }

        // 15. Fallback Response (Context-aware)
        return@withContext generateContextualFallback(currentEntity, activeDestinationName)
    }

    // ── Location Extraction & Room Lookup ──────────────────────────────────

    fun extractCandidateLocation(query: String): String? {
        return extractCandidateLocation(query, query.lowercase(Locale.getDefault()))
    }

    private fun extractCandidateLocation(query: String, lower: String): String? {
        val clean = query.trim().trimEnd('?', '!', '.', ',')

        val patterns = listOf(
            Regex("""(?:pack\s+for\s+things\s+for|pack\s+things\s+for|pack\s+for)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:tell\s+me\s+about|about|guide\s+for|place\s+guides?\s+for|guide\s+to|travel\s+guide\s+for)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:places?\s+in|places?\s+to\s+visit\s+in|attractions?\s+in|sightseeing\s+in)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:hotels?\s+in|stays?\s+in|where\s+to\s+stay\s+in|resorts?\s+in)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:restaurants?\s+in|food\s+in|dining\s+in|what\s+to\s+eat\s+in)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:weather\s+in|weather\s+of|climate\s+in)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE),
            Regex("""(?:itinerary\s+for|trip\s+to|plan\s+for|travel\s+to|visit)\s+([a-zA-Z\s]+)""", RegexOption.IGNORE_CASE)
        )

        for (pat in patterns) {
            val match = pat.find(clean)
            if (match != null) {
                val raw = match.groupValues[1].trim()
                val candidate = cleanExtractedPlace(raw)
                if (candidate != null) return candidate
            }
        }

        // Direct single/two capitalized words query (e.g. "Paris", "Ooty", "New York")
        val words = clean.split(" ").filter { it.isNotBlank() }
        if (words.size in 1..3 && !isGeneralKeyword(lower)) {
            val firstWord = words[0].lowercase()
            val excludedVerbs = setOf("hi", "hello", "hey", "help", "pack", "guide", "emergency", "tips", "hacks", "budget", "weather", "itinerary", "places")
            if (firstWord !in excludedVerbs) {
                return clean
            }
        }

        return null
    }

    private fun cleanExtractedPlace(raw: String): String? {
        // Strip trailing duration like "for 3 days", "for a week"
        val stripped = raw
            .replace(Regex("""\s+for\s+\d+\s*days?.*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+for\s+(?:a\s+)?(?:week|weekend).*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+in\s+detail.*""", RegexOption.IGNORE_CASE), "")
            .trim()

        val stopWords = setOf("things", "this", "it", "here", "there", "me", "us", "today", "tomorrow", "now", "them", "place", "places", "trip", "vacation", "him", "her")
        if (stripped.isNotBlank() && stripped.lowercase() !in stopWords) {
            return stripped
        }
        return null
    }

    private fun isGeneralKeyword(lower: String): Boolean {
        return lower in listOf("hi", "hello", "hey", "help", "emergency", "sos", "travel hacks", "tips", "all places", "list places", "thank you", "thanks", "who are you")
    }

    private fun findDestinationInDatabase(context: Context, query: String): DestinationEntity? {
        return try {
            val dao = DestinationDatabase.getInstance(context).destinationDao()
            val trimmed = query.trim()
            dao.getDestinationByName(trimmed)
                ?: dao.searchSingleDestination(trimmed)
                ?: dao.getDestinationByIdIgnoreCase(trimmed.lowercase().replace(" ", "_"))
                ?: dao.allDestinations.firstOrNull {
                    it.name.equals(trimmed, ignoreCase = true) ||
                    it.name.lowercase().contains(trimmed.lowercase()) ||
                    trimmed.lowercase().contains(it.name.lowercase())
                }
        } catch (e: Exception) {
            null
        }
    }

    private fun generateLocationNotFoundResponse(candidate: String): String {
        return """
⚠️ **Location Not Found in Local Storage**

"**$candidate**" is not present in your on-device offline database.

Your offline memory contains comprehensive offline guides for top destinations across India (e.g., *Ooty, Munnar, Goa, Manali, Jaipur, Coorg, Ladakh, Agra, Varanasi, etc.*).

🌐 **Please try in Spot Online**: Switch to **Spot Online** (tap the mode toggle above or connect to the internet) to explore global locations with live AI intelligence!
        """.trimIndent()
    }

    // ── Intent Classifiers ─────────────────────────────────────────────────

    private fun isPackingQuery(text: String): Boolean {
        return text.contains("pack") || text.contains("checklist") ||
                text.contains("clothes") || text.contains("what to bring") ||
                text.contains("luggage") || text.contains("gear")
    }

    private fun isItineraryQuery(text: String): Boolean {
        return text.contains("itinerary") || text.contains("day plan") ||
                text.contains("tour plan") || text.contains("schedule") ||
                text.contains("plan for")
    }

    private fun isAttractionsQuery(text: String): Boolean {
        return text.contains("attraction") || text.contains("places to visit") ||
                text.contains("what to see") || text.contains("sightseeing") ||
                text.contains("top spots") || text.contains("viewpoint") ||
                text.contains("monuments")
    }

    private fun isHotelsQuery(text: String): Boolean {
        return text.contains("hotel") || text.contains("stay") ||
                text.contains("resort") || text.contains("accommodation") ||
                text.contains("where to sleep") || text.contains("lodge") ||
                text.contains("homestay")
    }

    private fun isDiningQuery(text: String): Boolean {
        return text.contains("food") || text.contains("restaurant") ||
                text.contains("dining") || text.contains("eat") ||
                text.contains("cuisine") || text.contains("cafe") ||
                text.contains("dish") || text.contains("delicacy")
    }

    private fun isWeatherQuery(text: String): Boolean {
        return text.contains("weather") || text.contains("temperature") ||
                text.contains("climate") || text.contains("season") ||
                text.contains("best time to visit") || text.contains("when to visit")
    }

    private fun isBudgetQuery(text: String): Boolean {
        return text.contains("budget") || text.contains("cost") ||
                text.contains("how much") || text.contains("expense") ||
                text.contains("price") || text.contains("affordable")
    }

    private fun isPlaceGuideQuery(text: String): Boolean {
        return text.contains("place guide") || text.contains("guide") ||
                text.contains("overview") || text.contains("tell me about") ||
                text.contains("about") || text.contains("details") ||
                text.contains("explore") || text.contains("information")
    }

    private fun isEmergencyQuery(text: String): Boolean {
        return text.contains("emergency") || text.contains("sos") ||
                text.contains("police") || text.contains("hospital") ||
                text.contains("doctor") || text.contains("ambulance") ||
                text.contains("helpline") || text.contains("danger") ||
                text.contains("safety") || text.contains("unsafe")
    }

    private fun isTipsQuery(text: String): Boolean {
        return text.contains("tip") || text.contains("hack") ||
                text.contains("advice") || text.contains("cheaper") ||
                text.contains("travel trick")
    }

    private fun isListDestinationsQuery(text: String): Boolean {
        return text.contains("all places") || text.contains("list places") ||
                text.contains("show destinations") || text.contains("what destinations") ||
                text.contains("offline destinations") || text.contains("available places") ||
                text.contains("places you know") || text.contains("show places")
    }

    private fun isGratitudeQuery(text: String): Boolean {
        return text.contains("thank") || text.contains("thanks") ||
                text.contains("awesome") || text.contains("great") ||
                text.contains("cool") || text.contains("helpful") ||
                text.contains("good job")
    }

    private fun isGreetingQuery(text: String): Boolean {
        val words = text.split(" ", "?", "!", ".").filter { it.isNotBlank() }
        if (words.any { it in listOf("hi", "hello", "hey", "hola", "namaste", "greetings", "yo") }) {
            return true
        }
        return text.contains("who are you") || text.contains("what can you do") || text.contains("help")
    }

    // ── Response Builders (No Links or Videos) ─────────────────────────────

    /**
     * Complete Full Destination Guide without URLs or video references.
     */
    private fun formatFullPlaceGuide(entity: DestinationEntity): String {
        val sb = StringBuilder()
        sb.append("📍 **${entity.name}** (${entity.location})\n")
        sb.append("🏷️ Category: ${entity.category}  •  ⭐ Rating: ${entity.rating}\n")
        sb.append("💰 Estimated Budget: ${entity.budget}\n")
        if (entity.latitude != 0.0 && entity.longitude != 0.0) {
            sb.append("🧭 Coords: ${String.format(Locale.US, "%.4f", entity.latitude)}° N, ${String.format(Locale.US, "%.4f", entity.longitude)}° E\n")
        }
        sb.append("\n")

        // Clean Wiki Overview (no links or HTML)
        if (entity.wikiSummary.isNotBlank()) {
            val clean = cleanText(entity.wikiSummary)
            val snippet = if (clean.length > 350) clean.take(350) + "..." else clean
            sb.append("📖 **Overview & History**\n$snippet\n\n")
        }

        // Travel Info & Timing
        if (entity.travelInfo.isNotBlank()) {
            sb.append("🗓️ **Travel Info & Best Timing**\n${cleanText(entity.travelInfo)}\n\n")
        }

        // Weather
        sb.append("⛅ **Weather**: ${entity.weatherCondition}, typically around ${entity.weatherTempC}°C\n\n")

        // Top Attractions
        val attractions = parseAttractions(entity.placesToVisitJson)
        if (attractions.isNotEmpty()) {
            sb.append("🌟 **Top Attractions**\n")
            attractions.take(4).forEach { item ->
                val dist = if (item.distanceKm != null) " (${item.distanceKm} km away)" else ""
                val hrs = if (!item.hours.isNullOrBlank()) " • Hours: ${item.hours}" else ""
                sb.append("• **${item.name}**$dist$hrs\n")
            }
            sb.append("\n")
        }

        // Stays & Accommodations
        val hotels = parseHotels(entity.hotelsJson)
        if (hotels.isNotEmpty()) {
            sb.append("🏨 **Recommended Stays**\n")
            hotels.take(3).forEach { h ->
                val price = if (!h.price.isNullOrBlank()) " • ${h.price}" else ""
                val rating = if (h.rating != null) " • ⭐ ${h.rating}" else ""
                sb.append("• **${h.name}**$rating$price\n")
            }
            sb.append("\n")
        }

        // Restaurants & Dining
        val restaurants = parseRestaurants(entity.restaurantsJson)
        if (restaurants.isNotEmpty()) {
            sb.append("🍜 **Food & Dining Spots**\n")
            restaurants.take(3).forEach { r ->
                val cuisine = if (!r.cuisine.isNullOrBlank()) " (${r.cuisine})" else ""
                val price = if (!r.price.isNullOrBlank()) " • ${r.price}" else ""
                sb.append("• **${r.name}**$cuisine$price\n")
            }
            sb.append("\n")
        }

        sb.append("💡 *Tip: Ask me for a packing checklist, a 2-day itinerary, or weather advice for ${entity.name}!*")
        return sb.toString()
    }

    /**
     * Dedicated Attractions Guide.
     */
    private fun formatAttractionsGuide(entity: DestinationEntity): String {
        val attractions = parseAttractions(entity.placesToVisitJson)
        val sb = StringBuilder()
        sb.append("🌟 **Top Attractions to Visit in ${entity.name}**\n\n")

        if (attractions.isNotEmpty()) {
            attractions.forEachIndexed { idx, item ->
                sb.append("${idx + 1}. **${item.name}**\n")
                if (item.distanceKm != null) sb.append("   • Distance: ~${item.distanceKm} km from central hub\n")
                if (!item.hours.isNullOrBlank()) sb.append("   • Timing: ${item.hours}\n")
                if (!item.address.isNullOrBlank()) sb.append("   • Location: ${item.address}\n")
                sb.append("\n")
            }
        } else {
            sb.append("Explore the central landmarks, scenic heritage streets, viewpoints, and nature trails across ${entity.name}.\n\n")
        }

        sb.append("💡 *Type 'hotels in ${entity.name}' or 'pack for ${entity.name}' to continue planning!*")
        return sb.toString()
    }

    /**
     * Dedicated Hotels & Stays Guide.
     */
    private fun formatHotelsGuide(entity: DestinationEntity): String {
        val hotels = parseHotels(entity.hotelsJson)
        val sb = StringBuilder()
        sb.append("🏨 **Where to Stay in ${entity.name}**\n")
        sb.append("Estimated Budget Class: ${entity.budget}\n\n")

        if (hotels.isNotEmpty()) {
            hotels.forEachIndexed { idx, h ->
                sb.append("${idx + 1}. **${h.name}**\n")
                if (h.rating != null) sb.append("   • Rating: ⭐ ${h.rating} / 5.0\n")
                if (!h.price.isNullOrBlank()) sb.append("   • Approx Rate: ${h.price} / night\n")
                if (!h.address.isNullOrBlank()) sb.append("   • Area: ${h.address}\n")
                sb.append("\n")
            }
        } else {
            sb.append("• **Central Heritage Stays**: Best for walking distance to attractions & transport hubs.\n")
            sb.append("• **Scenic Valley & Nature Resorts**: Ideal for quiet mountain/beach relaxation.\n\n")
        }

        sb.append("💡 *Always reserve hill and coastal stays in advance during festive weekends!*")
        return sb.toString()
    }

    /**
     * Dedicated Dining & Local Food Guide.
     */
    private fun formatDiningGuide(entity: DestinationEntity): String {
        val restaurants = parseRestaurants(entity.restaurantsJson)
        val sb = StringBuilder()
        sb.append("🍜 **Food & Dining Recommendations in ${entity.name}**\n\n")

        if (restaurants.isNotEmpty()) {
            restaurants.forEachIndexed { idx, r ->
                sb.append("${idx + 1}. **${r.name}**\n")
                if (!r.cuisine.isNullOrBlank()) sb.append("   • Cuisine: ${r.cuisine}\n")
                if (r.rating != null) sb.append("   • Rating: ⭐ ${r.rating}\n")
                if (!r.price.isNullOrBlank()) sb.append("   • Avg Price: ${r.price}\n")
                if (!r.address.isNullOrBlank()) sb.append("   • Address: ${r.address}\n")
                sb.append("\n")
            }
        } else {
            sb.append("• Sample the celebrated regional specialty dishes and authentic breakfast corners.\n")
            sb.append("• Visit the local marketplace for artisanal street food, warm tea, and fresh bakery goods.\n\n")
        }

        sb.append("💡 *Tip: Check food ratings and prefer bustling eateries where fresh meals are cooked continuously.*")
        return sb.toString()
    }

    /**
     * Dedicated Weather & Climate Guide.
     */
    private fun formatWeatherGuide(entity: DestinationEntity): String {
        val sb = StringBuilder()
        sb.append("⛅ **Weather & Best Time to Visit: ${entity.name}**\n\n")
        sb.append("• **Current Profile**: ${entity.weatherCondition}\n")
        sb.append("• **Typical Temperature**: Around ${entity.weatherTempC}°C\n")
        sb.append("• **Category Climate**: ${entity.category}\n\n")

        if (entity.travelInfo.isNotBlank()) {
            sb.append("🗓️ **Season Advice**:\n${cleanText(entity.travelInfo)}\n\n")
        }

        sb.append("🎒 *Ask me: 'pack for ${entity.name}' to generate a weather-tailored packing checklist!*")
        return sb.toString()
    }

    /**
     * Dedicated Budget Guide.
     */
    private fun formatBudgetGuide(entity: DestinationEntity, days: Int): String {
        val sb = StringBuilder()
        sb.append("💰 **Budget Estimation for ${entity.name}** (${days} Days)\n\n")
        sb.append("• **Total Estimated Range**: ${entity.budget}\n")

        val numBudget = entity.budget.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 15000
        val perDay = Math.round(numBudget.toDouble() / maxOf(1, days)).toInt()

        sb.append("• **Estimated Daily Pace**: ~₹ %,d / day\n".format(perDay))
        sb.append("• **Suggested Category Split**:\n")
        sb.append("  🏨 Stays & Accommodation: 35% (~₹ %,d)\n".format((numBudget * 0.35).toInt()))
        sb.append("  🚗 Fuel & Local Transit: 25% (~₹ %,d)\n".format((numBudget * 0.25).toInt()))
        sb.append("  🍔 Food & Dining: 20% (~₹ %,d)\n".format((numBudget * 0.20).toInt()))
        sb.append("  🎟️ Attractions & Entry Fees: 10% (~₹ %,d)\n".format((numBudget * 0.10).toInt()))
        sb.append("  🛡️ Safety Reserve / Buffer: 10% (~₹ %,d)\n\n".format((numBudget * 0.10).toInt()))

        sb.append("💡 *Pro Tip: Use Yatra's Budget Planner to track expenses and top up your Piggy Bank!*")
        return sb.toString()
    }

    /**
     * Offline Day-by-Day Itinerary Planner.
     */
    private fun generateOfflineItinerary(entity: DestinationEntity, days: Int): String {
        val attractions = parseAttractions(entity.placesToVisitJson)
        val restaurants = parseRestaurants(entity.restaurantsJson)
        val hotels = parseHotels(entity.hotelsJson)

        val sb = StringBuilder()
        sb.append("🗺️ **${days}-Day Tailored Itinerary: ${entity.name}**\n")
        sb.append("*Generated on-device from your local Room database*\n\n")

        val stayName = hotels.firstOrNull()?.name ?: "${entity.name} Central Residency"
        sb.append("🏨 **Base Accommodation**: $stayName\n\n")

        val totalDays = days.coerceIn(1, 7)
        for (day in 1..totalDays) {
            sb.append("📅 **Day $day: Explore & Experience**\n")
            val attIndex1 = ((day - 1) * 2) % maxOf(1, attractions.size)
            val attIndex2 = ((day - 1) * 2 + 1) % maxOf(1, attractions.size)

            val sight1 = attractions.getOrNull(attIndex1)?.name ?: "Central Landmark & Heritage Promenade"
            val sight2 = attractions.getOrNull(attIndex2)?.name ?: "Scenic Viewpoint & Sunset Walk"
            val dining = restaurants.getOrNull(day % maxOf(1, restaurants.size))?.name ?: "Authentic Local Cuisine Diner"

            sb.append("• **Morning (08:30 AM)**: Breakfast & visit **$sight1**\n")
            sb.append("• **Afternoon (01:00 PM)**: Lunch & specialties at **$dining**\n")
            sb.append("• **Evening (04:30 PM)**: Golden hour at **$sight2**\n")
            sb.append("• **Night (08:00 PM)**: Stroll through local craft bazaars & relaxed dinner\n\n")
        }

        sb.append("💡 *Need packing ideas? Just say: 'pack for ${entity.name}'!*")
        return sb.toString()
    }

    /**
     * Smart AI Packing Checklist Generator.
     */
    private fun generatePackingChecklist(
        context: Context,
        durationDays: Int,
        entity: DestinationEntity?,
        fallbackPlaceName: String
    ): String {
        val placeName = entity?.name ?: fallbackPlaceName
        val days = durationDays.coerceIn(1, 30)
        val climate = classifyClimate(placeName, entity?.category ?: "")

        val sb = StringBuilder()
        sb.append("🎒 **Smart Packing Checklist: $placeName** (${days} Days)\n")
        sb.append("*Tailored on-device for ${climate.title}*\n\n")

        // 1. Clothing
        sb.append("👕 **Clothing & Outfits (${days} Days)**\n")
        when (climate.type) {
            ClimateType.COLD_HILL_STATION -> {
                sb.append("• ${days + 1}x Thermal base inners & warm layers\n")
                sb.append("• 1-2x Heavy fleece jacket or woolen sweater\n")
                sb.append("• 1x Windproof/waterproof jacket\n")
                sb.append("• Woolen socks (at least ${days} pairs) & gloves\n")
                sb.append("• Sturdy walking/hiking boots with good grip\n")
                sb.append("• Beanie / monkey cap & muffler\n")
            }
            ClimateType.BEACH_COASTAL -> {
                sb.append("• ${days + 1}x Breathable cotton/linen shirts & shorts\n")
                sb.append("• 1-2x Swimwear or board shorts\n")
                sb.append("• 1x Light evening jacket / shrug (breezy coast nights)\n")
                sb.append("• Flip-flops or waterproof sandals\n")
                sb.append("• UV protection sunglasses & wide-brim sun hat\n")
                sb.append("• Microfiber quick-dry beach towel\n")
            }
            ClimateType.ADVENTURE_TREK -> {
                sb.append("• ${days}x Quick-dry moisture-wicking polyester tees\n")
                sb.append("• 2x Stretchable trekking cargo pants\n")
                sb.append("• 1x Waterproof rain poncho / jacket\n")
                sb.append("• Ankle-support trekking shoes with deep treads\n")
                sb.append("• Anti-leech / moisture socks (if monsoons)\n")
            }
            ClimateType.HERITAGE_CITY -> {
                sb.append("• ${days + 1}x Modest, comfortable cotton wear (temple/monument friendly)\n")
                sb.append("• 1x Light scarf/dupatta for religious sites\n")
                sb.append("• Breathable, comfortable sneakers or walking shoes\n")
                sb.append("• Sunglasses & cap for daytime heritage walks\n")
            }
        }

        // 2. Toiletries
        sb.append("\n🧴 **Toiletries & Personal Care**\n")
        if (climate.type == ClimateType.COLD_HILL_STATION) {
            sb.append("• High-moisture cold cream & body lotion\n")
            sb.append("• Hydrating lip balm (SPF protection)\n")
        } else {
            sb.append("• Broad-spectrum Sunscreen (SPF 50+ PA+++)\n")
            sb.append("• Aloe vera soothing gel (for sunburn/tanning)\n")
        }
        sb.append("• Insect / mosquito repellent cream (Odomos)\n")
        sb.append("• Travel-size toothbrush, toothpaste & shampoo\n")
        sb.append("• Wet wipes & hand sanitizer\n")

        // 3. Electronics
        sb.append("\n🔌 **Gadgets & Electronics**\n")
        sb.append("• High-capacity Power Bank (10,000+ mAh) with cables\n")
        sb.append("• Universal adapter / multi-pin plug\n")
        sb.append("• Camera + extra memory card & batteries\n")
        sb.append("• Waterproof mobile pouch / zip-lock bags\n")

        // 4. Medicine & First Aid
        sb.append("\n💊 **Health & Medical Kit**\n")
        if (climate.type == ClimateType.COLD_HILL_STATION || climate.type == ClimateType.ADVENTURE_TREK) {
            sb.append("• Motion sickness pills (Avomine) for winding ghat roads\n")
        }
        sb.append("• Pain relievers (Paracetamol / Combiflam)\n")
        sb.append("• Antacid & ORS / Electral hydration sachets\n")
        sb.append("• Band-aids, antiseptic cream & personal medications\n")

        // 5. Documents & Cash
        sb.append("\n📄 **Documents & Cash**\n")
        sb.append("• Government Photo ID (Aadhaar / Voter ID / Passport) + copy\n")
        sb.append("• Physical Cash (₹2,000–₹5,000 in smaller notes for hill tolls/local tea stalls)\n")
        sb.append("• Offline saved booking vouchers and tickets\n")

        sb.append("\n💡 *Pro Tip: Roll your clothes instead of folding to save 30% bag space and prevent creases!*")
        return sb.toString()
    }

    /**
     * Lists all destinations currently present in local Room memory.
     */
    private fun generateOfflinePlacesList(context: Context): String {
        return try {
            val dao = DestinationDatabase.getInstance(context).destinationDao()
            val all = dao.allDestinations
            if (all.isEmpty()) {
                "No destinations preloaded in local database yet."
            } else {
                val sb = StringBuilder()
                sb.append("📚 **Available Offline Destinations (${all.size} Total)**\n")
                sb.append("*Stored in your smartphone's on-device memory:*\n\n")

                val grouped = all.groupBy { it.category.ifBlank { "General" } }
                grouped.forEach { (category, list) ->
                    sb.append("🔹 **$category** (${list.size}):\n")
                    sb.append(list.take(8).joinToString(", ") { it.name })
                    if (list.size > 8) sb.append(" + ${list.size - 8} more")
                    sb.append("\n\n")
                }

                sb.append("💡 *Just tap or type any destination name (e.g. 'tell me about Munnar') to view its offline guide!*")
                sb.toString()
            }
        } catch (e: Exception) {
            "Stored offline destinations include: Ooty, Munnar, Goa, Manali, Jaipur, Coorg, Ladakh, Agra, Varanasi, Kodaikanal, and 80+ more across India!"
        }
    }

    private fun generateEmergencyResponse(destinationName: String?): String {
        val dest = destinationName?.takeIf { it.isNotBlank() } ?: "India"
        return """
🚨 **Emergency SOS & Helplines ($dest)**
• **National Emergency Helpline**: 📞 112 (Universal All-in-One)
• **Police Control Room**: 📞 100
• **Ambulance Service**: 📞 102 / 108
• **Women's Safety Helpline**: 📞 1091
• **National Tourist Helpline**: 📞 1363 (24/7 Toll-Free, Multilingual)
• **Railway Protection Force (RPF)**: 📞 139

🛡️ **Crucial Offline Safety Tips**:
1. Save your hotel's exact address and contact card in your photo gallery.
2. In remote hill roads or forest corridors, keep ₹500–₹1,000 cash for private emergency fuel/mechanics.
3. Share your live trip itinerary with family before entering weak network zones.
        """.trimIndent()
    }

    private fun generateTravelTipsResponse(): String {
        return """
💡 **SPOT's Top Offline Travel Hacks**:
1. **Offline Maps**: Always pre-download offline Google Maps or rely on Yatra's built-in 3D Earth Explorer before leaving your hotel Wi-Fi.
2. **ATM Availability**: Hill stations often have ATMs running out of cash during weekends. Withdraw enough before starting ghat climbs.
3. **Local Transport**: Prefer state transport buses (KSRTC, HRTC, SETC) or pre-paid taxi counters at railway stations over unmetered private autos.
4. **Early Morning Rule**: Popular viewpoints (e.g. Doddabetta, Tiger Hill, Calangute) are crowded by 11 AM. Arrive by 7:30 AM for misty, crowd-free views.
5. **Packing Tip**: Always keep a lightweight 10,000 mAh power bank in your daypack!
        """.trimIndent()
    }

    private fun generateGreetingResponse(destinationName: String?): String {
        val loc = if (!destinationName.isNullOrBlank()) {
            "I'm currently tracking **$destinationName** in our active conversation memory!"
        } else {
            "Where would you like to travel next?"
        }

        return """
Hey there! I'm **SPOT**, your on-device travel companion. ⚡

I'm running **100% offline on your phone's processor**, giving you instant travel insights with zero internet or server delays!

Here is what you can ask me:
• 📍 **Place Guide**: *"tell me about Ooty"* or *"place guide"*
• 🎒 **AI Packing**: *"pack for 3 days"*
• 🌟 **Attractions**: *"places to visit in Goa"*
• 🏨 **Hotels & Stays**: *"where to stay in Munnar"*
• 🍜 **Food & Dining**: *"local food in Jaipur"*
• 🗺️ **Itinerary**: *"2 day itinerary"*
• 🚨 **Emergency SOS**: *"helplines"*
• 📚 **Offline Library**: *"show all destinations"*

$loc
        """.trimIndent()
    }

    private fun generateContextualFallback(entity: DestinationEntity?, placeName: String?): String {
        return if (entity != null) {
            """
I'm here in offline mode tracking **${entity.name}**! ⚡

You can ask me:
• *"Give me the place guide for ${entity.name}"*
• *"Top attractions to visit in ${entity.name}"*
• *"What should I pack for ${entity.name}?"*
• *"Where to stay / hotels"*
• *"Restaurants and local food"*
• *"2-day itinerary plan"*
• *"Emergency helplines"*
            """.trimIndent()
        } else if (!placeName.isNullOrBlank()) {
            """
I'm assisting you offline with **$placeName**! ⚡

You can ask me:
• *"Pack for $placeName for 3 days"*
• *"Top attractions in $placeName"*
• *"Travel tips & helplines"*
            """.trimIndent()
        } else {
            """
I'm operating in **On-Device Offline Mode** powered by your phone's processor! ⚡

Ask me about any destination in local storage:
• *"Pack for Ooty for 3 days"*
• *"Tell me about Munnar"*
• *"Places to visit in Goa"*
• *"Show all offline destinations"*
• *"Emergency contacts"*
            """.trimIndent()
        }
    }

    // ── Helper Extractors & Parsers ────────────────────────────────────────

    private fun cleanText(raw: String): String {
        return raw
            .replace(Regex("<.*?>"), "") // Strip HTML tags
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace(Regex("https?://\\S+"), "") // Strip all URLs
            .trim()
    }

    private fun extractDurationDays(text: String): Int? {
        val regex = Regex("""(\d+)\s*(day|days|d)""")
        val match = regex.find(text)
        if (match != null) {
            val num = match.groupValues[1].toIntOrNull()
            if (num != null && num in 1..30) return num
        }
        if (text.contains("weekend")) return 2
        if (text.contains("week")) return 7
        return null
    }

    private data class AttractionItem(
        val name: String,
        val distanceKm: Double? = null,
        val hours: String? = null,
        val address: String? = null
    )

    private fun parseAttractions(rawJson: String?): List<AttractionItem> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        val list = mutableListOf<AttractionItem>()
        try {
            val array = JSONArray(rawJson)
            for (i in 0 until array.length()) {
                val opt = array.opt(i)
                if (opt is JSONObject) {
                    val name = opt.optString("name")
                    val dist = if (opt.has("distance_km")) opt.optDouble("distance_km") else null
                    val hrs = opt.optString("visiting_hours")
                    val addr = opt.optString("address")
                    if (name.isNotBlank()) list.add(AttractionItem(name, dist, hrs, addr))
                } else if (opt is String && opt.isNotBlank()) {
                    list.add(AttractionItem(opt))
                }
            }
        } catch (e: Exception) {
            // Ignore parse errors
        }
        return list
    }

    private data class HotelItem(
        val name: String,
        val rating: Double? = null,
        val price: String? = null,
        val address: String? = null
    )

    private fun parseHotels(rawJson: String?): List<HotelItem> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        val list = mutableListOf<HotelItem>()
        try {
            val array = JSONArray(rawJson)
            for (i in 0 until array.length()) {
                val opt = array.opt(i)
                if (opt is JSONObject) {
                    val name = opt.optString("name")
                    val rating = if (opt.has("rating")) opt.optDouble("rating") else null
                    val price = opt.optString("price_per_night")
                    val addr = opt.optString("address")
                    if (name.isNotBlank()) list.add(HotelItem(name, rating, price, addr))
                } else if (opt is String && opt.isNotBlank()) {
                    list.add(HotelItem(opt))
                }
            }
        } catch (e: Exception) {
            // Ignore parse errors
        }
        return list
    }

    private data class RestaurantItem(
        val name: String,
        val cuisine: String? = null,
        val rating: Double? = null,
        val price: String? = null,
        val address: String? = null
    )

    private fun parseRestaurants(rawJson: String?): List<RestaurantItem> {
        if (rawJson.isNullOrBlank() || rawJson == "[]") return emptyList()
        val list = mutableListOf<RestaurantItem>()
        try {
            val array = JSONArray(rawJson)
            for (i in 0 until array.length()) {
                val opt = array.opt(i)
                if (opt is JSONObject) {
                    val name = opt.optString("name")
                    val cuisine = opt.optString("cuisine")
                    val rating = if (opt.has("rating")) opt.optDouble("rating") else null
                    val price = opt.optString("price_for_two")
                    val addr = opt.optString("address")
                    if (name.isNotBlank()) list.add(RestaurantItem(name, cuisine, rating, price, addr))
                } else if (opt is String && opt.isNotBlank()) {
                    list.add(RestaurantItem(opt))
                }
            }
        } catch (e: Exception) {
            // Ignore parse errors
        }
        return list
    }

    private fun classifyClimate(placeName: String, category: String): ClimateConfig {
        val p = placeName.lowercase()
        val c = category.lowercase()

        return when {
            p.contains("ooty") || p.contains("manali") || p.contains("shimla") ||
            p.contains("munnar") || p.contains("kodaikanal") || p.contains("ladakh") ||
            p.contains("darjeeling") || c.contains("hill") || c.contains("mountain") -> {
                ClimateConfig("Cool Hill Station / High Elevation", ClimateType.COLD_HILL_STATION)
            }
            p.contains("goa") || p.contains("varkala") || p.contains("gokarna") ||
            p.contains("pondicherry") || p.contains("alappuzha") || p.contains("andaman") ||
            c.contains("beach") || c.contains("coastal") -> {
                ClimateConfig("Sunny Coastal / Beach Paradise", ClimateType.BEACH_COASTAL)
            }
            p.contains("wayanad") || p.contains("coorg") || p.contains("rishikesh") ||
            p.contains("meghalaya") || c.contains("trek") || c.contains("adventure") -> {
                ClimateConfig("Lush Nature & Trekking Forest", ClimateType.ADVENTURE_TREK)
            }
            else -> {
                ClimateConfig("Culture, City & Heritage", ClimateType.HERITAGE_CITY)
            }
        }
    }

    private enum class ClimateType {
        COLD_HILL_STATION,
        BEACH_COASTAL,
        ADVENTURE_TREK,
        HERITAGE_CITY
    }

    private data class ClimateConfig(val title: String, val type: ClimateType)

    /**
     * Generates an offline postcard caption for the specified destination, style, and language.
     */
    fun generatePostcardCaption(
        destination: String,
        styleIndex: Int = 0,
        language: String = "en"
    ): String {
        val place = destination.trim().ifBlank { "this wonderland" }
        return when (language.lowercase()) {
            "ml" -> when (styleIndex % 4) {
                0 -> "മനസ്സിൽ മായാത്ത ഓർമ്മകളുമായി $place-ൽ ഒരു സായാഹ്നം. ✨"
                1 -> "$place-ലേക്ക് ഒരു ട്രിപ്പ് പോയാൽ മനസ്സ് ഫുൾ റീഫ്രഷ്! 🎒"
                2 -> "കാഴ്ചകളുടെയും സാഹസികതയുടെയും നാട്ടിൽ — $place ഡയറീസ്! 🏔️"
                else -> "$place. സ്നേഹവും ശാന്തതയും മാത്രം. 🌿"
            }
            "hi" -> when (styleIndex % 4) {
                0 -> "वादियों की खूबसूरती और $place के हसीन लम्हे। दिल को छू लेने वाला सफर। ✨"
                1 -> "जिंदगी ना मिलेगी दोबारा, इसलिए निकल पड़े $place की गलियों में! 🎒"
                2 -> "सपनों का शहर और एक नया एडवेंचर — $place डायरीज़! 🏔️"
                else -> "$place. सुकून और बेफिक्री के कुछ खास पल। 🌿"
            }
            "ta" -> when (styleIndex % 4) {
                0 -> "$place-ன் அழகிய நினைவுகள் இதயத்தில் என்றும் நிலைத்திருக்கும். ✨"
                1 -> "ஒரு சிறிய இடைவேளை, $place-ல் ஒரு அருமையான பயணம்! 🎒"
                2 -> "புதிய பாதைகள், புதிய அனுபவங்கள் — $place பயணம்! 🏔️"
                else -> "$place. அமைதி மற்றும் பேரழகு. 🌿"
            }
            "kn" -> when (styleIndex % 4) {
                0 -> "$place-ನ ಸುಂದರ ನೆನಪುಗಳು ಸದಾ ಹಸಿರಾಗಿರಲಿ. ಸುಂದರ ಪಯಣ. ✨"
                1 -> "ಜೀವನದಲ್ಲಿ ಹೊಸ ಉತ್ಸಾಹ ತುಂಬಿದ $place ಪ್ರವಾಸ! 🎒"
                2 -> "ಹೊಸ ದಾರಿಗಳು, ಅದ್ಭುತ ಅನುಭವಗಳು — $place ಡೈರಿ! 🏔️"
                else -> "$place. ಶಾಂತಿ ಮತ್ತು ಪ್ರಾಕೃತಿಕ ಸೌಂದರ್ಯ. 🌿"
            }
            else -> when (styleIndex % 4) {
                0 -> "Lost in the timeless whispers and golden horizons of $place. A journey etched forever in memory. ✨"
                1 -> "Current status: Unreachable and completely enchanted by $place. Vacation mode: ON! 🎒"
                2 -> "Chasing wild horizons and unforgettable adventures across $place. Keep exploring! 🏔️"
                else -> "$place. Pure bliss and tranquil moments. 🌿"
            }
        }
    }
}
