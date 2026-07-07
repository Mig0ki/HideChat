package com.example.hidechat.viewmodel

import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.hidechat.data.model.User
import com.example.hidechat.data.model.Room
import androidx.compose.runtime.getValue
import com.example.hidechat.network.P2PConnectionManager
import com.example.hidechat.ui.state.ResultState
import java.util.UUID

class AppViewModel(
    context: Context,
    private val wifiP2pManager: WifiP2pManager,
    private val wifiP2pChannel: WifiP2pManager.Channel
): ViewModel() {
    val manager: WifiP2pManager get() = wifiP2pManager
    val channel: WifiP2pManager.Channel get() = wifiP2pChannel
    val connectionManager = P2PConnectionManager(context, wifiP2pManager, wifiP2pChannel)

    var user by mutableStateOf<User?>(null)
        private set

    var currentRoom by mutableStateOf<Room?>(null)
        private set

    var roomPassword: String? = null
        private set

    fun setRoomPassword(password: String?) {
        roomPassword = password
    }

    fun createUser(name: String): ResultState {
        if (name.length < 2) return ResultState(false, "Username must contain at least 2 characters!")
        user = User(
            id = UUID.randomUUID().toString(),
            name = name
        )
        return ResultState(true)
    }

    @RequiresPermission(allOf = [android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.NEARBY_WIFI_DEVICES])
    fun initiateConnection(room: Room) = connectionManager.initiateConnection(room)

    fun onConnectionReady(ip: String) {
        connectionManager.hostIp = ip
    }

    fun deleteUser() {
        user = null
    }

    fun createRoom(name: String, isPassword: Boolean, password: String): ResultState {
        if (name.length < 2) return ResultState(
            false,
            "Room name must contain at least 2 characters!"
        )
        if (isPassword && password.length < 8) return ResultState(
            false,
            "Password must contain at least 8 characters!"
        )
        if (isPassword) {
            if (!password.any { it.isLowerCase() }) return ResultState(
                false,
                "At least one lowercase character required!"
            )
            if (!password.any { it.isUpperCase() }) return ResultState(
                false,
                "At least one uppercase character required!"
            )
            if (!password.any { it.isDigit() }) return ResultState(
                false,
                "Password must contain at least one digit!"
            )
        }
        val currentUser = user ?: return ResultState(false, "User not found!")

        roomPassword = if (isPassword && password.isNotEmpty()) password else null

        val room = Room(
            roomId = UUID.randomUUID().toString(),
            name = name,
            host = currentUser,
            isPassword = isPassword,
            macAddress = null
        )
        currentRoom = room

        return ResultState(true)
    }

    var currentRoomStale by mutableStateOf(false)
        private set

    fun selectRoom(room: Room) {
        currentRoomStale = false
        currentRoom = room
    }

    fun markCurrentRoomStale() {
        currentRoomStale = true
    }

    fun resetConnectionState() {
        connectionManager.hostIp = null
        connectionManager.isGroupOwner = false
        connectionManager.isConnecting = false
        connectionManager.connectionFailed = false
    }

    fun deleteRoom() {
        try {
            wifiP2pManager.clearLocalServices(wifiP2pChannel, null)
            wifiP2pManager.removeGroup(wifiP2pChannel, null)
        } catch (e: Exception) {
            Log.e("HideChat", "Błąd podczas czyszczenia sesji: ${e.message}")
        }

        currentRoom  = null
        roomPassword = null
    }
}
