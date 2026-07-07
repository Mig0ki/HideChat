package com.example.hidechat.network

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import android.widget.Toast
import androidx.core.app.ActivityCompat
import android.Manifest
import android.net.wifi.p2p.WifiP2pDeviceList

class ChatBroadcastReceiver(
    private val manager: WifiP2pManager,
    private val channel: WifiP2pManager.Channel,
    private val connectionManager: P2PConnectionManager,
    private val onPeersUpdated: (WifiP2pDeviceList) -> Unit,
    private val onConnectionReady: (String) -> Unit
) : BroadcastReceiver() {
    private var lastDeviceCount = -1
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) {
                    Toast.makeText(context, "Wifi disabled", Toast.LENGTH_SHORT).show()
                }
            }

            WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {

                Log.d("WIFI_DIRECT", "Odebrano sygnał o zmianie urządzeń!")
                if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {

                    manager.requestPeers(channel) { peers ->
                        val currentCount = peers.deviceList.size

                        if (currentCount != lastDeviceCount) {
                            Log.d("WIFI_DIRECT", "Liczba urządzeń zmieniła się! Nowa liczba: $currentCount")

                            peers.deviceList.forEach { device ->
                                Log.d("WIFI_DIRECT", "Urządzenie: ${device.deviceName} | Adres: ${device.deviceAddress}")
                            }
                            
                            onPeersUpdated(peers)
                            lastDeviceCount = currentCount
                        }
                    }
                }
            }

            WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                Log.d("WIFI_DIRECT", "Wykryto zmianę stanu połączenia.")
                connectionManager.onConnectionChanged(intent)
            }

            WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION -> {
                // obsługa zmiany statusu własnego urządzenia
            }
        }
    }
}
