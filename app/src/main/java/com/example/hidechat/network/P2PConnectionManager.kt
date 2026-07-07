package com.example.hidechat.network

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresPermission
import com.example.hidechat.data.model.Room
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo

class P2PConnectionManager(
    private val context: Context,
    private val manager: WifiP2pManager,
    private val channel: WifiP2pManager.Channel
) {
    private val appContext = context.applicationContext
    interface ConnectionCallback {
        fun onGroupOwner(groupOwnerAddress: String)
        fun onClient(groupOwnerAddress: String)
        fun onError(message: String)
    }

    var callback: ConnectionCallback? = null
    var hostIp by mutableStateOf<String?>(null)
    var isConnecting by mutableStateOf(false)
    var isGroupOwner by mutableStateOf(false)
    var connectionFailed by mutableStateOf(false)

    private val connectionInfoListener = WifiP2pManager.ConnectionInfoListener { info: WifiP2pInfo ->
        if (info.groupFormed) {
            isGroupOwner = info.isGroupOwner
            val groupOwnerAddress = info.groupOwnerAddress?.hostAddress

            if (groupOwnerAddress != null) {
                hostIp = groupOwnerAddress
                isConnecting = false

                Log.d("WIFI_DIRECT", "Połączono P2P! Jestem Hostem: ${info.isGroupOwner}, IP: $groupOwnerAddress")

                if (info.isGroupOwner) {
                    callback?.onGroupOwner(groupOwnerAddress)
                } else {
                    callback?.onClient(groupOwnerAddress)
                }
            }
        }
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES])
    fun initiateConnection(room: Room) {
        if (room.macAddress.isNullOrBlank()) {
            Log.e("WIFI_DIRECT", "Adres MAC jest pusty!")
            isConnecting = false
            callback?.onError("Pusty adres MAC!")
            return
        }
        connectionFailed = false
        isConnecting = true

        val config = WifiP2pConfig().apply {
            deviceAddress  = room.macAddress
            wps.setup = WpsInfo.PBC
            groupOwnerIntent = 0
        }
        Log.d("WIFI_DIRECT", "Config: $config")

        try {
            manager.connect(channel, config, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("WIFI_DIRECT", "Inicjalizacja połączenia z pokojem: ${room.name}")
                }
                override fun onFailure(reason: Int) {
                    isConnecting = false
                    connectionFailed = true
                    Log.e("WIFI_DIRECT", "Nie udało się połączyć (kod $reason)")
                    callback?.onError("Błąd łączenia: $reason")
                }
            })
        } catch (e: SecurityException) {
            isConnecting = false
            Log.e("WIFI_DIRECT", "Brak uprawnień lub wyłączony GPS!", e)
            callback?.onError("Włącz GPS i nadaj uprawnienia lokalizacji!")
        }
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES])
    fun onConnectionChanged(intent: Intent) {
        val networkInfo = intent.getParcelableExtra<android.net.NetworkInfo>(WifiP2pManager.EXTRA_NETWORK_INFO)

        if (networkInfo?.isConnected == true) {
            Log.d("WIFI_DIRECT", "Wykryto połączenie sprzętowe. Pobieram Info...")
            manager.requestConnectionInfo(channel, connectionInfoListener)
        } else {
            Log.d("WIFI_DIRECT", "Rozłączono lub brak połączenia. Czyszczenie stanu...")
            hostIp = null
            isGroupOwner = false
            isConnecting = false
        }
    }

    @RequiresPermission(allOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES])
    fun createGroup() {
        manager.createGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                Log.d("WIFI_DIRECT", "Utworzono grupę.")
                Toast.makeText(appContext, "Utworzono pokój P2P", Toast.LENGTH_SHORT).show()
            }

            override fun onFailure(reason: Int) {
                Log.e("WIFI_DIRECT", "Błąd przy tworzeniu grupy: $reason")
                callback?.onError("Błąd tworzenia grupy: $reason")
            }
        })
    }

    fun removeGroup() {
        manager.removeGroup(channel, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {
                hostIp = null
                isConnecting = false
                isGroupOwner = false
                Log.d("HideChat", "Grupa P2P została poprawnie usunięta.")
            }

            override fun onFailure(reason: Int) {
                Log.e("HideChat", "Błąd podczas usuwania grupy: $reason")
            }
        })
    }
}