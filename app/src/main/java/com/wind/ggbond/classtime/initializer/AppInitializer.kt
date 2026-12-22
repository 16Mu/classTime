package com.wind.ggbond.classtime.initializer

import android.content.Context
import com.wind.ggbond.classtime.data.repository.InitializationRepository
import com.wind.ggbond.classtime.util.StartupTracker
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import com.wind.ggbond.classtime.util.AppLogger
import javax.inject.Singleton

@Singleton
class AppInitializer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val initializationRepository: InitializationRepository
) {

    companion object {
        private const val TAG = "AppInitializer"
        private const val INITIALIZATION_TIMEOUT_MS = 10_000L
    }

    suspend fun initializeCritical(): InitializationResult {
        return try {
            StartupTracker.markCriticalInitStart()
            AppLogger.d(TAG, "开始关键初始化...")

            val result = kotlinx.coroutines.withTimeoutOrNull(INITIALIZATION_TIMEOUT_MS) {
                step1InitializeDefaultData()
                step2PreloadCoreData()
                InitializationResult.Success
            } ?: InitializationResult.Timeout

            StartupTracker.markCriticalInitEnd()
            AppLogger.d(TAG, "关键初始化完成: $result")
            result

        } catch (e: Exception) {
            StartupTracker.markCriticalInitEnd()
            AppLogger.e(TAG, "关键初始化失败", e)
            InitializationResult.Error(e.message ?: "未知错误", e)
        }
    }

    private suspend fun step1InitializeDefaultData() {
        StartupTracker.markStep("step1_start")
        initializationRepository.initializeDefaultData()
        AppLogger.d(TAG, "✅ 默认数据初始化完成")
    }

    private suspend fun step2PreloadCoreData() {
        StartupTracker.markStep("step2_start")
        initializationRepository.preloadCoreData()
        AppLogger.d(TAG, "✅ 核心数据预加载完成")
    }

    fun refreshWidgets() {
        WidgetRefreshHelper.refreshAllWidgets(context)
        AppLogger.d(TAG, "✅ 小组件数据已刷新")
    }
}

sealed class InitializationResult {
    object Success : InitializationResult()
    object Timeout : InitializationResult()
    data class Error(val message: String, val throwable: Throwable) : InitializationResult()
}
