package com.example.hidechat.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.hidechat.R
import com.example.hidechat.viewmodel.AppViewModel

@Composable
fun JoinRoomScreen(navController: NavController, appViewModel: AppViewModel) {
    val context  = androidx.compose.ui.platform.LocalContext.current
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val connectionManager = appViewModel.connectionManager
    val hostIp = connectionManager.hostIp
    val isGroupOwner = connectionManager.isGroupOwner
    val isConnecting = connectionManager.isConnecting
    val connectionFailed = connectionManager.connectionFailed
    val currentRoomStale = appViewModel.currentRoomStale

    LaunchedEffect(currentRoomStale) {
        if (currentRoomStale) {
            Toast.makeText(context, "Pokój został zamknięty!", Toast.LENGTH_LONG).show()
            appViewModel.resetConnectionState()
            navController.navigate("rooms") {
                popUpTo("rooms") { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(connectionFailed) {
        if (connectionFailed) {
            connectionManager.connectionFailed = false
            Toast.makeText(context, "Utracono połączenie z pokojem!", Toast.LENGTH_LONG).show()
            appViewModel.resetConnectionState()
            navController.navigate("rooms") {
                popUpTo("rooms") { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(hostIp, isGroupOwner) {
        if (hostIp != null && !isGroupOwner) {
            val roomId = appViewModel.currentRoom?.roomId
            if (roomId != null) {
                navController.navigate("chat/$roomId") {
                    popUpTo("rooms") { inclusive = false }
                    launchSingleTop = true
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF091413))
    ) {
        Box(
            modifier = Modifier
                .background(Color(0xFF408A71))
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(80.dp))

        Column(
            modifier = Modifier
                .background(Color(0xFF408A71))
                .align(Alignment.CenterHorizontally)
                .padding(16.dp)
        ) {
            Text(
                text = "Pokój: ${appViewModel.currentRoom?.name ?: ""}",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hasło:", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                TextField(
                    value = password,
                    onValueChange = { password = it; errorMessage = null },
                    placeholder = { Text("Wprowadź hasło", fontSize = 16.sp, color = Color.Black) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = Color(0xFFFF5555),
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (isConnecting) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                CircularProgressIndicator(color = Color(0xFF408A71))
                Spacer(modifier = Modifier.height(8.dp))
                Text("Łączenie…", color = Color.White)
            }
        } else {
            Button(
                onClick = {
                    if (password.isEmpty()) {
                        errorMessage = "Wprowadź hasło!"
                        return@Button
                    }
                    if (appViewModel.currentRoomStale) {
                        errorMessage = "Pokój został zamknięty!"
                        return@Button
                    }

                    val room = appViewModel.currentRoom ?: return@Button
                    appViewModel.setRoomPassword(password)
                    try {
                        appViewModel.initiateConnection(room)
                    } catch (e: SecurityException) {
                        errorMessage = "Brak uprawnień systemowych!"
                    }
                },
                shape  = RoundedCornerShape(0.dp),
                colors = ButtonDefaults.buttonColors(Color(0xFF408A71)),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Dołącz", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
