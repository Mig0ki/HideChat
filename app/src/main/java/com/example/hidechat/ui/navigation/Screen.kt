package com.example.hidechat.ui.navigation

sealed class Screen(val route: String) {
    data object Start : Screen("start")
    data object Rooms : Screen("rooms")
    data object Chat : Screen("chat")
    data object CreateRoom : Screen("create_room")
}
