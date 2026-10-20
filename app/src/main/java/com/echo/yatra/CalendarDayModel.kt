package com.echo.yatra

import java.util.Date

data class CalendarDayModel(
    val date: Date?,
    val dayNumber: String,
    var isSelected: Boolean = false,
    var isRangeStart: Boolean = false,
    var isRangeEnd: Boolean = false,
    var isWithinRange: Boolean = false,
    val isCurrentMonth: Boolean = true,
    var isToday: Boolean = false,
    var isPastDate: Boolean = false
)
