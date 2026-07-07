package com.example.hidechat.data.model

data class Message(
    val id: String,
    val senderId: String,
    val senderName: String,
    val timestamp: Long,
    val text: String?,
    val imageUrl: String?,
    val type: String = "TEXT",
    val mediaData: String? = null,
    val mediaMime: String? = null,
    val mediaPath: String? = null
)
