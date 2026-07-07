package com.example.hidechat.ui.navigation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.hidechat.data.local.db.DatabaseManager
import com.example.hidechat.ui.screens.ChatScreen
import com.example.hidechat.ui.screens.CreateRoomScreen
import com.example.hidechat.ui.screens.JoinRoomScreen
import com.example.hidechat.ui.screens.RoomsScreen
import com.example.hidechat.ui.screens.StartScreen
import com.example.hidechat.viewmodel.AppViewModel
import com.example.hidechat.viewmodel.ChatViewModel

@Composable
fun AppNav(appViewModel: AppViewModel, dbManager: DatabaseManager) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = "start"
    ) {
        composable("start") { StartScreen(navController, appViewModel) }
        composable("rooms") { RoomsScreen(navController, appViewModel) }
        composable("chat/{roomId}") { backStackEntry ->
            val context = LocalContext.current
            val chatViewModelFactory = remember {
                object : androidx.lifecycle.ViewModelProvider.Factory {
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return ChatViewModel(
                            wifiP2pManager = appViewModel.manager,
                            wifiP2pChannel = appViewModel.channel,
                            databaseManager = dbManager,
                            context = context.applicationContext
                        ) as T
                    }
                }
            }

            val chatViewModel: ChatViewModel = androidx.lifecycle.viewmodel.compose.viewModel(
                factory = chatViewModelFactory
            )

            ChatScreen(navController, appViewModel, chatViewModel)
        }
        composable("create_room") { CreateRoomScreen(navController, appViewModel) }
        composable("join_room")   { JoinRoomScreen(navController, appViewModel) }
    }
}