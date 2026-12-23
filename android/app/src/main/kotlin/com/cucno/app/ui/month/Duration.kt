package com.cucno.app.ui.month

/** How long somebody took, in the largest whole unit. */
fun durationWords(millis: Long): String {
    val minutes = millis / 60_000
    return when {
        minutes < 1 -> "dưới 1 phút"
        minutes < 60 -> "$minutes phút"
        minutes < 24 * 60 -> "${minutes / 60} giờ"
        else -> "${minutes / (24 * 60)} ngày"
    }
}
