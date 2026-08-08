package com.echo.yatra.model

data class Place(

    val name: String,

    val address: String,

    val latitude: Double,

    val longitude: Double,

    val rating: Double?,

    val phone: String?,

    val website: String?,

    val image: String?

)