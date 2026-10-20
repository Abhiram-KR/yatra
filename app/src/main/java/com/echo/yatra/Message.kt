package com.echo.yatra

import com.echo.yatra.model.Place

enum class MessageType {
    TEXT, CALENDAR, BUDGET, IMAGES, MAP
}

data class Message(
    var text: String,
    val isSentByMe: Boolean,
    val type: MessageType = MessageType.TEXT,
    val timestamp: Long = System.currentTimeMillis(),
    
    // Extra data for rich features
    val startDate: Long? = null,
    val endDate: Long? = null,
    val budgetAmount: Double? = null,
    val images: List<String>? = null,
    val imageDescriptions: List<String>? = null,
    val location: Place? = null,
    var chatId: String? = null,
    val destination: String? = null,
    val userMessage: String? = null,
    var isSaved: Boolean = false,
    var originalText: String = text
)
