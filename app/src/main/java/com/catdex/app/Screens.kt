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
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

private val catNames = listOf(
    "Барсик", "Мурка", "Пушок", "Васька", "Рыжик", "Снежок", "Тиша", "Симба", "Луна", "Персик",
    "Маркиз", "Соня", "Кузя", "Бусинка", "Уголёк", "Тигра", "Мася", "Пират", "Зефир", "Боня",
    "Шустрик", "Плюша", "Граф", "Ириска", "Тыковка", "Филя", "Дымок", "Мила", "Лёва", "Кекс",
)

// ---------------------------------------------------------------- Коллекция

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    cats: List<CatEntry>,
    loaded: Boolean,
    repo: CatRepository,
    onScan: () -> Unit,
    onOpen: (CatEntry) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Котодекс", fontWeight = FontWeight.Black)
                        Text(
                            catsCount(cats.size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onScan,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Сканировать кота") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        if (loaded && cats.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(pad).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🐈", fontSize = 96.sp)
                Spacer(Modifier.height(16.dp))
                Text("Коллекция пуста", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Найдите кота, отсканируйте его — и он появится здесь уже без фона.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 100.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(cats, key = { it.id }) { cat ->
                    CatCard(cat, repo, Modifier.clickable { onOpen(cat) })
                }
            }
        }
    }
}

private fun catsCount(n: Int): String {
    val m10 = n % 10; val m100 = n % 100
    val word = when {
        m10 == 1 && m100 != 11 -> "кот"
        m10 in 2..4 && m100 !in 12..14 -> "кота"
        else -> "котов"
    }
    return "$n $word в коллекции"
}

@Composable
fun CatCard(cat: CatEntry, repo: CatRepository, modifier: Modifier = Modifier) {
    val c = Color(cat.color)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(0.78f)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(c.copy(alpha = 0.95f), c.copy(alpha = 0.45f))))
    ) {
        AsyncImage(
            model = repo.imageFile(cat),
            contentDescription = cat.name,
            contentScale = if (cat.cutout) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .padding(if (cat.cutout) PaddingValues(start = 10.dp, end = 10.dp, top = 28.dp, bottom = 40.dp) else PaddingValues(0.dp))
        )
        Text(
            "#%03d".format(cat.number),
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            color = Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Black,
            fontSize = 13.sp,
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f))))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                cat.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---------------------------------------------------------------- Камера

@Composable
fun CameraScreen(onPhoto: (Bitmap) -> Unit, onClose: () -> Unit) {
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
                        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            val max = maxOf(info.size.width, info.size.height)
                            if (max > 1600) {
                                val k = 1600f / max
                                decoder.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
                            }
                        }.let { CatProcessor.normalize(it, 0) }
                    }.getOrNull()
                }
                busy = false
                if (bmp != null) onPhoto(bmp)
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
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    runCatching {
                        provider?.unbindAll()
                        provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                    }.onFailure {
                        Toast.makeText(context, "Камера недоступна", Toast.LENGTH_SHORT).show()
                    }
                }, ContextCompat.getMainExecutor(context))
                onDispose { provider?.unbindAll() }
            }
            ScanFrame(Modifier.fillMaxSize())
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("📷", fontSize = 64.sp)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Нужен доступ к камере, чтобы сканировать котов",
                    color = Color.White, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Разрешить") }
            }
        }

        // Верх
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Закрыть", tint = Color.White) }
            Spacer(Modifier.weight(1f))
        }
        Text(
            "Наведите камеру на кота",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp)
                .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp),
        )

        // Низ
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(bottom = 28.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f))
                    .clickable(enabled = !busy) {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center,
            ) { Text("🖼", fontSize = 24.sp) }

            Box(
                Modifier.size(84.dp).clip(CircleShape).border(5.dp, Color.White, CircleShape).padding(9.dp)
                    .clip(CircleShape).background(if (busy) Color.White.copy(alpha = 0.4f) else Color.White)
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
                                    if (bmp != null) onPhoto(bmp)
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
                contentAlignment = Alignment.Center,
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
            }

            Spacer(Modifier.size(56.dp))
        }
    }
}

@Composable
private fun ScanFrame(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "scan")
    val line by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "line")
    val accent = Color(0xFFFF8A3D)
    Canvas(modifier) {
        val side = size.width * 0.78f
        val left = (size.width - side) / 2
        val top = (size.height - side) / 2 - size.height * 0.04f
        drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(left, top), size = Size(side, side),
            cornerRadius = CornerRadius(48f, 48f), style = Stroke(width = 6f),
        )
        val y = top + side * line
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, accent, Color.Transparent), left, left + side),
            Offset(left + 20f, y), Offset(left + side - 20f, y), strokeWidth = 6f,
        )
    }
}

// ---------------------------------------------------------------- Результат сканирования

private sealed interface Stage {
    data object Detecting : Stage
    data object NotCat : Stage
    data object Cutting : Stage
    data class Ready(val image: Bitmap, val cutout: Boolean) : Stage
    data class Error(val message: String) : Stage
}

@Composable
fun ResultScreen(
    photo: Bitmap,
    processor: CatProcessor,
    onRetry: () -> Unit,
    onSave: (Bitmap, String, Boolean) -> Unit,
) {
    var stage by remember { mutableStateOf<Stage>(Stage.Detecting) }
    var name by remember { mutableStateOf(catNames.random()) }
    var saving by remember { mutableStateOf(false) }
    var force by remember { mutableStateOf(false) }

    LaunchedEffect(photo, force) {
        try {
            if (!force) {
                stage = Stage.Detecting
                if (processor.detectCat(photo) == null) {
                    stage = Stage.NotCat
                    return@LaunchedEffect
                }
            }
            stage = Stage.Cutting
            val cut = processor.cutout(photo)
            stage = Stage.Ready(cut ?: photo, cut != null)
        } catch (e: Exception) {
            stage = Stage.Error(e.message ?: "Неизвестная ошибка")
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (val s = stage) {
            Stage.Detecting, Stage.Cutting -> {
                Image(
                    photo.asImageBitmap(), null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    alpha = 0.35f,
                )
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (s == Stage.Detecting) "Ищу кота…" else "Вырезаю кота из фона…",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    )
                }
            }

            Stage.NotCat -> MessageBox(
                emoji = "🤔",
                title = "Кота не видно",
                text = "Попробуйте подойти ближе или сфотографировать при лучшем свете.",
                primary = "Ещё раз" to onRetry,
                secondary = "Это кот, добавить" to { force = true },
            )

            is Stage.Error -> MessageBox(
                emoji = "😿",
                title = "Что-то пошло не так",
                text = s.message,
                primary = "Ещё раз" to onRetry,
                secondary = null,
            )

            is Stage.Ready -> {
                var shown by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { shown = true }
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
                        .verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (s.cutout) "Новый кот пойман! 🎉" else "Кот пойман! 🎉",
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black,
                    )
                    if (!s.cutout) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Фон убрать не вышло — модель ещё скачивается через Google Play. Попробуйте позже.",
                            style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(0.9f).clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        if (s.cutout) Checkerboard(Modifier.fillMaxSize())
                        val pop by animateFloatAsState(
                            targetValue = if (shown) 1f else 0f,
                            animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
                            label = "pop",
                        )
                        Image(
                            s.image.asImageBitmap(), name,
                            contentScale = if (s.cutout) ContentScale.Fit else ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = pop
                                    scaleY = pop
                                    alpha = pop.coerceIn(0f, 1f)
                                }
                                .padding(if (s.cutout) 16.dp else 0.dp),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { if (it.length <= 30) name = it },
                            label = { Text("Имя кота") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = { name = catNames.random() }, contentPadding = PaddingValues(12.dp)) {
                            Text("🎲", fontSize = 20.sp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { saving = true; onSave(s.image, name, s.cutout) },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                    ) {
                        Icon(Icons.Default.Check, null)
                        Spacer(Modifier.width(8.dp))
                        Text("В коллекцию", fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Переснять")
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBox(
    emoji: String,
    title: String,
    text: String,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>?,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(emoji, fontSize = 80.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        Spacer(Modifier.height(24.dp))
        Button(onClick = primary.second, modifier = Modifier.fillMaxWidth()) { Text(primary.first) }
        if (secondary != null) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = secondary.second, modifier = Modifier.fillMaxWidth()) { Text(secondary.first) }
        }
    }
}

@Composable
private fun Checkerboard(modifier: Modifier) {
    val a = MaterialTheme.colorScheme.surfaceVariant
    val b = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    Canvas(modifier) {
        drawRect(a)
        val cell = 22.dp.toPx()
        var y = 0f; var row = 0
        while (y < size.height) {
            var x = if (row % 2 == 0) 0f else cell
            while (x < size.width) {
                drawRect(b, Offset(x, y), Size(cell, cell))
                x += cell * 2
            }
            y += cell; row++
        }
    }
}

// ---------------------------------------------------------------- Карточка кота

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    cat: CatEntry,
    repo: CatRepository,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var draft by remember(cat.id) { mutableStateOf(cat.name) }
    var confirmDelete by remember { mutableStateOf(false) }
    val c = Color(cat.color)
    val date = remember(cat.createdAt) {
        SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("ru")).format(Date(cat.createdAt))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("#%03d".format(cat.number), fontWeight = FontWeight.Black) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                },
                actions = {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Удалить") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(0.85f).clip(RoundedCornerShape(32.dp))
                    .background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.4f)))),
            ) {
                AsyncImage(
                    model = repo.imageFile(cat),
                    contentDescription = cat.name,
                    contentScale = if (cat.cutout) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (cat.cutout) 20.dp else 0.dp),
                )
            }
            Spacer(Modifier.height(20.dp))

            if (editing) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 30) draft = it },
                    label = { Text("Имя кота") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onRename(draft); editing = false }),
                    trailingIcon = {
                        IconButton(onClick = { onRename(draft); editing = false }) { Icon(Icons.Default.Check, "Сохранить") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { draft = cat.name; editing = true },
                ) {
                    Text(cat.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.Edit, "Переименовать", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Пойман $date",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(24.dp))
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val ok = repo.exportToGallery(cat)
                        Toast.makeText(
                            context,
                            if (ok) "Сохранено в Галерею (Pictures/Котодекс)" else "Не удалось сохранить",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Text("Сохранить в галерею") }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Выпустить ${cat.name}?") },
            text = { Text("Кот будет удалён из коллекции.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
