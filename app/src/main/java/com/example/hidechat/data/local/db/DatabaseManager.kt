package com.example.hidechat.data.local.db

import com.example.hidechat.data.local.dao.DaoInterface
import com.example.hidechat.data.local.entity.MessageEntity

class DatabaseManager(private val dao: DaoInterface) {
    suspend fun insertMessage(message: MessageEntity) {
        dao.insertMessage(message)
    }
    suspend fun getAllMessages(): List<MessageEntity> {
        return dao.getAllMessages()
    }
    suspend fun deleteAllMessages() {
        dao.deleteAllMessages()
    }
}