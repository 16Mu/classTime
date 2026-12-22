package com.wind.ggbond.classtime.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import java.time.LocalTime

/** 仅在定时模式且界面可见时监听时间；返回前台时立即读取设备本地时间。 */
@Composable
internal fun appDarkTheme(preferences: ThemePreferences): Boolean {
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val time by produceState(LocalTime.now(), context, lifecycle, preferences.mode) {
        if (preferences.mode == ThemeMode.SCHEDULED) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                localTimeChanges(context).collect { value = it }
            }
        }
    }
    return preferences.isDark(systemDark, time)
}

internal fun localTimeChanges(context: Context) = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(LocalTime.now())
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_TIME_TICK)
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(LocalTime.now())
    awaitClose { context.unregisterReceiver(receiver) }
}
