package com.catdex.app

import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

sealed interface Overlay {
    data object Camera : Overlay
    data class Result(val photo: Bitmap, val fromCamera: Boolean) : Overlay
    data class Detail(val id: String) : Overlay
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { MatkizApp() } }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(
            primary = Color(0xFFE8E8E8),
            onPrimary = Color(0xFF1A1A1A),
            secondary = Color(0xFFE08A3C),
            background = Color(0xFF121212),
            surface = Color(0xFF121212),
            surfaceVariant = Color(0xFF242424),
            onSurfaceVariant = Color(0xFFA8A8A8),
            outline = Color(0xFF3A3A3A),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF222222),
            onPrimary = Color.White,
            secondary = Color(0xFFC26A1E),
            background = Color(0xFFF6F6F6),
            surface = Color(0xFFF6F6F6),
            surfaceVariant = Color(0xFFE9E9E9),
            onSurfaceVariant = Color(0xFF666666),
            outline = Color(0xFFD0D0D0),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun MatkizApp() {
    val context = LocalContext.current
    val state = remember { AppState(context.applicationContext) }
    var tab by remember { mutableStateOf(0) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }

    LaunchedEffect(Unit) {
        state.load()
        val msg = state.syncWithServer()
        if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
    }

    BackHandler(enabled = overlay != null || tab != 0) {
        val o = overlay
        if (o == null) {
            tab = 0
        } else if (o is Overlay.Result) {
            overlay = Overlay.Camera
        } else {
            overlay = null
        }
    }

    when (val o = overlay) {
        null -> Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, null) }, label = { Text("Коллекция") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, null) }, label = { Text("Галерея") },
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Settings, null) }, label = { Text("Настройки") },
                    )
                }
            },
        ) { pad ->
            Box(Modifier.padding(bottom = pad.calculateBottomPadding())) {
                when (tab) {
                    0 -> CollectionScreen(
                        state = state,
                        onScan = { overlay = Overlay.Camera },
                        onOpen = { overlay = Overlay.Detail(it.id) },
                    )
                    1 -> GalleryScreen(state)
                    else -> SettingsScreen(state)
                }
            }
        }

        Overlay.Camera -> CameraScreen(
            onPhoto = { bmp, fromCamera -> overlay = Overlay.Result(bmp, fromCamera) },
            onClose = { overlay = null },
        )

        is Overlay.Result -> ResultScreen(
            state = state,
            photo = o.photo,
            fromCamera = o.fromCamera,
            onRetry = { overlay = Overlay.Camera },
            onSaved = { id -> overlay = Overlay.Detail(id) },
        )

        is Overlay.Detail -> DetailScreen(
            state = state,
            id = o.id,
            onBack = { overlay = null },
        )
    }
}
