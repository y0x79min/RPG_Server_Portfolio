package com.example.sms

data class SmsItem(
    val id: Long,
    val date: Long,
    val address: String,
    val body: String,
    val hash: String,
    val payload: String,
    val queuedAt: Long,
    val tryCount: Int = 0,
    val lastError: String = ""
)