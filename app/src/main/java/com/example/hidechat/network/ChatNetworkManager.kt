package com.example.hidechat.network

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.os.Handler
import android.os.Looper
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import com.example.hidechat.data.local.db.DatabaseManager
import com.example.hidechat.data.local.entity.toDomain
import com.example.hidechat.data.local.entity.toEntity
import com.example.hidechat.data.model.Room
import com.example.hidechat.data.model.Message
import com.google.gson.Gson
import kotlinx.coroutines.*
import java.io.File
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.coroutines.resume

interface ChatConnection {
    fun sendMessage(message: Message)
    fun shutdown()
}

class ChatServerManager(
    private val manager: WifiP2pManager,
    private val channel: WifiP2pManager.Channel,
    private val databaseManager: DatabaseManager,
    private val context: Context,
    private val roomId: String,
    private val password: String?,
    private val onMessageReceived: (Message) -> Unit
) : ChatConnection {
    private val gson = Gson()
    private val clientSockets = mutableListOf<Socket>()
    private var serverSocket: ServerSocket? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var groupKey = ByteArray(0)
    private var crypto: CryptoManager? = null

    @SuppressLint("MissingPermission")
    suspend fun startServer(room: Room, port: Int = 8888) = withContext(Dispatchers.IO) {
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                manager.stopPeerDiscovery(channel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() { cont.resume(Unit) }
                    override fun onFailure(reason: Int) { cont.resume(Unit) }
                })
            }
            delay(300)

            val groupReady = createGroupSuspend()
            if (!groupReady) {
                Log.e("HideChat", "Nie udało się utworzyć grupy P2P. Przerywam start serwera.")
                return@withContext
            }
            Log.d("HideChat", "Grupa P2P gotowa. Rejestruję pokój w NSD…")
            delay(500)

            groupKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
            crypto   = CryptoManager.fromRawKey(groupKey)
            Log.d("HideChat", "Klucz grupy wygenerowany (${groupKey.size * 8} bit).")

            startAdvertisingRoom(room, port)
            delay(2000)
            manager.clearLocalServices(channel, null)
            delay(500)
            startAdvertisingRoom(room, port)
            delay(300)

            serverSocket = ServerSocket(port)
            Log.d("HideChat", "Serwer nasłuchuje na porcie $port.")

            while (serverSocket?.isClosed == false) {
                val socket = serverSocket?.accept() ?: break
                Log.d("HideChat", "Klient połączony: ${socket.inetAddress.hostAddress}")
                clientSockets.add(socket)
                Thread { listenToClient(socket) }.start()
            }
        } catch (e: Exception) {
            Log.d("HideChat", "Błąd startServer: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun createGroupSuspend(): Boolean =
        suspendCancellableCoroutine { cont ->
            manager.createGroup(channel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("HideChat", "Tworzenie grupy: jestem Group Owner.")
                    cont.resume(true)
                }
                override fun onFailure(reason: Int) {
                    when (reason) {
                        WifiP2pManager.BUSY -> {
                            Log.d("HideChat", "createGroup: BUSY")
                            cont.resume(true)
                        }
                        else -> {
                            Log.e("HideChat", "Błąd tworzenia grupy: $reason")
                            cont.resume(false)
                        }
                    }
                }
            })
        }

    private fun listenToClient(socket: Socket) {
        val reader = socket.getInputStream().bufferedReader()
        val writer = PrintWriter(socket.getOutputStream(), true)

        try {
            val handshakeOk = KeyExchange.serverHandshake(
                reader = reader,
                writer = writer,
                roomId = roomId,
                password = password,
                groupKey = groupKey
            )
            if (!handshakeOk) {
                Log.w("HideChat", "Handshake nieudany – odrzucam klienta ${socket.inetAddress.hostAddress}.")
                return
            }

            sendHistoryToNewClient(writer)

            val c = crypto ?: run {
                Log.e("HideChat", "Błąd.")
                return
            }

            while (true) {
                val encryptedLine = reader.readLine() ?: break
                val jsonString = try {
                    c.decrypt(encryptedLine)
                } catch (e: Exception) {
                    Log.e("HideChat", "Błąd deszyfrowania od klienta: ${e.message}")
                    continue
                }
                val message = gson.fromJson(jsonString, Message::class.java)

                val mediaPath = if (message.mediaData != null && message.mediaMime != null)
                    MediaUtils.saveToInternalFile(context, message.id, message.mediaData, message.mediaMime)
                else null

                CoroutineScope(Dispatchers.IO).launch {
                    databaseManager.insertMessage(message.toEntity(mediaPath))
                }
                mainHandler.post { onMessageReceived(message) }
                broadcastMessage(encryptedLine, excludeSocket = socket)
            }
        } catch (e: Exception) {
            Log.d("HideChat", "Rozłączono klienta: ${e.message}")
        } finally {
            clientSockets.remove(socket)
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun sendHistoryToNewClient(writer: PrintWriter) {
        val c = crypto ?: return
        try {
            val messages = runBlocking { databaseManager.getAllMessages() }
            messages.forEach { entity ->
                val mediaData = entity.mediaPath?.let { path ->
                    try {
                        val bytes = File(path).readBytes()
                        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    } catch (_: Exception) { null }
                }
                val msg = entity.toDomain().copy(mediaData = mediaData, mediaPath = null)
                val encrypted = c.encrypt(gson.toJson(msg))
                writer.println(encrypted)
            }
        } catch (e: Exception) {
            Log.d("HideChat", "Błąd wysyłania historii: ${e.message}")
        }
    }

    private fun broadcastMessage(encryptedMessage: String, excludeSocket: Socket?) {
        clientSockets.forEach { socket ->
            if (socket != excludeSocket && !socket.isClosed) {
                try {
                    PrintWriter(socket.getOutputStream(), true).println(encryptedMessage)
                } catch (e: Exception) {
                    Log.d("HideChat", "Błąd broadcastu: ${e.message}")
                }
            }
        }
    }

    override fun sendMessage(message: Message) {
        val c = crypto ?: return
        val json      = gson.toJson(message)
        val encrypted = c.encrypt(json)
        CoroutineScope(Dispatchers.IO).launch {
            clientSockets.forEach { socket ->
                if (!socket.isClosed) {
                    try {
                        PrintWriter(socket.getOutputStream(), true).println(encrypted)
                    } catch (e: Exception) {
                        Log.d("HideChat", "Błąd wysyłania do klienta: ${e.message}")
                    }
                }
            }
        }
    }

    private fun startAdvertisingRoom(room: Room, port: Int) {
        val record = mutableMapOf(
            "room_id"     to room.roomId,
            "room_name"   to room.name,
            "is_password" to room.isPassword.toString(),
            "host_id"     to room.host.id,
            "host_name"   to room.host.name
        )

        val serviceInfo = WifiP2pDnsSdServiceInfo.newInstance(
            "_hidechat_room", "_presence._tcp", record
        )
        try {
            manager.addLocalService(channel, serviceInfo, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("HideChat", "Pokój '${room.name}' zarejestrowany w NSD.")
                }
                override fun onFailure(reason: Int) {
                    Log.e("HideChat", "Błąd addLocalService: $reason")
                }
            })
        } catch (e: SecurityException) {
            Log.e("HideChat", "Brak uprawnień addLocalService: ${e.message}")
        }
    }

    private fun stopAdvertisingRoom() {
        manager.clearLocalServices(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { Log.d("HideChat", "Wyrejestrowano lokalny pokój.") }
            override fun onFailure(reason: Int) { Log.e("HideChat", "Błąd clearLocalServices: $reason") }
        })
    }

    fun notifyRoomClosed() {
        val c = crypto ?: return
        val msg = Message(
            id = java.util.UUID.randomUUID().toString(),
            senderId = "server",
            senderName = "system",
            timestamp = System.currentTimeMillis(),
            text = null,
            imageUrl = null,
            type = "ROOM_CLOSED"
        )
        val encrypted = try { c.encrypt(gson.toJson(msg)) } catch (e: Exception) { return }
        broadcastMessage(encrypted, excludeSocket = null)
        Log.d("HideChat", "Wysłano ROOM_CLOSED do ${clientSockets.size} klientów.")
    }

    override fun shutdown() {
        try {
            serverSocket?.close()
            clientSockets.forEach { try { it.close() } catch (_: Exception) {} }
            clientSockets.clear()
            stopAdvertisingRoom()
            Log.d("HideChat", "Serwer zamknięty.")
        } catch (e: Exception) {
            Log.d("HideChat", "Błąd shutdown serwera: ${e.message}")
        }
    }
}

class ChatClientManager(
    private val databaseManager: DatabaseManager,
    private val context: Context,
    private val roomId: String,
    private val password: String?,
    private val onMessageReceived: (Message) -> Unit,
    private val onSessionEnded: () -> Unit = {},
    private val onHandshakeFailed: () -> Unit = {}
) : ChatConnection {
    private val gson = Gson()
    private var clientSocket: Socket? = null
    private var clientWriter: PrintWriter? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var crypto: CryptoManager? = null
    private val sessionEndedFired = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun fireSessionEnded() {
        if (sessionEndedFired.compareAndSet(false, true)) {
            mainHandler.post { onSessionEnded() }
        }
    }

    suspend fun connectToHost(hostIp: String, port: Int = 8888) = withContext(Dispatchers.IO) {
        Log.d("HideChat", "Próba połączenia z hostem $hostIp:$port")
        var connected = false

        for (attempt in 1..5) {
            try {
                clientSocket = Socket()
                clientSocket?.connect(java.net.InetSocketAddress(hostIp, port), 5000)
                connected    = true
                Log.d("HideChat", "Sukces! Połączono z hostem $hostIp:$port")
                break
            } catch (e: Exception) {
                Log.e("HideChat", "Próba $attempt nieudana: ${e.message}")
                delay(2000)
            }
        }

        if (!connected) {
            Log.e("HideChat", "Nie udało się połączyć po 5 próbach.")
            fireSessionEnded()
            shutdown()
            return@withContext
        }

        val reader = clientSocket!!.getInputStream().bufferedReader()
        val writer = PrintWriter(clientSocket!!.getOutputStream(), true)
        clientWriter = writer

        try {
            val groupKey = KeyExchange.clientHandshake(
                reader = reader,
                writer = writer,
                roomId = roomId,
                password = password
            )
            if (groupKey == null) {
                Log.w("HideChat", "Handshake nieudany – złe hasło lub MITM.")
                mainHandler.post { onHandshakeFailed() }
                fireSessionEnded()
                shutdown()
                return@withContext
            }
            crypto = CryptoManager.fromRawKey(groupKey)
            Log.d("HideChat", "Klucz grupy odebrany. Rozpoczynam odbiór wiadomości.")

            val c = crypto!!
            while (isActive) {
                val encryptedLine = reader.readLine() ?: break
                val jsonString = try {
                    c.decrypt(encryptedLine)
                } catch (e: Exception) {
                    Log.e("HideChat", "Błąd deszyfrowania od hosta: ${e.message}")
                    continue
                }
                val message = gson.fromJson(jsonString, Message::class.java)

                if (message.type == "ROOM_CLOSED") {
                    Log.d("HideChat", "Otrzymano ROOM_CLOSED – host zamknął pokój.")
                    fireSessionEnded()
                    break
                }

                val mediaPath = if (message.mediaData != null && message.mediaMime != null)
                    MediaUtils.saveToInternalFile(context, message.id, message.mediaData, message.mediaMime)
                else null

                CoroutineScope(Dispatchers.IO).launch {
                    databaseManager.insertMessage(message.toEntity(mediaPath))
                }
                mainHandler.post { onMessageReceived(message) }
            }
        } catch (e: Exception) {
            Log.d("HideChat", "Rozłączono klienta: ${e.message}")
        } finally {
            fireSessionEnded()
            shutdown()
        }
    }

    override fun sendMessage(message: Message) {
        val c = crypto ?: run {
            Log.w("HideChat", "sendMessage: handshake nie zakończony, pomijam wiadomość.")
            return
        }
        val json = gson.toJson(message)
        val encrypted = c.encrypt(json)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                clientWriter?.println(encrypted)
            } catch (e: Exception) {
                Log.d("HideChat", "Błąd wysyłania wiadomości przez klienta: ${e.message}")
            }
        }
    }

    override fun shutdown() {
        try {
            clientWriter?.close()
            clientWriter = null
            clientSocket?.close()
            clientSocket = null
            Log.d("HideChat", "Połączenie klienta zamknięte.")
        } catch (e: Exception) {
            Log.d("HideChat", "Błąd shutdown klienta: ${e.message}")
        }
    }
}
