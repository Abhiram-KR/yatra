package com.echo.yatra

data class TravelModel(
    val image: Any,
    val place: String,
    val location: String,
    val rating: String,
    val price: String,
    val id: String = "",
    var isPinned: Boolean = false,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val category: String = ""
)