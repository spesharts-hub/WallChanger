@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.wallchanger

import android.widget.Toast

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    photo: Photo,
    store: Store,
    onClose: () -> Unit,
    onChanged: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dm = ctx.resources.displayMetrics
    val sw = dm.widthPixels
    val sh = dm.heightPixels
    val ratio = sw.toFloat() / sh

    var base by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var st by remember { mutableStateOf(EditState()) }
    var busy by remember { mutableStateOf(false) }

    // Уменьшенная копия для быстрого предпросмотра
    LaunchedEffect(photo) {
        base = withContext(Dispatchers.Default) { Images.decode(photo.file, 1400) }
    }

    // Пересчитываем предпросмотр при каждом изменении
    LaunchedEffect(base, st) {
        val b = base ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) {
            Editor.render(b, st, 540, (540f / ratio).roundToInt())
        }
    }

    fun save(asCopy: Boolean) {
        scope.launch {
            busy = true
            val saved = withContext(Dispatchers.Default) {
                val full = Images.decode(photo.file, (max(sw, sh) * 1.5f).toInt())
                if (full == null) {
                    false
                } else {
                    val out = Editor.render(full, st, sw, sh)
                    store.saveEdited(photo, out, asCopy)
                    true
                }
            }
            busy = false
            if (saved) {
                onChanged()
                toast(ctx, if (asCopy) "Сохранено как копия" else "Сохранено")
                onClose()
            } else {
                toast(ctx, "Не удалось сохранить")
            }
        }
    }

    fun applyNow() {
        scope.launch {
            busy = true
            val ok = withContext(Dispatchers.Default) {
                val full = Images.decode(photo.file, (max(sw, sh) * 1.5f).toInt())
                if (full == null) {
                    false
                } else {
                    WallpaperApplier.applyBitmap(ctx, Editor.render(full, st, sw, sh), store.target)
                }
            }
            busy = false
            toast(ctx, if (ok) "Обои установлены" else "Не удалось установить обои")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Редактор") },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    TextButton(onClick = { st = EditState() }, enabled = !busy) { Text("Сбросить") }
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
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            // Предпросмотр точно в пропорциях экрана телефона
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val p = preview
                if (p != null) {
                    Image(
                        bitmap = p.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(width = (380 * ratio).dp, height = 380.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Box(Modifier.size(width = (380 * ratio).dp, height = 380.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            Text("Фильтр", style = MaterialTheme.typography.labelLarge)
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PRESETS.forEachIndexed { i, name ->
                    FilterChip(
                        selected = st.preset == i,
                        onClick = { st = st.copy(preset = i) },
                        label = { Text(name) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { st = st.copy(rotation = (st.rotation + 270) % 360) }) { Text("⟲ 90°") }
                OutlinedButton(onClick = { st = st.copy(rotation = (st.rotation + 90) % 360) }) { Text("⟳ 90°") }
                OutlinedButton(onClick = { st = st.copy(flipH = !st.flipH) }) { Text("Отразить") }
            }

            LabeledSlider("Яркость", st.brightness, -100f..100f) { st = st.copy(brightness = it) }
            LabeledSlider("Контраст", st.contrast, 0.5f..1.5f) { st = st.copy(contrast = it) }
            LabeledSlider("Насыщенность", st.saturation, 0f..2f) { st = st.copy(saturation = it) }
            LabeledSlider("Масштаб", st.zoom, 1f..3f) { st = st.copy(zoom = it) }
            LabeledSlider("Сдвиг по горизонтали", st.panX, 0f..1f) { st = st.copy(panX = it) }
            LabeledSlider("Сдвиг по вертикали", st.panY, 0f..1f) { st = st.copy(panY = it) }

            Spacer(Modifier.height(12.dp))

            Button(
                onClick = { applyNow() },
                enabled = !busy && base != null,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Установить на обои") }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { save(asCopy = true) },
                    enabled = !busy && base != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Как копию") }
                OutlinedButton(
                    onClick = { save(asCopy = false) },
                    enabled = !busy && base != null,
                    modifier = Modifier.weight(1f)
                ) { Text("Заменить") }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

private fun toast(ctx: android.content.Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}
