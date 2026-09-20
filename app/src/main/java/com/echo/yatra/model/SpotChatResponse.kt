package com.echo.yatra.model

data class SpotChatResponse(
    val success: Boolean,
    val chatId: String? = null,
    val userId: String? = null,
    val destination: String? = null,
    val userMessage: String? = null,
    val spotResponse: String? = null,
    val createdAt: String? = null,
    val mode: String? = null
)
