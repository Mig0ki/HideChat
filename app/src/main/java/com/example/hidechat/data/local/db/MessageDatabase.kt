package com.example.hidechat.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.hidechat.data.local.dao.DaoInterface
import com.example.hidechat.data.local.entity.MessageEntity

@Database(entities = [MessageEntity::class], version = 4)
abstract class MessageDatabase : RoomDatabase() {
    abstract fun dao(): DaoInterface
    companion object {
        private const val DATABASE_NAME = "message_database"
        @Volatile
        private var INSTANCE: MessageDatabase? = null
        fun getDatabase(context: Context): MessageDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    MessageDatabase::class.java,
                    DATABASE_NAME
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}