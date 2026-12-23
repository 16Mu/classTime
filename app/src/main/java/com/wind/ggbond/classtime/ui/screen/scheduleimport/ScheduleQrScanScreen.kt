package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.google.zxing.BarcodeFormat
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.BarcodeView
import com.journeyapps.barcodescanner.CameraPreview
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import com.journeyapps.barcodescanner.camera.CameraSettings
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

@Composable
internal fun ScheduleQrScanScreen(nav: NavController, vm: TransferImportViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val preview by vm.preview.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val progress by vm.qrProgress.collectAsStateWithLifecycle()
    val paused by vm.qrPaused.collectAsStateWithLifecycle()
    val imported by vm.importedCount.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var needsSettings by rememberSaveable { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var cameraSession by remember { mutableIntStateOf(0) }
    var cameraReady by remember { mutableStateOf(false) }
    var torch by rememberSaveable { mutableStateOf(false) }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val hasFlash = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        granted = allowed
        needsSettings = !allowed && context.transferActivity()?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        } == true
    }
    LaunchedEffect(Unit) {
        if (hasCamera && !granted && !requested) {
            requested = true
            permission.launch(Manifest.permission.CAMERA)
        }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = context.hasCameraPermission()
                if (granted) needsSettings = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val scanning = granted && !paused && preview == null && imported == null && cameraError == null
    TransferScreenAwake(enabled = scanning)
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("面对面扫一扫") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        },
    ) { padding ->
        if (hasCamera && granted && imported == null && cameraError == null) {
            TransferVisualLayout(Modifier.padding(padding).navigationBarsPadding(), visual = { visualModifier ->
                Box(visualModifier.clip(RoundedCornerShape(24.dp)).background(Color.Black).testTag("transfer-camera")) {
                    key(cameraSession) {
                        ContinuousQrCamera(scanning, torch, vm::receiveQr,
                            onReady = { cameraReady = it },
                            onError = { cameraError = "相机无法打开，请检查是否被其他应用占用" }, modifier = Modifier.fillMaxSize())
                    }
                    ScanCorners(Modifier.fillMaxSize())
                    if (scanning && !cameraReady) CircularProgressIndicator(color = Color.White,
                        modifier = Modifier.align(Alignment.Center).testTag("transfer-camera-loading"))
                    if (hasFlash && scanning && cameraReady) IconToggleButton(checked = torch, onCheckedChange = { torch = it },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).background(Color.Black.copy(alpha = .6f), CircleShape)) {
                        Icon(if (torch) Icons.Outlined.FlashlightOff else Icons.Outlined.FlashlightOn,
                            contentDescription = if (torch) "关闭补光灯" else "打开补光灯", tint = Color.White)
                    }
                }
            }) {
                Text(when {
                    paused -> "接收已暂停"
                    preview != null -> "接收完成"
                    !cameraReady -> "正在打开相机"
                    progress.total > 0 -> "已接收 ${progress.received} / ${progress.total}"
                    else -> "将对方的二维码放入框内"
                }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (progress.total > 0) LinearProgressIndicator(
                    progress = { progress.received.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth().testTag("transfer-receive-progress"))
                if (message != null && preview == null) Text(message!!, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                if (progress.total > 0 || message != null || paused) {
                    OutlinedButton(onClick = vm::resetQr, enabled = !busy) { Text("重新扫描") }
                }
            }
        } else Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            when {
                imported != null -> {
                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(64.dp))
                    Text(if (imported == 0) "课表已合并，没有新增课程" else "已导入 $imported 条课程", style = MaterialTheme.typography.titleLarge)
                    Button(onClick = { nav.navigateUp() }) { Text("完成") }
                    TextButton(onClick = vm::resetQr) { Text("继续接收") }
                }
                !hasCamera -> Text("此设备没有可用相机，请从 JSON 文件导入课表")
                !granted -> {
                    Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("允许使用相机后即可接收课表", style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = {
                        if (needsSettings) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        else { requested = true; permission.launch(Manifest.permission.CAMERA) }
                    }) { Text(if (needsSettings) "前往设置" else "允许使用相机") }
                }
                cameraError != null -> {
                    Text(cameraError!!, textAlign = TextAlign.Center)
                    Button(onClick = { cameraError = null; cameraSession++ }) { Text("重试相机") }
                }
            }
        }
    }
    preview?.let { draft ->
        TransferPreviewDialog(
            timetable = draft.timetable,
            initialNewSchedule = draft.newSchedule,
            busy = busy,
            onDismiss = vm::pauseQr,
            onSave = vm::save,
            message = message,
            currentSchedule = draft.current,
        )
    }
}

private fun android.content.Context.hasCameraPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun ContinuousQrCamera(
    enabled: Boolean, torch: Boolean, onFrame: (String) -> Unit, onReady: (Boolean) -> Unit, onError: () -> Unit, modifier: Modifier
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val frameCallback by rememberUpdatedState(onFrame)
    val errorCallback by rememberUpdatedState(onError)
    val readyCallback by rememberUpdatedState(onReady)
    val camera = remember(context) {
        BarcodeView(context).apply {
            setUseTextureView(true)
            decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
            cameraSettings = CameraSettings().apply { isContinuousFocusEnabled = true }
            marginFraction = .12
            addStateListener(object : CameraPreview.StateListener {
                override fun previewSized() = Unit
                override fun previewStarted() { readyCallback(true) }
                override fun previewStopped() { readyCallback(false) }
                override fun cameraClosed() = Unit
                override fun cameraError(error: Exception) { errorCallback() }
            })
        }
    }
    AndroidView(factory = { camera }, modifier = modifier, update = { it.setTorch(torch && enabled) })
    DisposableEffect(camera, lifecycle, enabled) {
        camera.decodeContinuous(object : BarcodeCallback {
            override fun barcodeResult(result: BarcodeResult) { if (enabled) frameCallback(result.text) }
            override fun possibleResultPoints(points: List<ResultPoint>) = Unit
        })
        fun refresh() {
            if (enabled && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                try { camera.resume() } catch (_: RuntimeException) { errorCallback() }
            } else camera.pause()
        }
        val observer = LifecycleEventObserver { _, _ -> refresh() }
        lifecycle.addObserver(observer)
        refresh()
        onDispose {
            lifecycle.removeObserver(observer)
            camera.stopDecoding()
            camera.pause()
        }
    }
}

@Composable
private fun ScanCorners(modifier: Modifier) {
    Canvas(modifier) {
        val inset = size.minDimension * .12f
        val length = 24.dp.toPx()
        val stroke = 3.dp.toPx()
        listOf(Offset(inset, inset) to Offset(1f, 1f),
            Offset(size.width - inset, inset) to Offset(-1f, 1f),
            Offset(inset, size.height - inset) to Offset(1f, -1f),
            Offset(size.width - inset, size.height - inset) to Offset(-1f, -1f)).forEach { (point, direction) ->
            drawLine(Color.White, point, point + Offset(direction.x * length, 0f), stroke)
            drawLine(Color.White, point, point + Offset(0f, direction.y * length), stroke)
        }
    }
}
