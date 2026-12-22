package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavController
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.wind.ggbond.classtime.domain.transfer.TimetableQr
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
internal class ScheduleQrViewModel @Inject constructor(private val store: TimetableTransferStore) : ViewModel() {
    private val _frames = MutableStateFlow<Result<List<String>>?>(null)
    val frames = _frames.asStateFlow()

    init { load() }

    fun load() {
        _frames.value = null
        viewModelScope.launch {
            try {
                val schedule = store.read()
                _frames.value = Result.success(withContext(Dispatchers.Default) { TimetableQr.frames(schedule) })
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _frames.value = Result.failure(error)
            }
        }
    }
}

@Composable
internal fun ScheduleQrScreen(nav: NavController, vm: ScheduleQrViewModel = hiltViewModel()) {
    val result by vm.frames.collectAsStateWithLifecycle()
    val frames = result?.getOrNull()
    TransferScreenAwake(enabled = frames != null, brighten = true)
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("面对面互传") },
                navigationIcon = { TransferBack(nav::navigateUp) },
                actions = { TextButton(onClick = { nav.navigate(Screen.ScheduleQrScan.route) }) { Text("扫一扫") } },
            )
        },
    ) { padding ->
        if (frames != null) {
            ScheduleQrPlayer(frames, Modifier.padding(padding).navigationBarsPadding())
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (result == null) CircularProgressIndicator()
                else Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(result?.exceptionOrNull()?.message ?: "无法生成二维码")
                    OutlinedButton(onClick = vm::load) { Text("重试") }
                }
            }
        }
    }
}

private data class QrImage(val index: Int, val bitmap: ImageBitmap)

@Composable
internal fun ScheduleQrPlayer(frames: List<String>, modifier: Modifier = Modifier) {
    var index by rememberSaveable(frames) { mutableIntStateOf(0) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val image by produceState<QrImage?>(null, frames, index) {
        value = withContext(Dispatchers.Default) { QrImage(index, qrBitmap(frames[index])) }
    }
    // 每张图实际显示后再计时，生成二维码的耗时不会挤掉相机的识别窗口。
    LaunchedEffect(image, lifecycle) {
        val displayed = image ?: return@LaunchedEffect
        if (frames.size > 1 && lifecycle.isAtLeast(Lifecycle.State.RESUMED)) {
            withFrameNanos { }
            delay(250L)
            index = (displayed.index + 1) % frames.size
        }
    }
    TransferVisualLayout(modifier, visual = { visualModifier ->
        GlassPanelSurface(
            modifier = visualModifier,
            shape = RoundedCornerShape(24.dp),
            tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            borderWhenFlat = true,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (image == null) CircularProgressIndicator()
                Canvas(Modifier.fillMaxSize().testTag("transfer-qr").semantics { contentDescription = "课表二维码" }) {
                    image?.bitmap?.let { bitmap ->
                        val scale = (size.minDimension / bitmap.width).toInt().coerceAtLeast(1)
                        val side = bitmap.width * scale
                        drawImage(
                            bitmap,
                            dstOffset = IntOffset(((size.width - side) / 2).toInt(), ((size.height - side) / 2).toInt()),
                            dstSize = IntSize(side, side),
                            filterQuality = FilterQuality.None,
                        )
                    }
                }
            }
        }
    }) {
        Text("让对方打开「面对面扫一扫」", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (frames.size > 1) {
            Text("${(image?.index ?: 0) + 1} / ${frames.size}", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.testTag("transfer-frame-number"))
        }
    }
}

internal fun qrBitmap(text: String): ImageBitmap {
    val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 1, 1,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M))
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
