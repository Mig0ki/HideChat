package com.example.hidechat.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.util.Log
import androidx.core.app.ActivityCompat
import com.example.hidechat.data.model.Room
import com.example.hidechat.data.model.User

class ChatRoomDiscoverer(
    private val context: Context,
    private val manager: WifiP2pManager,
    private val channel: WifiP2pManager.Channel,
    private val onRoomDiscovered: (Room) -> Unit
) {
    private var isSetupDone = false
    fun setup() {
        if (isSetupDone) {
            Log.d("CHAT_DISCOVERER", "Już zainicjowano setup.")
            return
        }

        manager.setDnsSdResponseListeners(
            channel,
            { _, _, _ ->  },
            { _, txtRecordMap, srcDevice ->
                val roomName = txtRecordMap["room_name"] ?: "Nieznany pokój"
                Log.d("HideChat", "Wykryto POKÓJ przez Service Discovery: $roomName")
                val networkRoomId = txtRecordMap["room_id"]
                    ?: java.util.UUID.randomUUID().toString()
                val isPasswordProtected = txtRecordMap["is_password"]?.toBoolean() ?: false
                val hostUser = User(
                    id = txtRecordMap["host_id"] ?: srcDevice.deviceAddress,
                    name = txtRecordMap["host_name"] ?: srcDevice.deviceName
                )
                val foundRoom = Room(
                    roomId = networkRoomId,
                    name = roomName,
                    host = hostUser,
                    isPassword = isPasswordProtected,
                    macAddress = srcDevice.deviceAddress
                )
                onRoomDiscovered(foundRoom)
            }
        )

        manager.clearServiceRequests(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                val serviceRequest = WifiP2pDnsSdServiceRequest.newInstance()
                manager.addServiceRequest(
                    channel, serviceRequest,
                    object : WifiP2pManager.ActionListener {
                        override fun onSuccess() {
                            isSetupDone = true
                            Log.d("CHAT_DISCOVERER", "ServiceRequest zarejestrowany — uruchamiam pierwsze skanowanie.")
                            triggerDiscoverServices()
                        }
                        override fun onFailure(reason: Int) {
                            Log.e("CHAT_DISCOVERER", "Błąd addServiceRequest: $reason")
                        }
                    }
                )
            }
            override fun onFailure(reason: Int) {
                Log.e("CHAT_DISCOVERER", "Błąd clearServiceRequests: $reason")
            }
        })
    }

    fun refreshDiscovery() {
        if (!isSetupDone) {
            Log.w("CHAT_DISCOVERER", "refreshDiscovery(): ponawiam inicjalizację.")
            setup()
            return
        }
        triggerDiscoverServices()
    }

    private fun triggerDiscoverServices() {
        if (ActivityCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e("CHAT_DISCOVERER", "Brak uprawnienia ACCESS_FINE_LOCATION!")
            return
        }
        manager.discoverServices(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Log.d("CHAT_DISCOVERER", "discoverServices: skanowanie aktywne.")
            }
            override fun onFailure(reason: Int) {
                when (reason) {
                    WifiP2pManager.BUSY ->
                        Log.w("CHAT_DISCOVERER", "discoverServices: ERROR 2.")
                    WifiP2pManager.ERROR -> {
                        Log.e("CHAT_DISCOVERER", "discoverServices: ERROR 0.")
                        isSetupDone = false
                    }
                    else ->
                        Log.e("CHAT_DISCOVERER", "discoverServices: błąd $reason")
                }
            }
        })
    }

    fun stopDiscoveringRooms() {
        manager.clearServiceRequests(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() { Log.d("HideChat", "Zatrzymano skanowanie pokoi.") }
            override fun onFailure(reason: Int) {
                Log.w("HideChat", "clearServiceRequests (stop): $reason")
            }
        })
        isSetupDone = false
    }
}
