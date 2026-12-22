package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.palette.graphics.Palette
import com.wind.ggbond.classtime.ui.components.ThemePalettePreview
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class SwatchPoint(val color: Int, val x: Float, val y: Float)

private data class WallpaperSample(
    val bitmap: Bitmap,
    val x: Float,
    val y: Float,
    val recommendations: List<SwatchPoint>,
)

@Composable
internal fun WallpaperColorDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val context = LocalContext.current
    val haptic = rememberAppHapticFeedback()
    val result by produceState<Result<WallpaperSample>?>(null, uri) {
        value = null
        value = try {
            val bitmap = com.wind.ggbond.classtime.util.WallpaperImageStore(context).read(uri, 840)
            withContext(Dispatchers.Default) { runCatching { analyzeWallpaper(bitmap) } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    val sample = result?.getOrNull()
    var position by remember(sample) { mutableStateOf(sample?.let { it.x to it.y } ?: (.5f to .5f)) }
    var pickedSwatchColor by remember(sample) { mutableStateOf<Int?>(null) }

    val color = pickedSwatchColor ?: sample?.bitmap?.let {
        it.getPixel(
            (position.first * (it.width - 1)).roundToInt(),
            (position.second * (it.height - 1)).roundToInt(),
        ) or (0xFF shl 24)
    }

    AppGlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth(0.93f)
            .heightIn(max = 700.dp),
        shape = RoundedCornerShape(24.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Colorize,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "壁纸取色",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "点按或拖动吸管，或直接选择推荐配色",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when {
                        result == null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                Text(
                                    text = "正在分析壁纸色彩…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        sample == null -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = result?.exceptionOrNull()?.message ?: "无法读取这张图片",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }

                        else -> {
                            val bitmap = sample.bitmap
                            val activeColor = color!!
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                val ratio = bitmap.width.toFloat() / bitmap.height
                                val maxImageHeight = 256.dp
                                val width = minOf(maxWidth, maxImageHeight * ratio)
                                val height = width / ratio
                                Box(
                                    modifier = Modifier
                                        .size(width, height)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                            RoundedCornerShape(18.dp),
                                        )
                                        .semantics { contentDescription = "吸色笔，点按或拖动选取主题色" }
                                        .pointerInput(sample) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown()
                                                haptic.tick()
                                                fun sampleAt(point: androidx.compose.ui.geometry.Offset) {
                                                    pickedSwatchColor = null
                                                    position = (point.x / size.width).coerceIn(0f, 1f) to
                                                        (point.y / size.height).coerceIn(0f, 1f)
                                                }
                                                sampleAt(down.position)
                                                down.consume()
                                                do {
                                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                    sampleAt(change.position)
                                                    change.consume()
                                                } while (change.pressed)
                                            }
                                        },
                                ) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.FillBounds,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .offset(
                                                x = width * position.first - 18.dp,
                                                y = height * position.second - 18.dp,
                                            )
                                            .size(36.dp)
                                            .shadow(6.dp, CircleShape)
                                            .background(Color(activeColor), CircleShape)
                                            .border(2.5.dp, Color.White, CircleShape)
                                            .padding(2.5.dp)
                                            .border(0.8.dp, Color.Black.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Colorize,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                            tint = contentColorForBackground(Color(activeColor)),
                                        )
                                    }
                                }
                            }

                            val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isGlass) {
                                    MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(activeColor))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                    )
                                    Text(
                                        text = "#%06X".format(activeColor and 0xFFFFFF),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.tick()
                                            pickedSwatchColor = null
                                            position = sample.x to sample.y
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.heightIn(min = 34.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("自动取色", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            if (sample.recommendations.size > 1) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = "推荐色",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        sample.recommendations.forEach { swatch ->
                                            val isSelected = activeColor == swatch.color
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(swatch.color))
                                                    .border(
                                                        width = if (isSelected) 2.5.dp else 1.dp,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = CircleShape,
                                                    )
                                                    .clickable {
                                                        haptic.tick()
                                                        pickedSwatchColor = swatch.color
                                                        position = swatch.x to swatch.y
                                                    },
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(15.dp),
                                                        tint = contentColorForBackground(Color(swatch.color)),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            ThemePalettePreview(activeColor)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            haptic.click()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text("取消")
                    }
                    Button(
                        onClick = { color?.let(onConfirm) },
                        enabled = color != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text("应用")
                    }
                }
        }
    }
}

private fun analyzeWallpaper(bitmap: Bitmap): WallpaperSample {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val primaryTarget = palette.vibrantSwatch?.rgb
        ?: palette.mutedSwatch?.rgb
        ?: palette.dominantSwatch?.rgb
        ?: bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)

    val initial = nearestPoint(bitmap, primaryTarget)
    val rawSwatches = listOfNotNull(
        palette.vibrantSwatch?.rgb,
        palette.lightVibrantSwatch?.rgb,
        palette.darkVibrantSwatch?.rgb,
        palette.mutedSwatch?.rgb,
        palette.dominantSwatch?.rgb,
    ).map { it or (0xFF shl 24) }

    val distinct = mutableListOf<Int>()
    for (candidate in rawSwatches) {
        if (distinct.none { colorDistanceSq(it, candidate) < 2500 }) {
            distinct += candidate
        }
        if (distinct.size >= 5) break
    }
    val recommendations = distinct.map { target ->
        val pt = nearestPoint(bitmap, target)
        SwatchPoint(color = target, x = pt.first, y = pt.second)
    }

    return WallpaperSample(
        bitmap = bitmap,
        x = initial.first,
        y = initial.second,
        recommendations = recommendations,
    )
}

private fun nearestPoint(bitmap: Bitmap, targetColor: Int): Pair<Float, Float> {
    var best = Double.POSITIVE_INFINITY
    var result = .5f to .5f
    for (row in 1..31) {
        for (column in 1..31) {
            val x = column / 32f
            val y = row / 32f
            val pixel = bitmap.getPixel(
                (x * (bitmap.width - 1)).roundToInt(),
                (y * (bitmap.height - 1)).roundToInt(),
            )
            val dist = colorDistanceSq(pixel, targetColor).toDouble() +
                100.0 * ((x - .5) * (x - .5) + (y - .5) * (y - .5))
            if (dist < best) {
                best = dist
                result = x to y
            }
        }
    }
    return result
}

private fun colorDistanceSq(a: Int, b: Int): Int {
    val dr = ((a shr 16) and 255) - ((b shr 16) and 255)
    val dg = ((a shr 8) and 255) - ((b shr 8) and 255)
    val db = (a and 255) - (b and 255)
    return dr * dr + dg * dg + db * db
}
