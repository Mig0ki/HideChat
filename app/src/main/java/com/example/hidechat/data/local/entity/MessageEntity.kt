package com.example.hidechat.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.hidechat.data.model.Message

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey
    val id: String,
    val senderId: String,
    val senderName: String,
    val timestamp: Long,
    val text: String?,
    val imageUrl: String?,
    val type: String = "TEXT",
    val mediaMime: String? = null,
    val mediaPath: String? = null
)

fun Message.toEntity(mediaPath: String? = null) = MessageEntity(
    id = this.id,
    senderId  = this.senderId,
    senderName = this.senderName,
    timestamp = this.timestamp,
    text = this.text,
    imageUrl = this.imageUrl,
    type = this.type,
    mediaMime = this.mediaMime,
    mediaPath = mediaPath
)

fun MessageEntity.toDomain() = Message(
    id = this.id,
    senderId = this.senderId,
    senderName = this.senderName,
    timestamp = this.timestamp,
    text = this.text,
    imageUrl = this.imageUrl,
    type = this.type,
    mediaData = null,
    mediaMime = this.mediaMime,
    mediaPath = this.mediaPath
)
