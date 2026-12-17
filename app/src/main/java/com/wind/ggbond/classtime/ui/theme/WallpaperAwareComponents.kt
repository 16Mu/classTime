package com.wind.ggbond.classtime.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun WallpaperAwareSurface(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    shape: Shape = RectangleShape,
    border: BorderStroke? = null,
    content: @Composable () -> Unit,
) {
    val wallpaper = LocalWallpaperEnabled.current
    Surface(modifier, shape, if (wallpaper) Color.Transparent else color, contentColor,
        if (wallpaper) 0.dp else tonalElevation, if (wallpaper) 0.dp else shadowElevation,
        if (wallpaper) null else border, content)
}

@Composable
fun Modifier.wallpaperAwareBackground(color: Color): Modifier =
    background(if (LocalWallpaperEnabled.current) Color.Transparent else color)
