@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.catdex.app

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nick by remember { mutableStateOf(state.nickname) }
    var password by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Настройки") }) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            SectionTitle("Профиль")
            OutlinedTextField(
                value = nick,
                onValueChange = { if (it.length <= 24) nick = it },
                label = { Text("Ник в общей галерее") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    state.saveNickname(nick)
                    scope.launch { state.syncWithServer() }
                    Toast.makeText(context, "Сохранено", Toast.LENGTH_SHORT).show()
                },
                enabled = nick.trim() != state.nickname && nick.isNotBlank(),
            ) { Text("Сохранить") }
            Spacer(Modifier.height(8.dp))
            InfoLine("Баланс", "${state.points} ${pointsWord(state.points)}")
            InfoLine("Котов в коллекции", state.cats.size.toString())

            SectionTitle("Магазин рамок")
            Text(
                "Баллы начисляются за каждого настоящего кота, снятого камерой.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FRAMES.drop(1).forEach { f ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .border(4.dp, Color(f.color), RoundedCornerShape(6.dp))
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(f.title, modifier = Modifier.weight(1f))
                    if (f.id in state.ownedFrames) {
                        Text("Куплено", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        OutlinedButton(onClick = {
                            val ok = state.buyFrame(f)
                            Toast.makeText(
                                context,
                                if (ok) "Рамка «${f.title}» куплена" else "Недостаточно баллов",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }) { Text("${f.price} ${pointsWord(f.price)}") }
                    }
                }
            }

            SectionTitle("Администрирование")
            if (!state.isAdmin) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    if (Config.checkAdminPassword(password)) {
                        state.isAdmin = true
                        password = ""
                    } else {
                        Toast.makeText(context, "Неверный пароль", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Войти") }
            } else {
                AdminPanel(state)
            }

            Spacer(Modifier.height(32.dp))
            Text(
                "MatkizScanner 2.0",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AdminPanel(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var amount by remember { mutableStateOf("") }
    var perCat by remember { mutableStateOf(state.pointsPerCat.toString()) }
    var url by remember { mutableStateOf(state.serverUrl) }
    var key by remember { mutableStateOf(state.serverKey) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Text("Режим администратора включён", style = MaterialTheme.typography.titleSmall)

        SubTitle("Баллы")
        OutlinedTextField(
            value = amount,
            onValueChange = { v -> amount = v.filter { it.isDigit() }.take(6) },
            label = { Text("Количество") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { state.addPoints(amount.toIntOrNull() ?: 0); amount = "" }) { Text("Начислить") }
            OutlinedButton(onClick = { state.addPoints(-(amount.toIntOrNull() ?: 0)); amount = "" }) { Text("Списать") }
        }

        SubTitle("Правила")
        SwitchRow("Требовать кота на фото", state.requireCat) { state.updateRequireCat(it) }
        SwitchRow("Проверять, что кот настоящий (не экран и не картинка)", state.checkReal) { state.updateCheckReal(it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = perCat,
                onValueChange = { v -> perCat = v.filter { it.isDigit() }.take(4) },
                label = { Text("Баллов за кота") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = {
                state.updatePointsPerCat(perCat.toIntOrNull() ?: 10)
                Toast.makeText(context, "Сохранено", Toast.LENGTH_SHORT).show()
            }) { Text("ОК") }
        }

        SubTitle("Сервер общей галереи (Supabase)")
        OutlinedTextField(
            value = url, onValueChange = { url = it },
            label = { Text("Project URL") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = key, onValueChange = { key = it },
            label = { Text("Ключ (anon / publishable)") }, singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            state.saveServer(url, key)
            Toast.makeText(context, "Сервер сохранён", Toast.LENGTH_SHORT).show()
        }) { Text("Сохранить сервер") }
        Text(
            "Удалять чужие публикации можно в Галерее, пока включён этот режим.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )

        SubTitle("Последнее сканирование")
        if (state.lastLabels.isEmpty()) {
            Text("Нет данных", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            state.lastLabels.take(10).forEach { (label, conf) ->
                InfoLine(label, "${(conf * 100).toInt()}%")
            }
        }

        SubTitle("Данные")
        OutlinedButton(
            onClick = { confirmClear = true },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("Очистить коллекцию") }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = { state.isAdmin = false }) { Text("Выйти из режима администратора") }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистить коллекцию?") },
            text = { Text("Все коты будут удалены с этого телефона. Баллы останутся.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch { state.clearCollection() }
                }) { Text("Очистить") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun SubTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
