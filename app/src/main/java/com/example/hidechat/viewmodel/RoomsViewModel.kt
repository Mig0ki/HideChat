package com.example.hidechat.viewmodel

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.p2p.WifiP2pManager
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.hidechat.data.model.Room
import com.example.hidechat.network.ChatRoomDiscoverer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume


class RoomsViewModel(
    private val wifiP2pManager: WifiP2pManager,
    private val wifiP2pChannel: WifiP2pManager.Channel,
    context: Context,
    private val onRoomRemoved: (roomId: String) -> Unit = {}
) : ViewModel() {
    val rooms = mutableStateListOf<Room>()
    private val roomLastSeen = mutableMapOf<String, Long>()
    private val roomDiscoverer = ChatRoomDiscoverer(
        context, wifiP2pManager, wifiP2pChannel
    ) { foundRoom ->
        viewModelScope.launch(Dispatchers.Main) {
            roomLastSeen[foundRoom.roomId] = System.currentTimeMillis()
            if (rooms.none { it.roomId == foundRoom.roomId }) {
                rooms.add(foundRoom)
                Log.d("HideChat", "Pokój dodany do UI: ${foundRoom.name}")
            }
        }
    }
    private var scanningJob: Job? = null

    @SuppressLint("MissingPermission")
    fun startScanningForRooms() {
        rooms.clear()
        roomLastSeen.clear()
        scanningJob?.cancel()
        scanningJob = viewModelScope.launch(Dispatchers.IO) {
            Log.d("WIFI_DIRECT", "Skanowanie...")
            roomDiscoverer.stopDiscoveringRooms()
            cancelConnectSuspend()
            stopPeerDiscoverySuspend()
            removeGroupSuspend()
            delay(500)
            roomDiscoverer.setup()
            while (isActive) {
                delay(SCAN_INTERVAL_MS)
                Log.d("WIFI_DIRECT", "Odświeżenie skanowania DNS-SD...")
                val scanStartTime = System.currentTimeMillis()
                roomDiscoverer.refreshDiscovery()
                delay(STALE_ROOM_GRACE_MS)
                withContext(Dispatchers.Main) {
                    val staleIds = rooms
                        .filter { roomLastSeen.getOrDefault(it.roomId, 0L) < scanStartTime }
                        .map { it.roomId }
                    rooms.removeAll { roomLastSeen.getOrDefault(it.roomId, 0L) < scanStartTime }
                    staleIds.forEach { onRoomRemoved(it) }
                }
            }
        }
    }

    fun stopScanningForRooms() {
        Log.d("WIFI_DIRECT", "Zatrzymywanie skanowania...")
        scanningJob?.cancel()
        scanningJob = null
        viewModelScope.launch(Dispatchers.IO) {
            roomDiscoverer.stopDiscoveringRooms()
            try {
                wifiP2pManager.stopPeerDiscovery(wifiP2pChannel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        Log.d("WIFI_DIRECT", "Peer discovery zatrzymane.")
                    }
                    override fun onFailure(reason: Int) {
                        Log.e("WIFI_DIRECT", "Błąd zatrzymania peer discovery: $reason")
                    }
                })
            } catch (e: SecurityException) {
                Log.e("WIFI_DIRECT", "Brak uprawnień do zatrzymania skanowania")
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun cancelConnectSuspend() = suspendCancellableCoroutine<Unit> { cont ->
        try {
            wifiP2pManager.cancelConnect(wifiP2pChannel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("HideChat", "Anulowano oczekujące połączenie.")
                    cont.resume(Unit)
                }
                override fun onFailure(reason: Int) {
                    Log.d("HideChat", "Błąd anulowania połączenia: $reason")
                    cont.resume(Unit)
                }
            })
        } catch (e: SecurityException) {
            Log.e("HideChat", "Brak uprawnień do anulowania połączenia.")
            cont.resume(Unit)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun stopPeerDiscoverySuspend() = suspendCancellableCoroutine<Unit> { cont ->
        try {
            wifiP2pManager.stopPeerDiscovery(wifiP2pChannel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("HideChat", "stopPeerDiscovery: zatrzymano.")
                    cont.resume(Unit)
                }
                override fun onFailure(reason: Int) {
                    Log.w("HideChat", "stopPeerDiscovery: $reason")
                    cont.resume(Unit)
                }
            })
        } catch (e: SecurityException) {
            Log.e("HideChat", "stopPeerDiscovery: brak uprawnień")
            cont.resume(Unit)
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun removeGroupSuspend() = suspendCancellableCoroutine<Unit> { cont ->
        try {
            wifiP2pManager.removeGroup(wifiP2pChannel, object : WifiP2pManager.ActionListener {
                override fun onSuccess() {
                    Log.d("HideChat", "Grupa została usunięta!")
                    cont.resume(Unit)
                }
                override fun onFailure(reason: Int) {
                    Log.d("HideChat", "Błąd usuwania grupy: $reason!")
                    cont.resume(Unit)
                }
            })
        } catch (e: SecurityException) {
            Log.e("HideChat", "Usuwanie grupy: brak uprawnień!")
            cont.resume(Unit)
        }
    }

    companion object {
        private const val SCAN_INTERVAL_MS = 8000L
        private const val STALE_ROOM_GRACE_MS = 3000L
    }
}
