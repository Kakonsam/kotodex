package com.catdex.app

import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Collection : Screen
    data object Camera : Screen
    data class Result(val photo: Bitmap) : Screen
    data class Detail(val id: String) : Screen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { CatDexTheme { CatDexApp() } }
    }
}

@Composable
fun CatDexTheme(content: @Composable () -> Unit) {
    val orange = Color(0xFFFF8A3D)
    val scheme = if (isSystemInDarkTheme()) darkColorScheme(
        primary = orange, onPrimary = Color(0xFF2B1400),
        primaryContainer = Color(0xFF5A2C00), onPrimaryContainer = Color(0xFFFFDCC4),
        secondary = Color(0xFFFFB68A), background = Color(0xFF17120F), surface = Color(0xFF17120F),
        surfaceVariant = Color(0xFF2A221D),
    ) else lightColorScheme(
        primary = Color(0xFFE8701A), onPrimary = Color.White,
        primaryContainer = Color(0xFFFFDCC4), onPrimaryContainer = Color(0xFF331200),
        secondary = Color(0xFF8A5A3B), background = Color(0xFFFFF8F4), surface = Color(0xFFFFF8F4),
        surfaceVariant = Color(0xFFF6E7DD),
    )
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun CatDexApp() {
    val context = LocalContext.current
    val repo = remember { CatRepository(context.applicationContext) }
    val processor = remember { CatProcessor(context.applicationContext) }
    val scope = rememberCoroutineScope()

    var cats by remember { mutableStateOf<List<CatEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf<Screen>(Screen.Collection) }

    LaunchedEffect(Unit) {
        cats = repo.load()
        loaded = true
    }

    BackHandler(enabled = screen != Screen.Collection) {
        screen = if (screen is Screen.Result) Screen.Camera else Screen.Collection
    }

    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it::class },
        label = "screens",
    ) { s ->
        when (s) {
            Screen.Collection -> CollectionScreen(
                cats = cats,
                loaded = loaded,
                repo = repo,
                onScan = { screen = Screen.Camera },
                onOpen = { screen = Screen.Detail(it.id) },
            )

            Screen.Camera -> CameraScreen(
                onPhoto = { screen = Screen.Result(it) },
                onClose = { screen = Screen.Collection },
            )

            is Screen.Result -> ResultScreen(
                photo = s.photo,
                processor = processor,
                onRetry = { screen = Screen.Camera },
                onSave = { bmp, name, cutout ->
                    scope.launch {
                        cats = repo.add(cats, bmp, name, cutout)
                        screen = Screen.Detail(cats.first().id)
                    }
                },
            )

            is Screen.Detail -> {
                val cat = cats.find { it.id == s.id }
                if (cat == null) {
                    LaunchedEffect(Unit) { screen = Screen.Collection }
                } else {
                    DetailScreen(
                        cat = cat,
                        repo = repo,
                        onBack = { screen = Screen.Collection },
                        onRename = { name -> scope.launch { cats = repo.rename(cats, cat.id, name) } },
                        onDelete = {
                            scope.launch {
                                cats = repo.delete(cats, cat.id)
                                screen = Screen.Collection
                            }
                        },
                    )
                }
            }
        }
    }
}
