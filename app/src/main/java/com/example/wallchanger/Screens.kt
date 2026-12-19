package com.example.wallchanger

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter

private enum class Screen { Home, Editor }

@Composable
fun App(
    store: Store,
    photos: List<Photo>,
    onImport: (List<Uri>) -> Unit,
    onRefresh: () -> Unit
) {
    var screen by remember { mutableStateOf(Screen.Home) }
    var editing by remember { mutableStateOf<Photo?>(null) }
    var selected by remember { mutableStateOf(setOf<String>()) }

    BackHandler(enabled = screen != Screen.Home) {
        editing = null
        screen = Screen.Home
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris -> if (uris.isNotEmpty()) onImport(uris) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WcPalette.Bg)
            .background(WcPalette.AmbientBrush)
    ) {
        val currentPhoto = editing
        if (screen == Screen.Editor && currentPhoto != null) {
            EditorScreen(
                photo = currentPhoto,
                store = store,
                onClose = {
                    editing = null
                    screen = Screen.Home
                },
                onChanged = onRefresh
            )
        } else {
            HomeGlassScreen(
                store = store,
                photos = photos,
                selected = selected,
                onPick = { picker.launch("image/*") },
                onToggleSelect = { name ->
                    selected = if (name in selected) selected - name else selected + name
                },
                onClearSelect = { selected = emptySet() },
                onDeleteSelected = {
                    selected.forEach { name ->
                        photos.find { it.file.name == name }?.let { store.delete(it) }
                    }
                    selected = emptySet()
                    onRefresh()
                },
                onEdit = { p ->
                    editing = p
                    screen = Screen.Editor
                },
                onRefresh = onRefresh
            )
        }
    }
}

@Composable
private fun HomeGlassScreen(
    store: Store,
    photos: List<Photo>,
    selected: Set<String>,
    onPick: () -> Unit,
    onToggleSelect: (String) -> Unit,
    onClearSelect: () -> Unit,
    onDeleteSelected: () -> Unit,
    onEdit: (Photo) -> Unit,
    onRefresh: () -> Unit
) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(store.enabled) }
    var random by remember { mutableStateOf(store.random) }
    var target by remember { mutableStateOf(store.target) }
    var intervalText by remember { mutableStateOf(store.intervalMin.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("WallChanger", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = WcPalette.Text)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(WcPalette.AccentBrush)
                    .clickable(onClick = onPick)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(WcIcons.Add, null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text("Фото", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassCard(accent = enabled)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        if (enabled) "Автосмена активна" else "Автосмена выключена",
                        color = WcPalette.Text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Фото: ${photos.size} · Интервал: ${store.intervalMin} мин",
                        color = WcPalette.Muted,
                        fontSize = 13.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        store.enabled = it
                        onRefresh()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = WcPalette.Pink
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                GlassActionBtn("Следующие", WcIcons.Next, Modifier.weight(1f)) {
                    store.changeNext()
                    onRefresh()
                }
                GlassActionBtn("Система", WcIcons.Play, Modifier.weight(1f)) {
                    val intent = Intent(Intent.ACTION_SET_WALLPAPER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { ctx.startActivity(Intent.createChooser(intent, "Обои")) }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (selected.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassCard(radius = 14.dp, accent = true)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Выбрано: ${selected.size}", color = WcPalette.Pink, fontWeight = FontWeight.SemiBold)
                Row {
                    IconButton(onClick = onDeleteSelected) {
                        Icon(WcIcons.Trash, null, tint = WcPalette.Danger)
                    }
                    IconButton(onClick = onClearSelect) {
                        Icon(WcIcons.Close, null, tint = WcPalette.Muted)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(photos, key = { it.file.name }) { photo ->
                val isSel = photo.file.name in selected
                Box(
                    modifier = Modifier
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (selected.isNotEmpty()) onToggleSelect(photo.file.name) else onEdit(photo)
                        }
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(photo.file),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    if (isSel) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(WcPalette.Pink.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(WcIcons.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassCard(radius = 16.dp)
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = intervalText,
                    onValueChange = { v ->
                        intervalText = v
                        v.toIntOrNull()?.coerceAtLeast(1)?.let { store.intervalMin = it }
                    },
                    label = { Text("Мин") },
                    singleLine = true,
                    modifier = Modifier.width(96.dp)
                )
                FilterChip(
                    selected = random,
                    onClick = {
                        random = !random
                        store.random = random
                    },
                    label = { Text("Случайно") }
                )
                listOf<Pair<Int, String>>(Store.HOME to "Дом", Store.LOCK to "Экран", Store.BOTH to "Оба").forEach { (mode, title) ->
                    FilterChip(
                        selected = target == mode,
                        onClick = {
                            target = mode
                            store.target = mode
                        },
                        label = { Text(title) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassActionBtn(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(WcPalette.GlassStrong)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = WcPalette.Pink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, color = WcPalette.Text, fontWeight = FontWeight.Medium)
        }
    }
}
