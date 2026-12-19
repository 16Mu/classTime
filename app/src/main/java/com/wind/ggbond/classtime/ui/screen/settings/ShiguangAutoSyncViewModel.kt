package com.wind.ggbond.classtime.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangLoginCredentials
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
internal class ShiguangAutoSyncViewModel @Inject constructor(
    private val preferences: ShiguangAutoSyncPreferences,
    private val sessions: ShiguangSessionStore,
    private val scheduler: ShiguangAutoSyncScheduler
) : ViewModel() {
    val settings = preferences.settings
    val binding = sessions.binding
    private val _loading = MutableStateFlow(true)
    val loading = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                if (sessions.load() == null && preferences.disableIfStillUnbound(sessions)) {
                    scheduler.refresh()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _error.value = "无法确认本地教务同步状态，请稍后重试"
            } finally {
                _loading.value = false
            }
        }
    }

    fun setEnabled(enabled: Boolean) = viewModelScope.launch {
        if (enabled && binding.value == null) return@launch
        runCatching {
            preferences.setEnabled(enabled)
            scheduler.refresh()
            if (enabled) {
                preferences.recordSync("正在同步…")
                scheduler.syncNow()
            }
        }.onFailure { _error.value = it.message ?: "无法保存自动同步设置" }
    }

    fun setInterval(hours: Int) = viewModelScope.launch {
        runCatching {
            preferences.setIntervalHours(hours)
            scheduler.refresh()
        }.onFailure { _error.value = it.message ?: "无法保存同步间隔" }
    }

    fun setNotifyChanges(enabled: Boolean) = viewModelScope.launch {
        runCatching { preferences.setNotifyChanges(enabled) }
            .onFailure { _error.value = it.message ?: "无法保存通知设置" }
    }

    fun syncNow() = viewModelScope.launch {
        runCatching {
            preferences.recordSync("正在同步…")
            scheduler.syncNow()
        }.onFailure { _error.value = it.message ?: "无法启动同步" }
    }

    fun unbind() = viewModelScope.launch {
        runCatching {
            val previous = binding.value ?: sessions.load()
            preferences.setEnabled(false)
            scheduler.cancelAll()
            sessions.clear()
            previous?.let { runCatching { sessions.clearWebSession(it) } }
            preferences.recordSync("已解除绑定", requiresUserAction = false)
        }.onFailure { _error.value = it.message ?: "解除绑定失败" }
    }

    fun clearError() { _error.value = null }

    fun saveCredentials(username: String, password: String, onSaved: () -> Unit = {}) = viewModelScope.launch {
        val binding = binding.value ?: return@launch
        runCatching {
            require(username.isNotBlank() && password.isNotEmpty()) { "请填写账号和密码" }
            sessions.update(binding) { it.copy(credentials = ShiguangLoginCredentials(username.trim(), password)) }
        }.onSuccess { onSaved() }.onFailure { _error.value = it.message ?: "无法加密保存登录信息" }
    }

    fun clearCredentials(onCleared: () -> Unit = {}) = viewModelScope.launch {
        val binding = binding.value ?: return@launch
        runCatching { sessions.update(binding) { it.copy(credentials = null) } }
            .onSuccess { onCleared() }
            .onFailure { _error.value = it.message ?: "无法清除登录信息" }
    }

    fun notificationPermissionDenied() { _error.value = "未授予通知权限，课程变化通知未开启" }

}
