package com.echo.yatra.model

data class ApiResponse(

    val success: Boolean,

    val type: String,

    val query: String,

    val response: TravelResponse

)