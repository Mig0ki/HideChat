package com.example.hidechat.viewmodel

import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hidechat.data.local.db.DatabaseManager
import com.example.hidechat.data.local.entity.toDomain
import com.example.hidechat.data.local.entity.toEntity
import com.example.hidechat.data.model.Message
import com.example.hidechat.data.model.Room
import com.example.hidechat.data.model.User
import com.example.hidechat.network.ChatClientManager
import com.example.hidechat.network.ChatConnection
import com.example.hidechat.network.ChatServerManager
import com.example.hidechat.network.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatViewModel(
    private val wifiP2pManager: WifiP2pManager,
    private val wifiP2pChannel: WifiP2pManager.Channel,
    private val databaseManager: DatabaseManager,
    private val context: Context
) : ViewModel() {
    val messages = mutableStateListOf<Message>()
    private var chatConnection: ChatConnection? = null
    private var isHost = false
    var sessionEnded by mutableStateOf(false)
        private set
    var handshakeFailed by mutableStateOf(false)
        private set
    private var isLeaving = false

    fun startChatSession(
        amIHost: Boolean,
        room: Room? = null,
        hostIp: String = "192.168.49.1",
        password: String? = null
    ) {
        isHost = amIHost
        isLeaving = false
        sessionEnded = false
        handshakeFailed = false
        messages.clear()

        MediaUtils.clearMediaCache(context)

        viewModelScope.launch {
            if (amIHost) {
                if (room == null) {
                    Log.e("HideChat", "Nie można uruchomić serwera: brak informacji o pokoju!")
                    return@launch
                }

                val localHistory = withContext(Dispatchers.IO) {
                    databaseManager.getAllMessages().map { it.toDomain() }
                }
                messages.addAll(localHistory)

                val server = ChatServerManager(
                    manager = wifiP2pManager,
                    channel = wifiP2pChannel,
                    databaseManager = databaseManager,
                    context = context,
                    roomId = room.roomId,
                    password = password,
                    onMessageReceived = { msg -> messages.add(msg) }
                )
                chatConnection = server
                launch(Dispatchers.IO) { server.startServer(room) }
            } else {
                val client = ChatClientManager(
                    databaseManager = databaseManager,
                    context = context,
                    roomId = room?.roomId ?: "default",
                    password = password,
                    onMessageReceived = { msg -> messages.add(msg) },
                    onSessionEnded = {
                        if (!isLeaving) {
                            sessionEnded = true
                        }
                    },
                    onHandshakeFailed = {
                        if (!isLeaving) {
                            handshakeFailed = true
                        }
                    }
                )
                chatConnection = client
                launch(Dispatchers.IO) { client.connectToHost(hostIp) }
            }
        }
    }

    fun sendMessage(
        messageContent: String,
        user: User,
        mediaData: String? = null,
        mediaMime: String? = null,
        type: String = "TEXT"
    ) {
        val newMessage = Message(
            id = java.util.UUID.randomUUID().toString(),
            senderId = user.id,
            senderName = user.name,
            timestamp = System.currentTimeMillis(),
            text = messageContent.ifEmpty { null },
            imageUrl = null,
            type = type,
            mediaData = mediaData,
            mediaMime = mediaMime
        )
        messages.add(newMessage)

        viewModelScope.launch(Dispatchers.IO) {
            val savedPath = if (mediaData != null && mediaMime != null)
                MediaUtils.saveToInternalFile(context, newMessage.id, mediaData, mediaMime)
            else null
            databaseManager.insertMessage(newMessage.toEntity(savedPath))
        }

        chatConnection?.sendMessage(newMessage)
    }

    fun leaveRoom() {
        isLeaving = true
        val connection = chatConnection
        chatConnection = null

        viewModelScope.launch {
            if (isHost) {
                (connection as? ChatServerManager)?.notifyRoomClosed()
                delay(300)
            }
            connection?.shutdown()

            withContext(Dispatchers.IO) {
                databaseManager.deleteAllMessages()
            }
            messages.clear()
        }
    }

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    override fun onCleared() {
        super.onCleared()
        chatConnection?.shutdown()
        chatConnection = null
        kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) {
            try { databaseManager.deleteAllMessages() } catch (e: Exception) {}
        }
    }
}
