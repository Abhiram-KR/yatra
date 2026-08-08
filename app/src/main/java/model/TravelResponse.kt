package com.echo.yatra.model

data class TravelResponse(

    val title: String,

    val summary: String,

    val places: List<Place>

)