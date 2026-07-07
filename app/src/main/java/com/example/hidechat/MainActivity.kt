package com.example.hidechat

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.hidechat.data.model.Room
import com.example.hidechat.data.model.User
import com.example.hidechat.network.ChatBroadcastReceiver
import com.example.hidechat.ui.navigation.AppNav
import com.example.hidechat.viewmodel.AppViewModel

class MainActivity : ComponentActivity() {
    private lateinit var manager: WifiP2pManager
    private lateinit var channel: WifiP2pManager.Channel
    private var receiver: BroadcastReceiver? = null
    private lateinit var appViewModel: AppViewModel

    private val intentFilter = IntentFilter().apply {
        addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
        addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
    }

    @Composable
    fun RequestPermissions() {
        val context = LocalContext.current
        val activity = context as? Activity

        val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.NEARBY_WIFI_DEVICES,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }

        val launcher =
            rememberLauncherForActivityResult(contract = ActivityResultContracts.RequestMultiplePermissions()) { permissionsResult ->
                val allPermissionsGranted = permissionsResult.all { it.value }
                if (!allPermissionsGranted) {
                    Toast.makeText(
                        context,
                        "Permissions not granted!",
                        Toast.LENGTH_SHORT
                    ).show()

                    activity?.finish()
                }
            }

        LaunchedEffect(Unit) {
            launcher.launch(permissionsToRequest)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        manager = getSystemService(Context.WIFI_P2P_SERVICE) as WifiP2pManager
        channel = manager.initialize(this, mainLooper, null)

        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return AppViewModel(applicationContext,manager, channel, ) as T
            }
        }
        appViewModel = ViewModelProvider(this, factory)[AppViewModel::class.java]

        receiver = ChatBroadcastReceiver(
            manager = manager,
            channel = channel,
            connectionManager = appViewModel.connectionManager,
            onPeersUpdated = { peers ->
                Log.d("HideChat", "Znaleziono urządzenia: ${peers.deviceList.size}")
            },
            onConnectionReady = { ip ->
                appViewModel.onConnectionReady(ip)
            }
        )

        val dbManager = (application as HideChat).databaseManager

        setContent {
            RequestPermissions()

            AppNav(
                appViewModel = appViewModel,
                dbManager = dbManager
            )
        }
    }

    override fun onResume() {
        super.onResume()
        receiver?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(it, intentFilter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(it, intentFilter)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        receiver?.let { unregisterReceiver(it) }
    }
}