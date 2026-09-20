package com.echo.yatra.ai

import java.util.Locale

/**
 * Data model for a dynamic, frosted-glass quick suggestion chip.
 */
data class QuickSuggestionChip(
    val label: String,
    val query: String,
    val colorHex: String = "#38BDF8"
)

/**
 * SpotSuggestionEngine — Context-Aware Dynamic Suggestion Engine for SPOT.
 * Generates proactive, next-step suggestion chips adapted to:
 * 1. Current operational mode (Spot Online vs Spot Offline)
 * 2. Active conversational destination memory (e.g. "Goa", "Munnar", "Jaipur", "Tokyo")
 * 3. Topic of the latest user query and assistant response (Attractions, Stays, Food, Itinerary, Weather, Budget, SOS)
 */
object SpotSuggestionEngine {

    fun generateSuggestions(
        isOffline: Boolean,
        activeDestination: String?,
        lastUserQuery: String? = null,
        lastResponse: String? = null,
        currentLocality: String? = null
    ): List<QuickSuggestionChip> {
        val dest = activeDestination?.trim()?.takeIf { it.isNotBlank() }

        // If no prior chat exchange, generate initial mode-based suggestions
        if (lastResponse.isNullOrBlank()) {
            val base = getInitialSuggestions(isOffline, dest).toMutableList()
            if (!isOffline && !currentLocality.isNullOrBlank()) {
                if (dest != null) {
                    base.add(0, QuickSuggestionChip("🚗 Route from $currentLocality", "How do I travel from $currentLocality to $dest? Driving distance, route and transport options", "#FB923C"))
                } else {
                    base.add(0, QuickSuggestionChip("📍 What's near $currentLocality?", "What are the best attractions and hidden places to visit near $currentLocality?", "#34D399"))
                    base.add(1, QuickSuggestionChip("🍜 Food in $currentLocality", "Best local food, cafes and restaurants in $currentLocality", "#F472B6"))
                }
            }
            return base
        }

        val combined = ((lastUserQuery ?: "") + " " + lastResponse).lowercase(Locale.getDefault())

        val followUps = when {
            isAttractionsContext(combined) -> getAttractionsFollowUps(isOffline, dest).toMutableList()
            isHotelsContext(combined) -> getHotelsFollowUps(isOffline, dest).toMutableList()
            isDiningContext(combined) -> getDiningFollowUps(isOffline, dest).toMutableList()
            isItineraryContext(combined) -> getItineraryFollowUps(isOffline, dest).toMutableList()
            isPackingContext(combined) -> getPackingFollowUps(isOffline, dest).toMutableList()
            isWeatherContext(combined) -> getWeatherFollowUps(isOffline, dest).toMutableList()
            isBudgetContext(combined) -> getBudgetFollowUps(isOffline, dest).toMutableList()
            isEmergencyContext(combined) -> getEmergencyFollowUps(isOffline, dest).toMutableList()
            else -> getContextualFallbackSuggestions(isOffline, dest).toMutableList()
        }

        if (!isOffline && !currentLocality.isNullOrBlank()) {
            if (dest != null && !dest.equals(currentLocality, ignoreCase = true)) {
                followUps.add(QuickSuggestionChip("🚗 Distance from $currentLocality", "What is the travel distance, drive time and route from $currentLocality to $dest?", "#FB923C"))
            } else {
                followUps.add(QuickSuggestionChip("📍 Sights near $currentLocality", "Top attractions and sights near $currentLocality", "#34D399"))
            }
        }

        return followUps
    }

    // ── Initial State Suggestions ──────────────────────────────────────────────

    private fun getInitialSuggestions(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        return if (!isOffline) {
            // Online Mode Initial
            if (dest != null) {
                listOf(
                    QuickSuggestionChip("🌐 Live Intel for $dest", "Give me the latest live travel guide, highlights and essential tips for $dest", "#38BDF8"),
                    QuickSuggestionChip("🌟 Top Attractions", "Top attractions and must-visit places in $dest", "#FBBF24"),
                    QuickSuggestionChip("🌤️ Live Weather & Radar", "Current live weather and 5-day forecast in $dest", "#34D399"),
                    QuickSuggestionChip("🏨 Stays & Best Deals", "Top rated hotels, resorts, and stays in $dest", "#A78BFA"),
                    QuickSuggestionChip("🍜 Iconic Local Food", "Iconic local dishes and famous street food in $dest", "#F472B6"),
                    QuickSuggestionChip("🗺️ 3-Day Live Itinerary", "Detailed 3-day travel itinerary with timings for $dest", "#60A5FA"),
                    QuickSuggestionChip("📸 Viral Photo Spots", "Most scenic Instagram viewpoints and sunset spots in $dest", "#FBBF24"),
                    QuickSuggestionChip("🚗 Transit & Commute", "Best transport options, cabs, and rental advice for $dest", "#FB923C"),
                    QuickSuggestionChip("💡 Hidden Gems", "Secret offbeat places and hidden gems in $dest", "#FDE047")
                )
            } else {
                listOf(
                    QuickSuggestionChip("✈️ Weekend Getaways", "Suggest the best weekend getaway travel destinations right now", "#38BDF8"),
                    QuickSuggestionChip("🏖️ Beach Paradises", "Top rated beach travel destinations with great nightlife and vibes", "#34D399"),
                    QuickSuggestionChip("🏔️ Cool Hill Stations", "Best scenic mountain escapes and hill stations to visit", "#60A5FA"),
                    QuickSuggestionChip("🎒 Smart Packing Checklist", "Universal travel packing checklist for a 3-day trip", "#FBBF24"),
                    QuickSuggestionChip("💰 Budget Travel Hacks", "Best insider hacks to travel cheap on flights and stays", "#FDE047"),
                    QuickSuggestionChip("🍽️ Foodie Road Trips", "Top travel destinations famous for delicious street food and cuisines", "#F472B6"),
                    QuickSuggestionChip("📸 Aesthetic Photography", "Most scenic and photogenic destinations for travel photography", "#A78BFA")
                )
            }
        } else {
            // Offline Mode Initial
            if (dest != null) {
                listOf(
                    QuickSuggestionChip("📍 Place Guide", "Give me the place guide for $dest", "#38BDF8"),
                    QuickSuggestionChip("🌟 Top Attractions", "Top attractions to visit in $dest", "#FBBF24"),
                    QuickSuggestionChip("🎒 Packing List", "What should I pack for $dest?", "#34D399"),
                    QuickSuggestionChip("🏨 Hotels & Stays", "Where to stay and hotels in $dest", "#A78BFA"),
                    QuickSuggestionChip("🍜 Local Food", "Best food and restaurants in $dest", "#F472B6"),
                    QuickSuggestionChip("🗺️ 2-Day Plan", "2 day itinerary plan for $dest", "#60A5FA"),
                    QuickSuggestionChip("🌤️ Weather", "Weather and best time to visit $dest", "#38BDF8"),
                    QuickSuggestionChip("🚨 SOS Helplines", "Emergency contacts and SOS", "#F87171"),
                    QuickSuggestionChip("💡 Hacks", "Travel tips and hacks", "#FDE047")
                )
            } else {
                listOf(
                    QuickSuggestionChip("📚 All Stored Places", "Show all offline destinations", "#38BDF8"),
                    QuickSuggestionChip("🎒 Packing Checklist", "Pack for 3 days", "#34D399"),
                    QuickSuggestionChip("🚨 Emergency SOS", "Emergency contacts and SOS", "#F87171"),
                    QuickSuggestionChip("💡 Travel Hacks", "Travel tips and hacks", "#FDE047")
                )
            }
        }
    }

    // ── Contextual Follow-up Handlers ──────────────────────────────────────────

    private fun getAttractionsFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "these places"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🏨 Stays Near Sights", "Find top-rated hotels and stays near attractions in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Best Food Nearby", "Best restaurants, cafes and street food near these spots in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ Daily Route Itinerary", "Build an optimized morning to evening route between these sights in $place", "#60A5FA"),
                QuickSuggestionChip("🚕 Cab & Transit Tips", "How to commute between these places: metro, cabs, and auto fare guide in $place", "#FB923C"),
                QuickSuggestionChip("📸 Sunset & Photo Spots", "Top photogenic viewpoints and sunset spots for these places in $place", "#FBBF24"),
                QuickSuggestionChip("🎟️ Ticket Fees & Hours", "Entry ticket prices, booking guidelines, and opening hours for these sights", "#38BDF8")
            )
        } else {
            listOf(
                QuickSuggestionChip("🏨 Hotels in $place", "Where to stay and hotels in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Food & Dining", "Best food and restaurants in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ 2-Day Itinerary", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("🎒 Packing List", "What should I pack for $place?", "#34D399"),
                QuickSuggestionChip("🌤️ Weather Check", "Weather and best time to visit $place", "#38BDF8")
            )
        }
    }

    private fun getHotelsFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "the hotel area"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🍜 Dining Walking Distance", "Best food, cafes, and dining walking distance from hotels in $place", "#F472B6"),
                QuickSuggestionChip("🚕 Airport/Station Transit", "Best transport options from nearest airport and railway station to hotel in $place", "#FB923C"),
                QuickSuggestionChip("🌟 What's Nearby to See", "Top attractions and activities close to the central hotel zones in $place", "#FBBF24"),
                QuickSuggestionChip("💰 Complete Trip Budget", "Calculate estimated total budget including stay, food, and commute in $place", "#FDE047"),
                QuickSuggestionChip("🛡️ Safe Neighborhoods", "Safest neighborhoods and areas to walk around at night in $place", "#34D399")
            )
        } else {
            listOf(
                QuickSuggestionChip("🍜 Local Food", "Best food and restaurants in $place", "#F472B6"),
                QuickSuggestionChip("🌟 Top Attractions", "Top attractions to visit in $place", "#FBBF24"),
                QuickSuggestionChip("🗺️ 2-Day Itinerary", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("💰 Budget Estimate", "Budget estimate for $place", "#FDE047")
            )
        }
    }

    private fun getDiningFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "the area"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("☕ Sunset Cafés & Lounges", "Best sunset cafes, scenic rooftop spots, and evening chill spots in $place", "#FBBF24"),
                QuickSuggestionChip("🥐 Famous Breakfast Joints", "Iconic breakfast places and morning tea stalls in $place", "#38BDF8"),
                QuickSuggestionChip("🌙 Night Bazaars & Walks", "Famous night markets, bazaar walks, and late-night food in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ Tomorrow's Plan", "Full 1-day itinerary combining sightseeing and best local food in $place", "#60A5FA"),
                QuickSuggestionChip("💡 Food Norms & Etiquette", "Culinary culture, tipping norms, and hygienic street food tips for $place", "#FDE047")
            )
        } else {
            listOf(
                QuickSuggestionChip("🌟 Top Attractions", "Top attractions to visit in $place", "#FBBF24"),
                QuickSuggestionChip("🗺️ Daily Itinerary", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("🏨 Hotels & Stays", "Where to stay and hotels in $place", "#A78BFA"),
                QuickSuggestionChip("🎒 Packing List", "What should I pack for $place?", "#34D399")
            )
        }
    }

    private fun getItineraryFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "this trip"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🎒 What to Pack for This Plan", "What should I pack specifically for this itinerary in $place?", "#34D399"),
                QuickSuggestionChip("💰 Trip Cost Estimation", "Estimate total cost for this itinerary including transport, tickets, and food in $place", "#FDE047"),
                QuickSuggestionChip("🚗 Bike / Cab Rental Rates", "Rental options: scooter vs private taxi costs and road conditions in $place", "#FB923C"),
                QuickSuggestionChip("🌤️ Live Rain Radar", "Check live weather radar and forecast for this trip in $place", "#38BDF8"),
                QuickSuggestionChip("💎 Hidden Gems to Add", "Unexplored offbeat spots and hidden gems to add to this itinerary in $place", "#FBBF24")
            )
        } else {
            listOf(
                QuickSuggestionChip("🎒 Packing Checklist", "What should I pack for this trip?", "#34D399"),
                QuickSuggestionChip("💰 Budget Estimate", "Budget estimate for $place", "#FDE047"),
                QuickSuggestionChip("🏨 Stays & Hotels", "Where to stay and hotels in $place", "#A78BFA"),
                QuickSuggestionChip("🌤️ Weather Check", "Weather and best time to visit $place", "#38BDF8")
            )
        }
    }

    private fun getPackingFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "my trip"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🌤️ Live Weather Forecast", "Current live weather and 7-day rain radar in $place", "#38BDF8"),
                QuickSuggestionChip("🗺️ Curated 3-Day Plan", "Give me a complete 3-day travel itinerary for $place", "#60A5FA"),
                QuickSuggestionChip("🚨 Local SOS & Safety", "Local emergency numbers, tourist police, and hospitals in $place", "#F87171"),
                QuickSuggestionChip("💡 Airline Carry-on Rules", "Smart airline baggage weight hacks and carry-on packing rules", "#FDE047"),
                QuickSuggestionChip("📍 Top Places to Explore", "Top attractions and must-visit places in $place", "#FBBF24")
            )
        } else {
            listOf(
                QuickSuggestionChip("🌤️ Weather Check", "Weather in $place", "#38BDF8"),
                QuickSuggestionChip("🗺️ 2-Day Plan", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("🚨 Emergency SOS", "Emergency contacts and SOS", "#F87171"),
                QuickSuggestionChip("💡 Travel Hacks", "Travel tips and hacks", "#FDE047")
            )
        }
    }

    private fun getWeatherFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "the destination"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🎒 Weather-Proof Packing", "Smart clothing and packing checklist tailored for the current weather in $place", "#34D399"),
                QuickSuggestionChip("☔ Rainy / Indoor Spots", "Best indoor places, museums, and cafes if it rains in $place", "#60A5FA"),
                QuickSuggestionChip("🌟 Best Outdoor Sights", "Top outdoor sights and nature walks suitable for this weather in $place", "#FBBF24"),
                QuickSuggestionChip("🗺️ Weather-Friendly Plan", "Curate a weather-friendly day itinerary for $place", "#38BDF8"),
                QuickSuggestionChip("🏨 Best Scenic Stays", "Best hotels and resorts with great scenic views in $place", "#A78BFA")
            )
        } else {
            listOf(
                QuickSuggestionChip("🎒 Packing List", "What should I pack for this trip?", "#34D399"),
                QuickSuggestionChip("🌟 Top Attractions", "Top attractions to visit in $place", "#FBBF24"),
                QuickSuggestionChip("🗺️ 2-Day Plan", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("🏨 Hotels", "Where to stay and hotels in $place", "#A78BFA")
            )
        }
    }

    private fun getBudgetFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "the trip"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("💡 Money-Saving Hacks", "Secret travel hacks to save money on transit, hotels and food in $place", "#FDE047"),
                QuickSuggestionChip("🎟️ Free Things to Do", "Top free sights, public parks, walks, and scenic viewpoints in $place", "#34D399"),
                QuickSuggestionChip("🏨 Budget Stays & Hostels", "Best rated budget stays, backpacker hostels, and deals in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Street Food on a Budget", "Best affordable local street food spots in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ Affordable 3-Day Plan", "Budget-friendly 3-day itinerary for $place", "#60A5FA")
            )
        } else {
            listOf(
                QuickSuggestionChip("💡 Travel Hacks", "Travel tips and hacks", "#FDE047"),
                QuickSuggestionChip("🏨 Hotels & Rates", "Where to stay and hotels in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Local Food", "Best food and restaurants in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ 2-Day Plan", "2 day itinerary plan for $place", "#60A5FA")
            )
        }
    }

    private fun getEmergencyFollowUps(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "the city"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🏥 24/7 Hospitals Nearby", "Find nearest 24/7 emergency hospitals and pharmacies in $place", "#F87171"),
                QuickSuggestionChip("🚕 Verified Safe Cabs", "Trusted taxi apps, prepaid station counters, and transit safety in $place", "#FB923C"),
                QuickSuggestionChip("🛡️ Solo Traveler Safety", "Essential safety advice for solo and late evening travelers in $place", "#38BDF8"),
                QuickSuggestionChip("📍 Safest Central Stays", "Safest neighborhoods to book hotels in $place", "#A78BFA")
            )
        } else {
            listOf(
                QuickSuggestionChip("🚨 SOS Helplines", "Emergency contacts and SOS", "#F87171"),
                QuickSuggestionChip("💡 Safety Hacks", "Travel tips and hacks", "#FDE047"),
                QuickSuggestionChip("🏨 Safe Central Stays", "Where to stay and hotels in $place", "#A78BFA")
            )
        }
    }

    private fun getContextualFallbackSuggestions(isOffline: Boolean, dest: String?): List<QuickSuggestionChip> {
        val place = dest ?: "my trip"
        return if (!isOffline) {
            listOf(
                QuickSuggestionChip("🌟 Top Attractions", "Top attractions and must-visit places in $place", "#FBBF24"),
                QuickSuggestionChip("🏨 Stays & Deals", "Top rated hotels, resorts, and stays in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Iconic Local Food", "Iconic local dishes and famous street food in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ 3-Day Itinerary", "Detailed 3-day travel itinerary with timings for $place", "#60A5FA"),
                QuickSuggestionChip("🌤️ Weather & Best Time", "Current live weather and best time to visit $place", "#34D399"),
                QuickSuggestionChip("🎒 Packing Checklist", "What should I pack for $place?", "#38BDF8")
            )
        } else {
            listOf(
                QuickSuggestionChip("📍 Place Guide", "Give me the place guide for $place", "#38BDF8"),
                QuickSuggestionChip("🌟 Top Attractions", "Top attractions to visit in $place", "#FBBF24"),
                QuickSuggestionChip("🎒 Packing List", "What should I pack for $place?", "#34D399"),
                QuickSuggestionChip("🏨 Hotels & Stays", "Where to stay and hotels in $place", "#A78BFA"),
                QuickSuggestionChip("🍜 Local Food", "Best food and restaurants in $place", "#F472B6"),
                QuickSuggestionChip("🗺️ 2-Day Plan", "2 day itinerary plan for $place", "#60A5FA"),
                QuickSuggestionChip("🚨 SOS Helplines", "Emergency contacts and SOS", "#F87171")
            )
        }
    }

    // ── Intent Detection Helpers ───────────────────────────────────────────────

    private fun isAttractionsContext(text: String): Boolean {
        return text.contains("attraction") || text.contains("places to visit") || text.contains("sightseeing") ||
                text.contains("viewpoint") || text.contains("monument") || text.contains("temple") ||
                text.contains("fort") || text.contains("waterfall") || text.contains("palace") ||
                text.contains("beach") || text.contains("lake") || text.contains("must-visit")
    }

    private fun isHotelsContext(text: String): Boolean {
        return text.contains("hotel") || text.contains("stay") || text.contains("resort") ||
                text.contains("hostel") || text.contains("room") || text.contains("accommodation") ||
                text.contains("homestay") || text.contains("where to stay") || text.contains("check-in")
    }

    private fun isDiningContext(text: String): Boolean {
        return text.contains("restaurant") || text.contains("cuisine") || text.contains("food") ||
                text.contains("dining") || text.contains("dish") || text.contains("eat") ||
                text.contains("cafe") || text.contains("street food") || text.contains("snack")
    }

    private fun isItineraryContext(text: String): Boolean {
        return text.contains("itinerary") || text.contains("day 1") || text.contains("day 2") ||
                text.contains("morning:") || text.contains("afternoon:") || text.contains("evening:") ||
                text.contains("trip plan") || text.contains("day-by-day")
    }

    private fun isPackingContext(text: String): Boolean {
        return text.contains("pack") || text.contains("clothing") || text.contains("jacket") ||
                text.contains("shoes") || text.contains("baggage") || text.contains("checklist") ||
                text.contains("toiletries") || text.contains("luggage")
    }

    private fun isWeatherContext(text: String): Boolean {
        return text.contains("weather") || text.contains("temperature") || text.contains("climate") ||
                text.contains("rain") || text.contains("monsoon") || text.contains("celsius") ||
                text.contains("sunny") || text.contains("best time to visit")
    }

    private fun isBudgetContext(text: String): Boolean {
        return text.contains("budget") || text.contains("cost") || text.contains("price") ||
                text.contains("expense") || text.contains("rupees") || text.contains("estimate") ||
                text.contains("cheap") || text.contains("per day")
    }

    private fun isEmergencyContext(text: String): Boolean {
        return text.contains("emergency") || text.contains("sos") || text.contains("police") ||
                text.contains("ambulance") || text.contains("hospital") || text.contains("helpline")
    }
}
