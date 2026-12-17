package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.outlined.Colorize
import androidx.palette.graphics.Palette
import com.wind.ggbond.classtime.ui.components.ThemePalettePreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class WallpaperSample(val bitmap: Bitmap, val x: Float, val y: Float)

@Composable
internal fun WallpaperColorDialog(uri: Uri, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val context = LocalContext.current
    val result by produceState<Result<WallpaperSample>?>(null, uri) {
        value = null
        value = try {
            val bitmap = com.wind.ggbond.classtime.util.WallpaperImageStore(context).read(uri, 840)
            withContext(Dispatchers.Default) { runCatching { initialPoint(bitmap) } }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { Result.failure(e) }
    }
    val sample = result?.getOrNull()
    var position by remember(sample) { mutableStateOf(sample?.let { it.x to it.y } ?: (.5f to .5f)) }
    val color = sample?.bitmap?.let {
        it.getPixel((position.first * (it.width - 1)).roundToInt(), (position.second * (it.height - 1)).roundToInt()) or (0xFF shl 24)
    }
    AlertDialog(onDismissRequest = onDismiss, icon = { Icon(androidx.compose.material.icons.Icons.Outlined.Colorize, null) }, title = { Text("壁纸取色") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                sample == null -> Text(result?.exceptionOrNull()?.message ?: "无法读取这张图片")
                else -> {
                    val bitmap = sample.bitmap
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val ratio = bitmap.width.toFloat() / bitmap.height
                        val width = minOf(maxWidth, 224.dp * ratio)
                        val height = width / ratio
                        Box(Modifier.size(width, height).semantics { contentDescription = "吸色笔，点按或拖动选取主题色" }
                            .pointerInput(sample) {
                                awaitEachGesture {
                                    val down = awaitFirstDown()
                                    fun sampleAt(point: androidx.compose.ui.geometry.Offset) {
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
                            }) {
                            Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                            Box(Modifier.offset(width * position.first - 16.dp, height * position.second - 16.dp)
                                .size(32.dp).background(Color(color!!), CircleShape).border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center) {
                                Icon(androidx.compose.material.icons.Icons.Outlined.Colorize, null, Modifier.size(19.dp),
                                    tint = com.wind.ggbond.classtime.ui.theme.contentColorForBackground(Color(color)))
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(24.dp).background(Color(color!!), CircleShape))
                        Text("#%06X".format(color and 0xFFFFFF), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { position = sample.x to sample.y }) { Text("自动取色") }
                    }
                    ThemePalettePreview(color!!)
                }
            }
        }
    }, confirmButton = { Button(onClick = { color?.let(onConfirm) }, enabled = color != null) { Text("应用") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

private fun initialPoint(bitmap: Bitmap): WallpaperSample {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val color = palette.vibrantSwatch?.rgb ?: palette.mutedSwatch?.rgb ?: palette.dominantSwatch?.rgb
        ?: bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
    var best = Double.POSITIVE_INFINITY
    var result = WallpaperSample(bitmap, .5f, .5f)
    for (row in 1..31) for (column in 1..31) {
        val x = column / 32f
        val y = row / 32f
        val pixel = bitmap.getPixel((x * (bitmap.width - 1)).roundToInt(), (y * (bitmap.height - 1)).roundToInt())
        fun delta(shift: Int) = ((pixel shr shift) and 255) - ((color shr shift) and 255)
        val score = delta(16) * delta(16) + delta(8) * delta(8) + delta(0) * delta(0) +
            100 * ((x - .5) * (x - .5) + (y - .5) * (y - .5))
        if (score < best) { best = score; result = WallpaperSample(bitmap, x, y) }
    }
    return result
}
