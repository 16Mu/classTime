package com.wind.ggbond.classtime.ui.viewmodel

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.repository.InitializationRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    private val initializationRepository: InitializationRepository,
    private val scheduleRepository: ScheduleRepository,
    private val settingsRepository: SettingsRepository,
    private val alarmReminderScheduler: IAlarmScheduler,
    private val application: Application
) : ViewModel() {
    
    companion object {
        private const val TAG = "MainVM"
    }
    
    // ==================== UI 状态定义 ====================
    
    sealed class UiState {
        object Loading : UiState()
        object Success : UiState()
        data class Error(val message: String, val throwable: Throwable? = null) : UiState()
        
        /**
         * 引导页状态（需要显示引导时）
         */
        data class OnboardingRequired(
            val disclaimerAccepted: Boolean?,
            val onboardingCompleted: Boolean?
        ) : UiState()
    }
    
    // ==================== 状态持有 ====================
    
    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()
    
    init {
        AppLogger.d(TAG, "MainViewModel 初始化")

        initializeApp()
    }
    
    // ==================== 初始化流程 ====================
    
    /**
     * 初始化默认数据和引导状态，随后刷新小组件并跟随当前课表重新调度提醒。
     */
    private fun initializeApp() {
        viewModelScope.launch {
            try {
                AppLogger.d(TAG, "开始应用初始化...")
                
                // 初始化数据
                initializationRepository.initializeDefaultData()
                AppLogger.d(TAG, "✅ 默认数据初始化完成")
                
                // 检查引导页状态并决定显示什么
                checkOnboardingStatus()
                
                // 后台刷新小组件和课程提醒
                launch {
                    WidgetRefreshHelper.refreshAllWidgets(application)
                    AppLogger.d(TAG, "✅ Widget 已刷新")
                    
                    scheduleRepository.getCurrentScheduleFlow().distinctUntilChanged().collect {
                        alarmReminderScheduler.rescheduleAllReminders()
                    }
                }
                
            } catch (e: Exception) {
                AppLogger.e(TAG, "初始化失败", e)
                _uiState.value = UiState.Error(
                    message = "初始化失败：${e.message ?: "未知错误"}",
                    throwable = e
                )
            }
        }
    }
    
    /**
     * 检查引导页状态
     * 决定是显示主界面还是引导页
     */
    private suspend fun checkOnboardingStatus() {
        try {
            // 使用 SettingsRepository 读取引导状态
            val disclaimerAccepted = settingsRepository.isDisclaimerAccepted()
            val onboardingCompleted = settingsRepository.isOnboardingCompleted()

            // 判断是否需要引导
            val needsOnboarding = !disclaimerAccepted || !onboardingCompleted

            if (needsOnboarding) {
                AppLogger.d(TAG, "需要显示引导页 (disclaimer=$disclaimerAccepted, onboarding=$onboardingCompleted)")
                _uiState.value = UiState.OnboardingRequired(disclaimerAccepted, onboardingCompleted)
            } else {
                AppLogger.d(TAG, "引导已完成，显示主界面")
                _uiState.value = UiState.Success
            }

        } catch (e: Exception) {
            AppLogger.e(TAG, "检查引导状态失败", e)
            _uiState.value = UiState.Error("检查引导状态失败，请重启应用")
        }
    }
    
    // ==================== 公开方法 ====================
    
    /**
     * 重试初始化（用于错误恢复）
     */
    private var isInitializing = false

    fun retry() {
        if (isInitializing) return
        AppLogger.d(TAG, "用户请求重试初始化")
        isInitializing = true
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            try {
                initializeApp()
            } finally {
                isInitializing = false
            }
        }
    }
    
    /**
     * 更新引导完成状态
     */
    fun markOnboardingComplete(disclaimerAccepted: Boolean = true) {
        viewModelScope.launch {
            try {
                // 使用 SettingsRepository 保存引导完成状态
                settingsRepository.setDisclaimerAccepted(disclaimerAccepted)
                settingsRepository.setOnboardingCompleted(true)
                AppLogger.d(TAG, "✅ 引导完成标记已保存")

                // 引导完成后切换到主界面
                _uiState.value = UiState.Success

            } catch (e: Exception) {
                AppLogger.e(TAG, "保存引导完成状态失败", e)
            }
        }
    }
}
