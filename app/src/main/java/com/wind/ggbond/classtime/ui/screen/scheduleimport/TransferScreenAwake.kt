package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal fun Context.transferActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.transferActivity()
    else -> null
}

/** 仅当前传输页面可见时保持亮屏，退出或进入后台立即恢复原亮度。 */
@Composable
internal fun TransferScreenAwake(enabled: Boolean, brighten: Boolean = false) {
    val view = LocalView.current
    val window = LocalContext.current.transferActivity()?.window
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, window, lifecycle, enabled, brighten) {
        var active = false
        var previousKeepAwake = false
        var previousBrightness = -1f
        fun restore() {
            if (!active) return
            view.keepScreenOn = previousKeepAwake
            if (brighten && window != null) window.attributes = window.attributes.apply { screenBrightness = previousBrightness }
            active = false
        }
        fun refresh() {
            if (enabled && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                if (!active) {
                    previousKeepAwake = view.keepScreenOn
                    previousBrightness = window?.attributes?.screenBrightness ?: -1f
                    view.keepScreenOn = true
                    if (brighten && window != null) window.attributes = window.attributes.apply { screenBrightness = 1f }
                    active = true
                }
            } else restore()
        }
        val observer = LifecycleEventObserver { _, _ -> refresh() }
        lifecycle.addObserver(observer)
        refresh()
        onDispose { lifecycle.removeObserver(observer); restore() }
    }
}
