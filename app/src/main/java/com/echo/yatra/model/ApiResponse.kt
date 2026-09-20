package com.echo.yatra.model

data class ApiResponse(
    val success: Boolean,
    val type: String?,
    val query: String?,
    val response: TravelResponse?,
    val answer: String? = null,
    val featureType: String? = null, // "CALENDAR", "BUDGET", "IMAGES", "MAP"
    val budgetAmount: Double? = null,
    val imageUrls: List<String>? = null,
    val location: Place? = null
)