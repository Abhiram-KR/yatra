package com.echo.yatra.model

data class TravelResponse(
    val title: String?,
    val summary: String?,
    val places: List<Place>? = emptyList(),
    // Add a generic 'answer' field if your backend uses it for chat
    val answer: String? = null
)