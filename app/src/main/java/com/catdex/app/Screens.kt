@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.catdex.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

fun formatDate(ms: Long): String = SimpleDateFormat("d MMM yyyy", Locale("ru")).format(Date(ms))

// ---------------------------------------------------------------- Коллекция

@Composable
fun CollectionScreen(state: AppState, onScan: () -> Unit, onOpen: (CatEntry) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Коллекция") },
                actions = {
                    Text(
                        "${state.points} ${pointsWord(state.points)}",
                        modifier = Modifier.padding(end = 16.dp),
                        style = MaterialTheme.typography.titleSmall,
                    )
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScan,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Сканировать") },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        if (state.loaded && state.cats.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "Пока пусто. Нажмите «Сканировать» и сфотографируйте кота.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(110.dp),
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(state.cats, key = { it.id }) { cat ->
                    CatThumb(cat, state, Modifier.clickable { onOpen(cat) })
                }
            }
        }
    }
}

@Composable
fun CatThumb(cat: CatEntry, state: AppState, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val frame = frameColor(cat.frame)
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (frame != null) Modifier.border(3.dp, frame, shape) else Modifier)
        ) {
            AsyncImage(
                model = state.repo.imageFile(cat),
                contentDescription = cat.name,
                contentScale = if (cat.cutout) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(if (cat.cutout) 8.dp else 0.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(cat.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (cat.points > 0) "№${cat.number} · +${cat.points}" else "№${cat.number}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------- Камера

@Composable
fun CameraScreen(onPhoto: (Bitmap, Boolean) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var busy by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    runCatching {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        val decoded = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val max = maxOf(info.size.width, info.size.height)
                            if (max > 1600) {
                                val k = 1600f / max
                                decoder.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
                            }
                        }
                        CatProcessor.normalize(decoded, 0)
                    }.getOrNull()
                }
                busy = false
                if (bmp != null) onPhoto(bmp, false)
                else Toast.makeText(context, "Не удалось открыть фото", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) { if (!hasPermission) permLauncher.launch(Manifest.permission.CAMERA) }

    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasPermission) {
            val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            DisposableEffect(lifecycleOwner) {
                val future = ProcessCameraProvider.getInstance(context)
                var provider: ProcessCameraProvider? = null
                future.addListener({
                    provider = future.get()
                    val preview = Preview.Builder().build()
                    preview.setSurfaceProvider(previewView.surfaceProvider)
                    try {
                        provider?.unbindAll()
                        provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Камера недоступна", Toast.LENGTH_SHORT).show()
                    }
                }, ContextCompat.getMainExecutor(context))
                onDispose { provider?.unbindAll() }
            }
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Нужен доступ к камере", color = Color.White, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Разрешить") }
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(8.dp),
        ) { Icon(Icons.Default.Close, "Закрыть", tint = Color.White) }

        Row(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(bottom = 32.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = {
                    galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                enabled = !busy,
                modifier = Modifier.width(96.dp),
            ) { Text("Галерея", color = Color.White) }

            Box(
                Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .border(4.dp, Color.White, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(if (busy) Color.Gray else Color.White)
                    .clickable(enabled = hasPermission && !busy) {
                        busy = true
                        imageCapture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bmp = runCatching {
                                    CatProcessor.normalize(image.toBitmap(), image.imageInfo.rotationDegrees)
                                }.getOrNull()
                                image.close()
                                scope.launch {
                                    busy = false
                                    if (bmp != null) onPhoto(bmp, true)
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                scope.launch {
                                    busy = false
                                    Toast.makeText(context, "Не удалось сделать снимок", Toast.LENGTH_SHORT).show()
                                }
                            }
                        })
                    },
            )

            Spacer(Modifier.width(96.dp))
        }
    }
}

// ---------------------------------------------------------------- Результат

private sealed interface Stage {
    data object Working : Stage
    data object NotCat : Stage
    data class Ready(val image: Bitmap, val cutout: Boolean, val award: Int, val note: String) : Stage
    data class Failed(val message: String) : Stage
}

@Composable
fun ResultScreen(
    state: AppState,
    photo: Bitmap,
    fromCamera: Boolean,
    onRetry: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf<Stage>(Stage.Working) }
    var force by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val hash = remember(photo) { CatProcessor.dHash(photo) }

    LaunchedEffect(photo, force) {
        stage = Stage.Working
        try {
            val a = state.processor.analyze(photo)
            state.lastLabels = a.labels
            val isCat = a.catConfidence != null
            if (!isCat && state.requireCat && !force) {
                stage = Stage.NotCat
                return@LaunchedEffect
            }
            val cut = state.processor.cutout(photo)
            val duplicate = state.cats.any { it.hash != 0L && java.lang.Long.bitCount(it.hash xor hash) <= 5 }
            var award = 0
            val note: String
            if (!fromCamera) {
                note = "Фото из галереи — баллы не начисляются."
            } else if (!isCat) {
                note = "Кот не распознан — баллы не начисляются."
            } else if (state.checkReal && a.looksLikePicture) {
                note = "Похоже на фото с экрана или картинку — баллы не начислены."
            } else if (duplicate) {
                note = "Такой снимок уже есть в коллекции — баллы не начислены."
            } else {
                award = state.pointsPerCat
                note = "+$award ${pointsWord(award)}"
            }
            stage = Stage.Ready(cut ?: photo, cut != null, award, note)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stage = Stage.Failed(e.message ?: "Ошибка обработки")
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = stage) {
            Stage.Working -> {
                Image(
                    photo.asImageBitmap(), null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.3f,
                )
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Обработка…")
                }
            }

            Stage.NotCat -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Кот не найден", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "На снимке не удалось распознать кота.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Переснять") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { force = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Сохранить без баллов")
                }
            }

            is Stage.Failed -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Ошибка", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(s.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Назад") }
            }

            is Stage.Ready -> Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onRetry) { Icon(Icons.Default.Close, "Отмена") }
                    Text("Новый кот", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Image(
                        s.image.asImageBitmap(), null,
                        contentScale = if (s.cutout) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().padding(if (s.cutout) 16.dp else 0.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    s.note,
                    color = if (s.award > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (s.award > 0) FontWeight.Bold else FontWeight.Normal,
                )
                if (!s.cutout) {
                    Text(
                        "Фон не удалён: модель ещё загружается через Google Play.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) name = it },
                    label = { Text("Имя кота") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            val id = state.addCat(s.image, name, s.cutout, s.award, fromCamera, hash)
                            onSaved(id)
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Сохранить") }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- Карточка кота

@Composable
fun DetailScreen(state: AppState, id: String, onBack: () -> Unit) {
    val cat = state.cats.find { it.id == id }
    if (cat == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember(cat.id) { mutableStateOf(cat.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    var publishing by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    val frame = frameColor(cat.frame)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Кот №${cat.number}") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Удалить") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .then(if (frame != null) Modifier.border(5.dp, frame, shape) else Modifier),
            ) {
                AsyncImage(
                    model = state.repo.imageFile(cat),
                    contentDescription = cat.name,
                    contentScale = if (cat.cutout) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (cat.cutout) 16.dp else 0.dp),
                )
            }
            Spacer(Modifier.height(16.dp))

            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 30) draft = it },
                label = { Text("Имя") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                trailingIcon = {
                    if (draft.trim() != cat.name && draft.isNotBlank()) {
                        TextButton(onClick = { scope.launch { state.renameCat(cat.id, draft) } }) { Text("ОК") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            InfoLine("Добавлен", formatDate(cat.createdAt))
            InfoLine("Источник", if (cat.fromCamera) "Камера" else "Галерея")
            InfoLine("Баллы", if (cat.points > 0) "+${cat.points}" else "—")

            Spacer(Modifier.height(16.dp))
            Text("Рамка", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            val available = FRAMES.filter { it.id.isEmpty() || it.id in state.ownedFrames }
            if (available.size == 1) {
                Text(
                    "Рамки покупаются за баллы в Настройках.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    available.forEach { f ->
                        if (f.id == cat.frame) {
                            Button(onClick = {}) { Text(f.title) }
                        } else {
                            OutlinedButton(onClick = { scope.launch { state.setFrame(cat.id, f.id) } }) { Text(f.title) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            if (state.cloud.configured) {
                Button(
                    onClick = {
                        if (state.nickname.isBlank()) {
                            Toast.makeText(context, "Сначала укажите ник в Настройках", Toast.LENGTH_SHORT).show()
                        } else {
                            publishing = true
                            scope.launch {
                                try {
                                    state.cloud.publish(state.prefs.playerId, state.nickname, cat.name, state.repo.pngBytes(cat))
                                    state.markPublished(cat.id)
                                    Toast.makeText(context, "Опубликовано", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Ошибка: ${e.message}", Toast.LENGTH_LONG).show()
                                }
                                publishing = false
                            }
                        }
                    },
                    enabled = !publishing && !cat.published,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (cat.published) "Опубликовано" else "Опубликовать в общую галерею") }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val ok = state.repo.exportToGallery(cat)
                        Toast.makeText(
                            context,
                            if (ok) "Сохранено в Pictures/MatkizScanner" else "Не удалось сохранить",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Сохранить на телефон") }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить «${cat.name}»?") },
            text = { Text("Баллы за этого кота останутся у вас.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { state.deleteCat(cat.id); onBack() }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value)
    }
}
