package com.example.hidechat

import android.app.Application
import com.example.hidechat.data.local.db.DatabaseManager
import com.example.hidechat.data.local.db.MessageDatabase
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

class HideChat : Application() {
    val databaseManager by lazy { DatabaseManager(MessageDatabase.getDatabase(this).dao()) }

    @OptIn(DelicateCoroutinesApi::class)
    override fun onCreate() {
        super.onCreate()
        GlobalScope.launch(Dispatchers.IO) {
            try { databaseManager.deleteAllMessages() } catch (e: Exception) {}
        }
    }
}
