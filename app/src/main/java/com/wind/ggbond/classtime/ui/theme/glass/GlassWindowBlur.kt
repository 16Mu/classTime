package com.wind.ggbond.classtime.ui.theme.glass

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import java.util.function.Consumer

/**
 * 监听系统跨窗口实时模糊支持状态（Android 12+ `WindowManager.isCrossWindowBlurEnabled`）。
 *
 * 系统省电模式、开发者选项或 OEM 策略动态关闭跨窗口模糊时会自动响应并清理监听器。
 */
@Composable
fun rememberCrossWindowBlurSupported(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false

    val context = LocalContext.current
    val windowManager = remember(context) {
        runCatching { context.getSystemService(WindowManager::class.java) }.getOrNull()
    }
    var supported by remember(windowManager) {
        mutableStateOf(
            runCatching { windowManager?.isCrossWindowBlurEnabled == true }.getOrDefault(false),
        )
    }

    DisposableEffect(windowManager) {
        if (windowManager == null) {
            onDispose {}
        } else {
            val listener = Consumer<Boolean> { enabled ->
                supported = enabled
            }
            val registered = runCatching {
                windowManager.addCrossWindowBlurEnabledListener(listener)
                true
            }.getOrDefault(false)
            onDispose {
                if (registered) {
                    runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
                }
            }
        }
    }

    return supported
}

/**
 * 为 Android `Dialog` / `AlertDialog` / `ModalBottomSheet` 所属的独立窗口应用跨窗口背景模糊。
 *
 * 仅在 API 31+ 且系统允许跨窗口模糊时调用 `window.setBackgroundBlurRadius(px)`，
 * 在退出或关闭时恢复为 `0`。
 */
@Composable
fun ApplyGlassWindowBlur(
    enabled: Boolean,
    blurRadiusDp: Dp = 24.dp,
) {
    val view = LocalView.current
    val dialogWindow = (view.parent as? DialogWindowProvider)?.window
    val crossWindowBlurSupported = rememberCrossWindowBlurSupported()
    val blurRadiusPx = with(LocalDensity.current) {
        blurRadiusDp.roundToPx().coerceAtLeast(0)
    }

    DisposableEffect(dialogWindow, enabled, crossWindowBlurSupported, blurRadiusPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dialogWindow != null) {
            val targetRadius = if (enabled && crossWindowBlurSupported && blurRadiusPx > 0) {
                blurRadiusPx
            } else {
                0
            }
            runCatching { dialogWindow.setBackgroundBlurRadius(targetRadius) }
            onDispose {
                runCatching { dialogWindow.setBackgroundBlurRadius(0) }
            }
        } else {
            onDispose {}
        }
    }
}

/**
 * 根据玻璃材质与跨窗口模糊可用性计算弹窗容器底色：
 * - 当 `material == GlassMaterial.NONE` 或 `!applyToDialogs` 时，原样返回 [defaultColor]。
 * - 当跨窗口模糊不可用（API 26–30 或省电降级）时，自动抬高不透明度至 0.88–0.94 保证清晰可读。
 */
@Composable
fun glassDialogContainerColor(
    defaultColor: Color,
    applyToDialogs: Boolean,
    material: GlassMaterial,
    isDark: Boolean,
    crossWindowBlurSupported: Boolean,
): Color {
    if (material == GlassMaterial.NONE || !applyToDialogs) {
        return defaultColor
    }
    val alpha = if (crossWindowBlurSupported) {
        when (material) {
            GlassMaterial.FROSTED -> if (isDark) 0.76f else 0.78f
            GlassMaterial.MATTE -> if (isDark) 0.80f else 0.82f
            GlassMaterial.LIQUID -> if (isDark) 0.70f else 0.72f
            GlassMaterial.NONE -> defaultColor.alpha
        }
    } else {
        when (material) {
            GlassMaterial.FROSTED -> if (isDark) 0.90f else 0.92f
            GlassMaterial.MATTE -> if (isDark) 0.92f else 0.94f
            GlassMaterial.LIQUID -> if (isDark) 0.88f else 0.90f
            GlassMaterial.NONE -> defaultColor.alpha
        }
    }
    return defaultColor.copy(alpha = alpha)
}
