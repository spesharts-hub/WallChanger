@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.wallchanger

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Home : Screen
    data object Prefs : Screen
    data class Edit(val photo: Photo) : Screen
}

fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

fun intervalLabel(m: Int): String = when {
    m < 60 -> "$m мин"
    m == 1440 -> "24 часа"
    else -> "${m / 60} ч"
}

fun targetLabel(t: Int): String = when (t) {
    Target.HOME -> "Рабочий стол"
    Target.LOCK -> "Экран блокировки"
    else -> "Оба экрана"
}

@Composable
fun App(
    store: Store,
    photos: List<Photo>,
    onImport: (List<Uri>) -> Unit,
    onRefresh: () -> Unit
) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }

    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }

    when (val s = screen) {
        is Screen.Home -> HomeScreen(
            store = store,
            photos = photos,
            onImport = onImport,
            onEdit = { screen = Screen.Edit(it) },
            onSettings = { screen = Screen.Prefs },
            onRefresh = onRefresh
        )
        is Screen.Prefs -> SettingsScreen(store = store, onBack = { screen = Screen.Home })
        is Screen.Edit -> EditorScreen(
            photo = s.photo,
            store = store,
            onClose = { screen = Screen.Home },
            onChanged = onRefresh
        )
    }
}

@Composable
fun HomeScreen(
    store: Store,
    photos: List<Photo>,
    onImport: (List<Uri>) -> Unit,
    onEdit: (Photo) -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(store.enabled) }
    var showAdd by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Photo?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Системный выбор фото из галереи (спрашивает доступ только к выбранным фото)
    val pickGallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { onImport(it) }

    // Системный выбор файлов (приложение «Файлы»)
    val pickFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { onImport(it) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Смена обоев") },
                actions = {
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Настройки")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Добавить фото") }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(horizontal = 16.dp)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Автосмена обоев", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Каждые ${intervalLabel(store.intervalMin)} · " +
                                (if (store.random) "случайно" else "по порядку") +
                                " · ${targetLabel(store.target)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { on ->
                            if (on && photos.isEmpty()) {
                                toast(ctx, "Сначала добавьте фото")
                            } else {
                                enabled = on
                                store.enabled = on
                                if (on) Scheduler.enable(ctx, store.intervalMin) else Scheduler.disable(ctx)
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = {
                    scope.launch {
                        busy = true
                        val ok = withContext(Dispatchers.IO) { store.changeNext() }
                        busy = false
                        toast(ctx, if (ok) "Обои изменены" else "Добавьте фото")
                    }
                },
                enabled = photos.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Сменить сейчас") }

            Spacer(Modifier.height(12.dp))

            if (photos.isEmpty()) {
                Text(
                    "Пока нет фото. Нажмите «Добавить фото» — из галереи или из «Файлов».",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 24.dp)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(photos, key = { it.file.path }) { p ->
                        AsyncImage(
                            model = ImageRequest.Builder(ctx)
                                .data(p.file)
                                .memoryCacheKey("${p.file.path}:${p.modified}")
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selected = p }
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Добавить фото") },
            text = {
                Column {
                    TextButton(onClick = {
                        showAdd = false
                        pickGallery.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }) { Text("Из галереи") }
                    TextButton(onClick = {
                        showAdd = false
                        pickFiles.launch(arrayOf("image/*"))
                    }) { Text("Из файлов") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Отмена") } }
        )
    }

    selected?.let { p ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("Фото") },
            text = {
                Column {
                    TextButton(onClick = {
                        selected = null
                        onEdit(p)
                    }) { Text("Редактировать") }
                    TextButton(onClick = {
                        selected = null
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                WallpaperApplier.apply(ctx, p.file, store.target)
                            }
                            toast(ctx, if (ok) "Обои установлены" else "Не удалось установить обои")
                        }
                    }) { Text("Установить на обои сейчас") }
                    TextButton(onClick = {
                        selected = null
                        store.delete(p)
                        onRefresh()
                    }) { Text("Удалить") }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Закрыть") } }
        )
    }
}

@Composable
fun SettingsScreen(store: Store, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var interval by remember { mutableStateOf(store.intervalMin) }
    var random by remember { mutableStateOf(store.random) }
    var target by remember { mutableStateOf(store.target) }

    fun reschedule() {
        if (store.enabled) Scheduler.enable(ctx, store.intervalMin)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            SectionTitle("Интервал смены")
            listOf(15, 30, 60, 180, 360, 720, 1440).forEach { m ->
                OptionRow(intervalLabel(m), interval == m) {
                    interval = m
                    store.intervalMin = m
                    reschedule()
                }
            }
            Text(
                "Android не разрешает фоновые задачи чаще, чем раз в 15 минут. " +
                    "Время может немного сдвигаться — система экономит заряд.",
                style = MaterialTheme.typography.bodySmall
            )

            SectionTitle("Порядок")
            OptionRow("Случайно", random) { random = true; store.random = true }
            OptionRow("По порядку", !random) { random = false; store.random = false }

            SectionTitle("Куда ставить")
            listOf(Target.HOME, Target.LOCK, Target.BOTH).forEach { t ->
                OptionRow(targetLabel(t), target == t) {
                    target = t
                    store.target = t
                }
            }

            SectionTitle("Если смена не работает вовремя")
            OutlinedButton(
                onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    } catch (e: Exception) {
                        toast(ctx, "Откройте настройки батареи вручную")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Настройки батареи") }
            Text(
                "Найдите «Смена обоев» и выберите «Не ограничивать».",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 20.dp, bottom = 4.dp)
    )
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp))
    }
}
