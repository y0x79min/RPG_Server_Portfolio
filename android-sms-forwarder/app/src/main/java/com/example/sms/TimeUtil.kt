package com.example.sms

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TimeUtil {

    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA)

    fun formatMillis(millis: Long): String {
        return synchronized(format) {
            format.format(Date(millis))
        }
    }

    fun nowText(): String {
        return formatMillis(System.currentTimeMillis())
    }
}