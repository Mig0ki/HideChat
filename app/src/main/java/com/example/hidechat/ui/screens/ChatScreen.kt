package com.example.hidechat.ui.screens

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.example.hidechat.R
import com.example.hidechat.data.model.Message
import com.example.hidechat.data.model.User
import com.example.hidechat.network.MediaUtils
import com.example.hidechat.viewmodel.AppViewModel
import com.example.hidechat.viewmodel.ChatViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ChatScreen(
    navController: NavController,
    appViewModel: AppViewModel,
    chatViewModel: ChatViewModel
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var messageContent by remember { mutableStateOf("") }
    var showDialog by remember { mutableStateOf(false) }
    var pendingMediaData by remember { mutableStateOf<String?>(null) }
    var pendingMediaMime by remember { mutableStateOf<String?>(null) }
    var pendingType by remember { mutableStateOf("TEXT") }
    var isEncoding by remember { mutableStateOf(false) }

    val messages = chatViewModel.messages
    val sessionEnded  = chatViewModel.sessionEnded
    val handshakeFailed = chatViewModel.handshakeFailed
    val currentRoom = appViewModel.currentRoom
    val isHost = currentRoom?.host?.id == appViewModel.user?.id

    val listState = rememberLazyListState()
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            if (info.visibleItemsInfo.isEmpty()) return@derivedStateOf true
            val lastVisible = info.visibleItemsInfo.last().index
            lastVisible >= info.totalItemsCount - 2
        }
    }

    LaunchedEffect(messages.size) {
        if (isAtBottom && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
            delay(450)
            listState.scrollToItem(messages.size - 1)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            val mimeType = context.contentResolver.getType(it)
            isEncoding = true
            coroutineScope.launch(Dispatchers.IO) {
                val result: Pair<String, String>? = when {
                    mimeType?.startsWith("image/") == true -> MediaUtils.encodeImage(context, it)
                    mimeType?.startsWith("video/") == true -> MediaUtils.encodeVideo(context, it)
                    else -> null
                }
                withContext(Dispatchers.Main) {
                    isEncoding = false
                    when {
                        result != null -> {
                            pendingMediaData = result.first
                            pendingMediaMime = result.second
                            pendingType = if (mimeType?.startsWith("video/") == true) "VIDEO" else "IMAGE"
                        }
                        mimeType?.startsWith("video/") == true ->
                            Toast.makeText(
                                context,
                                "Film za duży (maks ${MediaUtils.MAX_VIDEO_MB} MB)",
                                Toast.LENGTH_LONG
                            ).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val hostIp = if (isHost) "192.168.49.1" else appViewModel.connectionManager.hostIp ?: "192.168.49.1"
        chatViewModel.startChatSession(
            amIHost = isHost,
            room = currentRoom,
            hostIp = hostIp,
            password = appViewModel.roomPassword
        )
    }

    LaunchedEffect(sessionEnded) {
        if (sessionEnded) {
            MediaUtils.clearMediaCache(context)
            Toast.makeText(context, "Host zamknął pokój", Toast.LENGTH_LONG).show()
            chatViewModel.leaveRoom()
            appViewModel.resetConnectionState()
            navController.navigate("rooms") {
                popUpTo("rooms") { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(handshakeFailed) {
        if (handshakeFailed) {
            MediaUtils.clearMediaCache(context)
            Toast.makeText(context, "Nieprawidłowe hasło — uwierzytelnienie nieudane", Toast.LENGTH_LONG).show()
            chatViewModel.leaveRoom()
            appViewModel.resetConnectionState()
            navController.navigate("rooms") {
                popUpTo("rooms") { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    BackHandler { showDialog = true }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
    ) {
        Box(
            modifier = Modifier
                .background(Color(0xFF408A71))
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.app_name) + " - " + appViewModel.currentRoom?.name,
                    fontSize = 20.sp, fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { showDialog = true }, modifier = Modifier.size(20.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null,
                        tint = Color.White, modifier = Modifier.size(20.dp))
                }
                if (showDialog) {
                    val amIOwner = appViewModel.user?.id == appViewModel.currentRoom?.host?.id
                    AlertDialog(
                        onDismissRequest = { showDialog = false },
                        title   = { Text(stringResource(R.string.leaving_room)) },
                        text    = { Text(stringResource(if (amIOwner) R.string.delete_room_info else R.string.leaving_room_info)) },
                        confirmButton = {
                            TextButton(onClick = {
                                showDialog = false
                                MediaUtils.clearMediaCache(context)
                                chatViewModel.leaveRoom()
                                if (amIOwner) appViewModel.deleteRoom()
                                appViewModel.resetConnectionState()
                                navController.navigate("rooms") {
                                    popUpTo("rooms") { inclusive = false }
                                    launchSingleTop = true
                                }
                            }) { Text(stringResource(R.string.confirm)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showDialog = false }) {
                                Text(stringResource(R.string.deny))
                            }
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        LazyColumn(
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .background(Color(0xFF091413))
                .fillMaxWidth()
        ) {
            items(messages) { message -> MessageItem(message) }
        }

        Box(
            contentAlignment = Alignment.BottomEnd,
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .background(Color(0xFF091413))
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    if (pendingMediaData != null) {
                        Text(
                            text = if (pendingType == "VIDEO") "Wideo gotowe do wysłania!"
                                   else "Zdjęcie gotowe do wysłania!",
                            color = Color(0xFF408A71), fontSize = 12.sp,
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                        )
                    }
                    if (isEncoding) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
                            color = Color(0xFF408A71)
                        )
                    }
                    TextField(
                        value = messageContent,
                        onValueChange = { messageContent = it },
                        placeholder = { Text("Napisz wiadomość", fontSize = 16.sp, color = Color.Black) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(
                    onClick = {
                        mediaPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    enabled = !isEncoding
                ) {
                    Icon(Icons.Default.AttachFile, null,
                        tint = if (isEncoding) Color.Gray else Color.White)
                }
                IconButton(
                    onClick = {
                        if (messageContent.isNotEmpty() || pendingMediaData != null) {
                            chatViewModel.sendMessage(
                                messageContent = messageContent,
                                user = appViewModel.user ?: User("0", "ERROR_USER"),
                                mediaData = pendingMediaData,
                                mediaMime = pendingMediaMime,
                                type = if (pendingMediaData != null) pendingType else "TEXT"
                            )
                            messageContent = ""; pendingMediaData = null
                            pendingMediaMime = null; pendingType = "TEXT"
                            keyboardController?.hide(); focusManager.clearFocus()

                            coroutineScope.launch {
                                if (messages.isNotEmpty()) {
                                    listState.animateScrollToItem(messages.size - 1)
                                }
                            }
                        }
                    },
                    enabled = !isEncoding
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, null,
                        tint = if (isEncoding) Color.Gray else Color.White)
                }
            }
        }
    }
}

@Composable
fun MessageItem(message: Message) {
    val context = LocalContext.current

    val mediaFile by produceState<File?>(initialValue = null, key1 = message.id) {
        value = withContext(Dispatchers.IO) {
            when {
                message.mediaData != null && message.mediaMime != null ->
                    MediaUtils.decodeToCacheFile(context, message.id, message.mediaData, message.mediaMime)
                message.mediaPath != null ->
                    File(message.mediaPath).takeIf { it.exists() }
                else -> null
            }
        }
    }

    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .background(Color.White)
        ) {
            Box(modifier = Modifier.fillMaxWidth().background(Color(0xFF408A71))) {
                Text(message.senderName, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (!message.text.isNullOrEmpty()) {
                Text(message.text, fontSize = 16.sp, modifier = Modifier.padding(4.dp))
            }
            when (message.type) {
                "IMAGE" -> {
                    val file = mediaFile
                    when {
                        file != null -> AsyncImage(
                            model = file, contentDescription = null,
                            modifier = Modifier.fillMaxWidth().padding(4.dp)
                        )
                        message.mediaData == null && message.mediaPath == null -> Text(
                            text = "📷 Zdjęcie",
                            fontSize = 14.sp, color = Color.Gray,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
                "VIDEO" -> {
                    val file = mediaFile
                    when {
                        file != null -> VideoPlayer(file = file)
                        message.mediaData == null && message.mediaPath == null -> Text(
                            text = "🎬 Wideo",
                            fontSize = 14.sp, color = Color.Gray,
                            modifier = Modifier.padding(4.dp)
                        )
                    }
                }
            }
        }
    }
    Spacer(modifier = Modifier.height(20.dp))
}

@Composable
fun VideoPlayer(file: File) {
    var isPlaying by remember { mutableStateOf(false) }
    var showFullscreen  by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(0) }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var videoRatio by remember { mutableFloatStateOf(16f / 9f) }
    var isSeeking by remember { mutableStateOf(false) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            if (!isSeeking) {
                try {
                    val mp = mediaPlayerRef.value ?: break
                    if (!mp.isPlaying) break
                    if (duration > 0) currentProgress = mp.currentPosition.toFloat() / duration
                } catch (_: Exception) { break }
            }
            delay(500)
        }
    }

    DisposableEffect(file.absolutePath) {
        onDispose {
            mediaPlayerRef.value?.release()
            mediaPlayerRef.value = null
        }
    }

    if (showFullscreen) {
        FullscreenVideoDialog(file = file, onDismiss = { showFullscreen = false })
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(videoRatio)
                .background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory  = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                MediaPlayer().apply {
                                    try {
                                        setDataSource(file.absolutePath)
                                        setSurface(Surface(st))
                                        setOnPreparedListener { mp ->
                                            mediaPlayerRef.value = mp
                                            duration = mp.duration
                                            val vw = mp.videoWidth; val vh = mp.videoHeight
                                            if (vw > 0 && vh > 0) videoRatio = vw.toFloat() / vh
                                        }
                                        setOnCompletionListener { _ ->
                                            currentProgress = 1f; isPlaying = false
                                        }
                                        setOnErrorListener { _, _, _ ->
                                            release(); mediaPlayerRef.value = null; true
                                        }
                                        prepareAsync()
                                    } catch (e: Exception) { release() }
                                }
                            }
                            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                mediaPlayerRef.value?.release(); mediaPlayerRef.value = null; return true
                            }
                            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                        }
                    }
                }
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xCC1A1A1A))
                .padding(horizontal = 4.dp, vertical = 2.dp)
        ) {
            IconButton(
                onClick = {
                    val mp = mediaPlayerRef.value ?: return@IconButton
                    try {
                        if (isPlaying) {
                            mp.pause(); isPlaying = false
                        } else {
                            if (currentProgress >= 0.99f) { mp.seekTo(0); currentProgress = 0f }
                            mp.start(); isPlaying = true
                        }
                    } catch (_: Exception) {}
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Text(formatMs((currentProgress * duration).toInt()),
                color = Color.White, fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 2.dp))
            Slider(
                value = currentProgress,
                onValueChange = { v -> isSeeking = true; currentProgress = v },
                onValueChangeFinished = {
                    isSeeking = false
                    try { mediaPlayerRef.value?.seekTo((currentProgress * duration).toInt()) }
                    catch (_: Exception) {}
                },
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color(0xFF408A71),
                    inactiveTrackColor = Color(0x66FFFFFF)
                )
            )
            Text(formatMs(duration), color = Color.White, fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 2.dp))
            IconButton(
                onClick = { try { mediaPlayerRef.value?.pause() } catch (_: Exception) {}
                    isPlaying = false; showFullscreen = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Default.Fullscreen, null, tint = Color.White,
                    modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun FullscreenVideoDialog(file: File, onDismiss: () -> Unit) {
    var isPlaying by remember { mutableStateOf(false) }
    var duration by remember { mutableIntStateOf(0) }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var isSeeking by remember { mutableStateOf(false) }
    var videoRatio by remember { mutableFloatStateOf(16f / 9f) }
    val mediaPlayerRef  = remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            if (!isSeeking) {
                try {
                    val mp = mediaPlayerRef.value ?: break
                    if (!mp.isPlaying) break
                    if (duration > 0) currentProgress = mp.currentPosition.toFloat() / duration
                } catch (_: Exception) { break }
            }
            delay(500)
        }
    }

    DisposableEffect(file.absolutePath) {
        onDispose {
            mediaPlayerRef.value?.release()
            mediaPlayerRef.value = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows  = false
        )
    ) {
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val win = (dialogView.parent as? DialogWindowProvider)?.window
            if (win != null) {
                val ctrl = WindowInsetsControllerCompat(win, win.decorView)
                ctrl.hide(WindowInsetsCompat.Type.systemBars())
                ctrl.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
            onDispose {
                val win2 = (dialogView.parent as? DialogWindowProvider)?.window
                if (win2 != null) {
                    WindowInsetsControllerCompat(win2, win2.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(videoRatio)
                    .align(Alignment.Center)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory  = { ctx ->
                        TextureView(ctx).apply {
                            isClickable = false
                            isFocusable = false
                            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                                    MediaPlayer().apply {
                                        try {
                                            setDataSource(file.absolutePath)
                                            setSurface(Surface(st))
                                            setOnPreparedListener { mp ->
                                                mediaPlayerRef.value = mp
                                                duration = mp.duration
                                                val vw = mp.videoWidth
                                                val vh = mp.videoHeight
                                                if (vw > 0 && vh > 0) videoRatio = vw.toFloat() / vh
                                            }
                                            setOnCompletionListener { _ -> currentProgress = 1f; isPlaying = false }
                                            setOnErrorListener      { _, _, _ -> release(); mediaPlayerRef.value = null; true }
                                            prepareAsync()
                                        } catch (e: Exception) { release() }
                                    }
                                }
                                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                                    mediaPlayerRef.value?.release(); mediaPlayerRef.value = null; return true
                                }
                                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                            }
                        }
                    }
                )
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            ) {
                Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xBB000000))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = {
                        val mp = mediaPlayerRef.value ?: return@IconButton
                        try {
                            if (isPlaying) {
                                mp.pause(); isPlaying = false
                            } else {
                                if (currentProgress >= 0.99f) {
                                    mp.seekTo(0); currentProgress = 0f
                                }
                                mp.start(); isPlaying = true
                            }
                        } catch (_: Exception) {}
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp)
                    )
                }
                Text(
                    text = formatMs((currentProgress * duration).toInt()),
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Slider(
                    value = currentProgress,
                    onValueChange = { v ->
                        isSeeking = true
                        currentProgress = v
                    },
                    onValueChangeFinished = {
                        isSeeking = false
                        mediaPlayerRef.value?.seekTo((currentProgress * duration).toInt())
                    },
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor  = Color(0xFF408A71),
                        inactiveTrackColor = Color(0x66FFFFFF)
                    )
                )
                Text(
                    text = formatMs(duration),
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}
private fun formatMs(ms: Int): String {
    if (ms <= 0) return "0:00"
    val sec = ms / 1000
    return "%d:%02d".format(sec / 60, sec % 60)
}

@Preview(showBackground = true)
@Composable
fun PreviewMessageItem() {
    MessageItem(Message(id = "t", senderId = "1", senderName = "Hughie",
        timestamp = 0, text = "Siema", imageUrl = ""))
}
