package com.wind.ggbond.classtime

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wind.ggbond.classtime.data.repository.AppearanceRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.initializer.AppInitializer
import com.wind.ggbond.classtime.initializer.InitializationResult
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.components.MainContent
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferencesRepository
import com.wind.ggbond.classtime.util.StartupTracker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.wind.ggbond.classtime.util.AppLogger
import javax.inject.Inject

sealed class InitializationState {
    object Loading : InitializationState()
    object Success : InitializationState()
    data class Error(val message: String, val throwable: Throwable) : InitializationState()
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var appInitializer: AppInitializer

    @Inject
    lateinit var scheduleRepository: ScheduleRepository

    @Inject
    lateinit var backgroundThemeManager: BackgroundThemeManager

    @Inject
    lateinit var appearanceRepository: AppearanceRepository

    @Inject
    lateinit var glassPreferencesRepository: GlassPreferencesRepository

    @Inject
    lateinit var reminderScheduler: IAlarmScheduler

    private var initState by mutableStateOf<InitializationState>(InitializationState.Loading)
    private var initialAppearance by mutableStateOf(ThemePreferences())
    private var initialGlassPreferences by mutableStateOf(GlassPreferences())
    private var deepLinkIntent by mutableStateOf<Intent?>(null)
    private var lastNotificationCapability: Triple<Boolean, Boolean, Boolean>? = null

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            AppLogger.d("MainActivity", "通知权限已授予")
            lifecycleScope.launch {
                try {
                    reminderScheduler.rescheduleAllReminders()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("MainActivity", "恢复通知权限后重排课程通知失败", e)
                }
            }
        } else {
            AppLogger.w("MainActivity", "通知权限被拒绝")
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        deepLinkIntent = intent
    }

    override fun onResume() {
        super.onResume()
        val currentCapability = currentNotificationCapability()
        val previousCapability = lastNotificationCapability
        lastNotificationCapability = currentCapability
        if (previousCapability != null && previousCapability != currentCapability) {
            lifecycleScope.launch {
                try {
                    reminderScheduler.rescheduleAllReminders()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("MainActivity", "权限状态变化后重排课程通知失败", e)
                }
            }
        }
    }

    private fun currentNotificationCapability(): Triple<Boolean, Boolean, Boolean> {
        val enabled = CourseReminderNotifications.areNotificationsEnabled(this)
        val promote = CourseReminderNotifications.canPromote(this)
        val liveChannel = if (Build.VERSION.SDK_INT >= 36) {
            CourseReminderNotifications.hasLiveChannelPermission(this)
        } else {
            false
        }
        return Triple(enabled, promote, liveChannel)
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        StartupTracker.markActivityCreateStart()
        val splashScreen = installSplashScreen()
        
        super.onCreate(savedInstanceState)
        
        splashScreen.setKeepOnScreenCondition {
            initState is InitializationState.Loading
        }
        
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        
        requestNotificationPermission()
        
        lifecycleScope.launch {
            initState = performCriticalInitialization()

            if (initState is InitializationState.Success) {
                StartupTracker.markFirstFrameRendered()
                StartupTracker.report()
                appInitializer.refreshWidgets()
            }
        }
        
        setContent {
            val appearance by appearanceRepository.preferences.collectAsStateWithLifecycle(initialValue = null)
            MainContent(
                initState = initState,
                themePreferences = appearance ?: initialAppearance,
                backgroundThemeManager = backgroundThemeManager,
                intent = deepLinkIntent ?: intent,
                onRetry = {
                    initState = InitializationState.Loading
                    lifecycleScope.launch { initState = performCriticalInitialization() }
                },
                glassPreferencesRepository = glassPreferencesRepository,
                initialGlassPreferences = initialGlassPreferences,
            )
        }
    }
    
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    
    private suspend fun performCriticalInitialization(): InitializationState {
        return try {
            // 启动画面结束前读取外观与玻璃材质配置，避免首帧闪动。
            initialAppearance = appearanceRepository.preferences.first()
            initialGlassPreferences = glassPreferencesRepository.preferences.first()
            when (val result = appInitializer.initializeCritical()) {
                is InitializationResult.Success -> InitializationState.Success
                is InitializationResult.Timeout -> InitializationState.Error(
                    message = "初始化超时（10秒），请重试",
                    throwable = java.util.concurrent.TimeoutException("初始化操作在10秒内未完成")
                )
                is InitializationResult.Error -> InitializationState.Error(
                    message = "初始化失败：${result.message}",
                    throwable = result.throwable
                )
            }
        } catch (e: Exception) {
            InitializationState.Error(
                message = "初始化失败：${e.message ?: "未知错误"}",
                throwable = e
            )
        }
    }
    
}
