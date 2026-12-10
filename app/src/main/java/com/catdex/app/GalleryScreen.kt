@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.catdex.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun GalleryScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var posts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var donateTo by remember { mutableStateOf<Post?>(null) }
    var deleteTarget by remember { mutableStateOf<Post?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    val configured = state.cloud.configured

    LaunchedEffect(state.serverUrl, state.serverKey, reloadKey) {
        if (!configured) return@LaunchedEffect
        loading = true
        error = null
        val msg = state.syncWithServer()
        if (msg != null) Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        try {
            posts = state.cloud.posts()
        } catch (e: Exception) {
            error = e.message ?: "Нет связи с сервером"
        }
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Общая галерея") },
                actions = {
                    if (configured) {
                        IconButton(onClick = { reloadKey++ }, enabled = !loading) {
                            Icon(Icons.Default.Refresh, "Обновить")
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            when {
                !configured -> CenterText(
                    "Общая галерея не подключена.\nАдминистратор может указать сервер в Настройках."
                )
                loading && posts.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null && posts.isEmpty() -> CenterText("Ошибка: $error")
                posts.isEmpty() -> CenterText("Пока никто ничего не опубликовал.")
                else -> LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(posts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            isMine = post.playerId == state.prefs.playerId,
                            isAdmin = state.isAdmin,
                            onDonate = {
                                if (state.nickname.isBlank()) {
                                    Toast.makeText(context, "Сначала укажите ник в Настройках", Toast.LENGTH_SHORT).show()
                                } else {
                                    donateTo = post
                                }
                            },
                            onDelete = { deleteTarget = post },
                        )
                    }
                }
            }
        }
    }

    val target = donateTo
    if (target != null) {
        var amount by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { donateTo = null },
            title = { Text("Подарить баллы") },
            text = {
                Column {
                    Text("Игроку ${target.playerName}. У вас ${state.points} ${pointsWord(state.points)}.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { v -> amount = v.filter { it.isDigit() }.take(6) },
                        label = { Text("Сколько") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = amount.toIntOrNull() ?: 0
                    if (n <= 0 || n > state.points) {
                        Toast.makeText(context, "Неверное количество", Toast.LENGTH_SHORT).show()
                    } else {
                        donateTo = null
                        scope.launch {
                            try {
                                state.cloud.donate(state.prefs.playerId, state.nickname, target.playerId, n)
                                state.addPoints(-n)
                                Toast.makeText(context, "Отправлено: $n ${pointsWord(n)}", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }) { Text("Подарить") }
            },
            dismissButton = { TextButton(onClick = { donateTo = null }) { Text("Отмена") } },
        )
    }

    val del = deleteTarget
    if (del != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Удалить публикацию?") },
            text = { Text("«${del.catName}» от ${del.playerName}") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        try {
                            state.cloud.deletePost(del.id)
                            posts = posts.filterNot { it.id == del.id }
                        } catch (e: Exception) {
                            Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun PostCard(post: Post, isMine: Boolean, isAdmin: Boolean, onDonate: () -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        AsyncImage(
            model = post.imageUrl,
            contentDescription = post.catName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp),
        )
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(post.catName, style = MaterialTheme.typography.titleMedium)
            Text(
                "${post.playerName} · ${post.createdAt.take(10)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!isMine || isAdmin) {
                Row {
                    if (!isMine) TextButton(onClick = onDonate) { Text("Подарить баллы") }
                    if (isAdmin) TextButton(onClick = onDelete) { Text("Удалить") }
                }
            }
        }
    }
}

@Composable
fun CenterText(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
