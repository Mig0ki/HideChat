package com.example.hidechat.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.activity.compose.BackHandler
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hidechat.R
import com.example.hidechat.data.model.Room
import com.example.hidechat.viewmodel.RoomsViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.hidechat.data.model.User
import com.example.hidechat.viewmodel.AppViewModel

@Composable
fun RoomsScreen(navController: NavController, appViewModel: AppViewModel) {
    val context = LocalContext.current

    val factory = object : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            return RoomsViewModel(
                appViewModel.manager, appViewModel.channel, context,
                onRoomRemoved = { roomId ->
                    if (roomId == appViewModel.currentRoom?.roomId) {
                        appViewModel.markCurrentRoomStale()
                    }
                }
            ) as T
        }
    }

    val roomsViewModel: RoomsViewModel = viewModel(factory = factory)
    val rooms = roomsViewModel.rooms

    val connectionManager = appViewModel.connectionManager
    val hostIp = connectionManager.hostIp
    val isGroupOwner = connectionManager.isGroupOwner
    val isConnecting = connectionManager.isConnecting

    LaunchedEffect(hostIp, isGroupOwner) {
        if (hostIp != null && !isGroupOwner) {
            val roomId = appViewModel.currentRoom?.roomId
            if (roomId != null) {
                navController.navigate("chat/$roomId")
            }
        }
    }

    DisposableEffect(Unit) {
        roomsViewModel.startScanningForRooms()
        onDispose {}
    }

    BackHandler {
        roomsViewModel.stopScanningForRooms()
        try {
            appViewModel.manager.stopPeerDiscovery(appViewModel.channel, null)
        } catch (_: Exception) {}
        appViewModel.deleteUser()
        navController.popBackStack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(color = Color(0xFF000000))
    ) {
        Box(
            modifier = Modifier
                .background(color = Color(0xFF408A71))
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .background(color = Color(0xFF091413))
            ) {
                items(rooms) { room ->
                    RoomItem(
                        room = room,
                        onClick = {
                            appViewModel.selectRoom(room)
                            if (room.isPassword) {
                                navController.navigate("join_room")
                            } else {
                                try {
                                    appViewModel.initiateConnection(room)
                                } catch (e: SecurityException) {
                                    android.util.Log.e("WIFI_DIRECT", "Brak uprawnień: ${e.message}")
                                    Toast.makeText(context, "Brak uprawnień systemowych!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
            if (isConnecting) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x88000000))
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color(0xFF408A71))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "Łączenie…", color = Color.White)
                    }
                }
            }

            FloatingActionButton(
                onClick = {
                    roomsViewModel.stopScanningForRooms()
                    navController.navigate("create_room")
                },
                containerColor = Color(0xFF408A71),
                shape = RoundedCornerShape(60.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .width(50.dp)
                    .height(50.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", tint = Color.White)
            }
        }
    }
}

@Composable
fun RoomItem(room: Room, onClick: (Room) -> Unit) {
    Box {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .background(color = Color(0xFF408A71))
                .padding(16.dp)
        ) {
            Column(
            ) {
                Text(text = "Room: "+room.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(text = "Host: "+room.host.name, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(text = "password " + if(room.isPassword) "✅" else "❌", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onClick(room) },
                shape = RoundedCornerShape(0.dp),
                colors = ButtonDefaults.buttonColors(Color(0xFF408A71))
            ) {
                Text(text="JOIN", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    Spacer(modifier = Modifier.height(20.dp))
}

@Preview(
    showBackground = true
)
@Composable
fun PreviewRoomItem() {
    RoomItem(room = Room("1", "TEST_ROOM", User("1", "TEST_USER"), true), onClick = {})
}

//@Preview(
//    showBackground = true
//)
//@Composable
//fun PreviewRoomsScreen() {
//    val fakeViewModel = AppViewModel().apply { createUser("TEST_USER") }
//    RoomsScreen(navController = rememberNavController(), appViewModel = fakeViewModel)
//}