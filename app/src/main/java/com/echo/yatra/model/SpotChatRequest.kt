package com.echo.yatra.model

import com.google.gson.annotations.SerializedName

data class SpotChatRequest(
    @SerializedName("message")
    val message: String,

    @SerializedName("destination")
    val destination: String? = null,

    @SerializedName("encrypted_location")
    val encryptedLocation: String? = null,

    @SerializedName("latitude")
    val latitude: Double? = null,

    @SerializedName("longitude")
    val longitude: Double? = null,

    @SerializedName("locality")
    val locality: String? = null
)
