package com.wind.ggbond.classtime.ui.theme.glass

import android.animation.ValueAnimator
import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 当前生效的离散玻璃材质。
 *
 * 严格使用 [compositionLocalOf]（而非 staticCompositionLocalOf），仅订阅该值的组件在切换材质时局部重组。
 */
val LocalGlassMaterial = compositionLocalOf { GlassMaterial.NONE }

/**
 * 连续参数（强度滑块、开关）的稳定状态容器。
 *
 * 设计约束：仅在 ObserverModifierNode、DrawScope 或叶子数值文本中读取 [value]，
 * 使滑块拖动期间触发 0 次根级重组。
 */
@Stable
class GlassLiveParamsState(initial: GlassPreferences = GlassPreferences()) {
    var value: GlassPreferences by mutableStateOf(initial.normalized())
}

/**
 * 全局玻璃连续参数容器（稳定引用，滑块拖动期间自身不变化）。
 */
val LocalGlassLiveParams = compositionLocalOf { GlassLiveParamsState() }

/**
 * 跨屏幕共享的背景采集宿主（未挂载或关闭玻璃时为 null）。
 */
val LocalGlassBackdropHost = compositionLocalOf<GlassBackdropHost?> { null }

/**
 * 悬浮玻璃底栏底部预留安全间距。
 * 玻璃关闭或无底栏页面时为 `0.dp`，悬浮玻璃底栏显示时为 [FloatingGlassBottomBarClearance]。
 */
val LocalBottomBarClearance = compositionLocalOf<Dp> { 0.dp }

/**
 * 悬浮玻璃底栏确定性占位高度常量（64dp 胶囊 + 10dp 底部浮距 + 12dp 内容呼吸边距）。
 * 永不通过 onGloballyPositioned 反向测量，消除首帧跳动与二次布局。
 */
val FloatingGlassBottomBarClearance: Dp = 86.dp

/**
 * 根据当前运行设备的 Android 版本、动画开关与内存档位解析玻璃能力等级。
 */
@Composable
fun rememberGlassCapability(reduceOnLowPower: Boolean): GlassCapabilityLevel {
    val context = LocalContext.current
    val isLowRam = remember(context) {
        runCatching {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            activityManager?.isLowRamDevice == true
        }.getOrDefault(false)
    }
    val animatorsEnabled = runCatching {
        ValueAnimator.areAnimatorsEnabled()
    }.getOrElse {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }
    return remember(isLowRam, animatorsEnabled, reduceOnLowPower) {
        resolveGlassCapability(
            sdkInt = Build.VERSION.SDK_INT,
            animatorsEnabled = animatorsEnabled,
            isLowRam = isLowRam,
            reduceOnLowPower = reduceOnLowPower,
        )
    }
}
