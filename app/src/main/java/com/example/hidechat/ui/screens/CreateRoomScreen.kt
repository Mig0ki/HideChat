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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.example.hidechat.R
import com.example.hidechat.viewmodel.AppViewModel

@Composable
fun CreateRoomScreen(navController: NavController, appViewModel: AppViewModel) {
    val context = LocalContext.current
    var roomName by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(color = Color(0xFF091413))
    ) {
        Box(
            modifier = Modifier
                .background(color = Color(0xFF408A71))
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(text = stringResource(R.string.app_name), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(120.dp))

        Column (
            modifier = Modifier
                .background(color = Color(0xFF408A71))
                .align(Alignment.CenterHorizontally)
                .padding(14.dp)
        ) {
            Row (
                verticalAlignment = Alignment.CenterVertically
            ){
                Text(text = "Room:", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                TextField(
                    value = roomName,
                    onValueChange = { roomName = it },
                    placeholder = { Text(text="Enter room name", fontSize = 16.sp, color = Color.Black) },
                    modifier = Modifier
                        .padding(start = 10.dp)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
            Row (
                verticalAlignment = Alignment.CenterVertically
            ){
                Text(text = "Password:", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Checkbox(
                    checked = checked,
                    onCheckedChange = { checked = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = Color.Black,
                        uncheckedColor = Color.Black
                    )
                )
                if (checked) {
                    Spacer(modifier = Modifier.height(20.dp))
                    TextField(
                        value = password,
                        onValueChange = { password = it },
                        placeholder = { Text(text="Enter password", fontSize = 16.sp, color = Color.Black) },
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .width(200.dp)
                    )
                }
            }

        }

        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick ={
            val check = appViewModel.createRoom(roomName, checked, password)
            if (check.isSuccess) {
                navController.navigate("chat/${appViewModel.currentRoom?.roomId}")
            } else {
                Toast.makeText(context, check.message, Toast.LENGTH_SHORT).show()
            }
        },
            shape = RoundedCornerShape(0.dp),
            colors = ButtonDefaults.buttonColors(Color(0xFF408A71)),
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
        ) {
            Text("Create")
        }
    }
}

//@Preview(
//    showBackground = true
//)
//@Composable
//fun PreviewCreateRoomScreen() {
//    val fakeViewModel = AppViewModel().apply { createUser("TEST_USER") }
//    CreateRoomScreen(navController = rememberNavController(), appViewModel = fakeViewModel)
//}