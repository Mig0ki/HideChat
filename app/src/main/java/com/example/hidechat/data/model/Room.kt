package com.example.hidechat.data.model

data class Room(
    val roomId: String,
    val name: String,
    val host: User,
    val isPassword: Boolean,
    val macAddress: String? = null
)