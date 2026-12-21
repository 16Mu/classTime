package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled

@Composable
internal fun shouldApplyOverlayGlass(): Boolean {
    val material = LocalGlassMaterial.current
    if (material == GlassMaterial.NONE) return false
    val liveParams = LocalGlassLiveParams.current
    val applyToDialogs by remember(liveParams) {
        derivedStateOf { liveParams.value.applyToDialogs }
    }
    return applyToDialogs
}

@Composable
internal fun overlayScrimColor(isDark: Boolean): Color =
    if (isDark) Color.Black.copy(alpha = 0.44f) else Color.Black.copy(alpha = 0.28f)

@Composable
internal fun unifiedFlatDialogColor(
    defaultColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
): Color {
    val isDark = LocalAppDarkTheme.current
    val isWallpaper = LocalWallpaperEnabled.current
    return if (isWallpaper) {
        if (isDark) {
            lerp(defaultColor, Color.White, 0.04f).copy(alpha = 0.90f)
        } else {
            defaultColor.copy(alpha = 0.92f)
        }
    } else {
        defaultColor
    }
}

@Composable
internal fun unifiedFlatDialogBorder(): BorderStroke? {
    val isDark = LocalAppDarkTheme.current
    val isWallpaper = LocalWallpaperEnabled.current
    val colors = MaterialTheme.colorScheme
    return if (isDark || isWallpaper) {
        BorderStroke(
            width = 0.75.dp,
            color = if (isDark) {
                Color.White.copy(alpha = if (isWallpaper) 0.16f else 0.12f)
            } else {
                colors.outlineVariant.copy(alpha = 0.45f)
            },
        )
    } else {
        null
    }
}

/**
 * 应用内同 Window 真玻璃通用弹窗容器（替代 Compose 原生 `Dialog`）：
 * - 在 [GlassAppShell] 内注册至 `[Z=3] GlassOverlayHost`，直接采样主窗口完整场景
 *   （`useOverlayBackdrop = true`），API 31+ 下 100% 呈现毛玻璃柔焦、磨砂颗粒与液态 AGSL 折射，
 *   精确裁剪圆角且不依赖系统 `isCrossWindowBlurEnabled`；
 * - 强制挂载 `Modifier.semantics { dialog() }`，保持系统无障碍与 Compose UI 测试 `isDialog()` 100% 兼容；
 * - 若位于 [GlassAppShell] 之外（如独立 Activity/引导页/预览），自动优雅降级为原生 `Dialog`。
 */
@Composable
fun AppGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    properties: DialogProperties = DialogProperties(),
    wrapInGlassSurface: Boolean = true,
    content: @Composable () -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    val applyGlass = shouldApplyOverlayGlass()
    val isDark = LocalAppDarkTheme.current

    if (controller == null) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = properties,
        ) {
            val flatBorder = unifiedFlatDialogBorder()
            if (wrapInGlassSurface) {
                Surface(
                    modifier = modifier,
                    shape = shape,
                    color = unifiedFlatDialogColor(containerColor),
                    border = flatBorder,
                    tonalElevation = 0.dp,
                ) {
                    content()
                }
            } else {
                Box(modifier = modifier) { content() }
            }
        }
        return
    }

    val scrim = overlayScrimColor(isDark)
    val flatColor = unifiedFlatDialogColor(containerColor)
    val flatBorder = unifiedFlatDialogBorder()
    val widthConstraint = if (properties.usePlatformDefaultWidth) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .widthIn(min = 280.dp, max = 520.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    }

    GlassOverlayEntryHost(
        dismissOnBackPress = properties.dismissOnBackPress,
        dismissOnClickOutside = properties.dismissOnClickOutside,
        scrimColor = scrim,
        onDismissRequest = onDismissRequest,
    ) {
        val enteredState = remember { MutableTransitionState(false).apply { targetState = true } }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visibleState = enteredState,
                enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(170)),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.96f, animationSpec = tween(110)),
            ) {
                val clickInterceptor = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                val panelModifier = widthConstraint
                    .then(modifier)
                    .semantics { dialog() }
                    .then(clickInterceptor)

                if (wrapInGlassSurface) {
                    if (applyGlass) {
                        Box(
                            modifier = panelModifier.glassChromeSurface(
                                role = GlassSurfaceRole.DIALOG_PANEL,
                                shape = shape,
                                useOverlayBackdrop = true,
                                symmetricLens = true,
                                drawRim = true,
                            ),
                        ) {
                            CompositionLocalProvider(
                                LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                            ) {
                                content()
                            }
                        }
                    } else {
                        Surface(
                            modifier = panelModifier,
                            shape = shape,
                            color = flatColor,
                            border = flatBorder,
                            tonalElevation = 0.dp,
                            shadowElevation = 6.dp,
                        ) {
                            content()
                        }
                    }
                } else {
                    Box(modifier = panelModifier) {
                        content()
                    }
                }
            }
        }
    }
}

/**
 * 与 Material3 `AlertDialog` 1:1 参数对齐的应用内同 Window 真玻璃警告弹窗，便于全仓 37+ 处 `AlertDialog` 平滑迁移。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppGlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    iconContentColor: Color = MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    properties: DialogProperties = DialogProperties(),
) {
    val controller = LocalGlassOverlayController.current
    if (controller == null) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = unifiedFlatDialogColor(containerColor),
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = 0.dp,
            properties = properties,
        )
        return
    }

    AppGlassDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = shape,
        containerColor = containerColor,
        properties = properties,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        ) {
            if (icon != null) {
                CompositionLocalProvider(LocalContentColor provides iconContentColor) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        icon()
                    }
                }
            }
            if (title != null) {
                CompositionLocalProvider(
                    LocalContentColor provides titleContentColor,
                    LocalTextStyle provides MaterialTheme.typography.headlineSmall,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = if (text != null) 16.dp else 20.dp),
                        contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart,
                    ) {
                        title()
                    }
                }
            }
            if (text != null) {
                CompositionLocalProvider(
                    LocalContentColor provides textContentColor,
                    LocalTextStyle provides MaterialTheme.typography.bodyMedium,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(weight = 1f, fill = false)
                            .padding(bottom = 20.dp),
                    ) {
                        text()
                    }
                }
            }
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (dismissButton != null) {
                        dismissButton()
                    }
                    confirmButton()
                }
            }
        }
    }
}

/**
 * 同 Window 真玻璃日期选择弹窗（替代 Material3 原生 `DatePickerDialog`）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppGlassDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    content: @Composable () -> Unit,
) {
    val controller = LocalGlassOverlayController.current
    if (controller == null) {
        DatePickerDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            shape = shape,
            modifier = modifier,
        ) {
            content()
        }
        return
    }

    AppGlassDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier
            .widthIn(max = 380.dp)
            .heightIn(max = 580.dp),
        shape = shape,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
            ) {
                content()
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(PaddingValues(horizontal = 16.dp)),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissButton != null) {
                    dismissButton()
                }
                confirmButton()
            }
        }
    }
}
