package com.example.wallchanger

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

object WcPalette {
    val Bg = Color(0xFF060508)
    val Glass = Color(0x9414101C)
    val GlassStrong = Color(0xD10E0B14)
    val Border = Color(0x1ADCB4FF)
    val BorderAccent = Color(0x38F472B6)
    val Text = Color(0xFFF5F0FF)
    val Muted = Color(0xFF9D92B3)
    val Violet = Color(0xFFA855F7)
    val Pink = Color(0xFFEC4899)
    val Danger = Color(0xFFFB7185)
    val AccentBrush = Brush.linearGradient(listOf(Violet, Pink))
    val AmbientBrush = Brush.radialGradient(listOf(Color(0x407E22CE), Color(0x26BE185D), Color.Transparent))
}

object WcIcons {
    val Add = Icons.Rounded.Add
    val Back = Icons.Rounded.ArrowBack
    val Check = Icons.Rounded.Check
    val Close = Icons.Rounded.Close
    val Trash = Icons.Rounded.Delete
    val Play = Icons.Rounded.PlayArrow
    val Next = Icons.Rounded.Refresh
}

private val WcDarkScheme = darkColorScheme(
    primary = Color(0xFFC084FC), onPrimary = Color.White,
    primaryContainer = Color(0xFF2A183D), onPrimaryContainer = Color(0xFFF5F0FF),
    secondary = Color(0xFFF472B6), onSecondary = Color.White,
    background = WcPalette.Bg, onBackground = WcPalette.Text,
    surface = WcPalette.Glass, onSurface = WcPalette.Text,
    surfaceVariant = WcPalette.GlassStrong, onSurfaceVariant = WcPalette.Muted,
    outline = WcPalette.Border, error = WcPalette.Danger, onError = Color.White
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val w = (view.context as? Activity)?.window ?: return@SideEffect
            val c = WcPalette.Bg.toArgb()
            w.statusBarColor = c
            w.navigationBarColor = c
            WindowCompat.getInsetsController(w, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    MaterialTheme(colorScheme = WcDarkScheme, content = content)
}

fun Modifier.glassCard(radius: Dp = 20.dp, accent: Boolean = false): Modifier = this
    .background(WcPalette.Glass, RoundedCornerShape(radius))
    .border(1.dp, if (accent) WcPalette.BorderAccent else WcPalette.Border, RoundedCornerShape(radius))
