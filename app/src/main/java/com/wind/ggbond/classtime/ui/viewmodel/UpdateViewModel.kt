package com.wind.ggbond.classtime.ui.viewmodel

import android.app.Application
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.service.ApkDownloadManager
import com.wind.ggbond.classtime.util.AnnouncementAction
import com.wind.ggbond.classtime.util.AnnouncementChecker
import com.wind.ggbond.classtime.util.AnnouncementFilter
import com.wind.ggbond.classtime.util.AnnouncementInfo
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.UpdateChecker
import com.wind.ggbond.classtime.util.VersionInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val updateChecker: UpdateChecker,
    private val announcementChecker: AnnouncementChecker,
    private val application: Application
) : ViewModel() {

    companion object {
        private const val TAG = "UpdateViewModel"
        const val DEFAULT_RELEASES_URL = "https://gitee.com/ggbondpy/classTime/releases"

        /** 内置下载失败时的浏览器兜底地址（默认失败使用方案2：打开发布页）。 */
        internal fun resolveFallbackReleaseUrl(downloadUrl: String, explicitReleasePageUrl: String? = null): String {
            if (!explicitReleasePageUrl.isNullOrBlank()) return explicitReleasePageUrl.trim()
            val marker = "/releases/download/"
            val index = downloadUrl.indexOf(marker)
            if (index >= 0) {
                val tag = downloadUrl.substring(index + marker.length).substringBefore("/").trim()
                if (tag.isNotEmpty()) return "https://gitee.com/ggbondpy/classTime/releases/tag/$tag"
            }
            if (downloadUrl.contains("gitee.com/ggbondpy/classTime/releases")) return downloadUrl
            return DEFAULT_RELEASES_URL
        }
    }

    sealed class UpdateState {
        object Idle : UpdateState()
        object Checking : UpdateState()
        data class UpdateAvailable(val versionInfo: VersionInfo) : UpdateState()
        object NoUpdate : UpdateState()
        data class Error(val message: String) : UpdateState()
    }

    sealed class DownloadState {
        object Idle : DownloadState()
        data class Downloading(val progress: Int) : DownloadState()
        data class Success(val file: File) : DownloadState()
        data class Error(val message: String) : DownloadState()
    }

    sealed class UpdateUiEvent {
        data class OpenUrl(val url: String) : UpdateUiEvent()
        data class NavigateRoute(val route: String) : UpdateUiEvent()
        data class ShowMessage(val message: String) : UpdateUiEvent()
    }

    /** 手动「检查更新」专用状态流，启动后绝不因自动检查进入 UpdateAvailable。 */
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private val _currentVersion = MutableStateFlow("")
    val currentVersion: StateFlow<String> = _currentVersion.asStateFlow()

    private val _currentVersionCode = MutableStateFlow(0)
    val currentVersionCode: StateFlow<Int> = _currentVersionCode.asStateFlow()

    /** 启动自动提醒：每次冷启动最多只展示一条。 */
    private val _activeReminder = MutableStateFlow<AnnouncementInfo?>(null)
    val activeReminder: StateFlow<AnnouncementInfo?> = _activeReminder.asStateFlow()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    private val _events = MutableSharedFlow<UpdateUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UpdateUiEvent> = _events.asSharedFlow()

    private val startupReminderAttempted = AtomicBoolean(false)
    private var pendingFallbackReleaseUrl: String? = null

    init {
        _currentVersion.value = updateChecker.getCurrentVersion(application)
        _currentVersionCode.value = updateChecker.getCurrentVersionCode(application)
        ApkDownloadManager.resetState()
        observeDownloadStateInternal()
    }

    /** 手动点击「检查更新」时调用：只有这里会把检测结果展示为 UpdateDialog。 */
    fun checkUpdate(force: Boolean = false) {
        if (_updateState.value is UpdateState.Checking) return
        // 手动检查优先，避免与启动自动提醒叠窗
        _activeReminder.value = null

        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            updateChecker.checkUpdate(application).fold(
                onSuccess = { versionInfo ->
                    saveLastCheckTime(System.currentTimeMillis())
                    if (versionInfo.needUpdate(_currentVersion.value, _currentVersionCode.value)) {
                        _updateState.value = UpdateState.UpdateAvailable(versionInfo)
                    } else {
                        _updateState.value = UpdateState.NoUpdate
                    }
                },
                onFailure = { e ->
                    _updateState.value = UpdateState.Error(e.message ?: "检查更新失败，请检查网络后重试")
                }
            )
        }
    }

    /**
     * 启动后的自动提醒检查（每次冷启动只执行一次）：
     * - 只用于挑选多格式提醒，绝不弹出 UpdateDialog（新软件默认无自动更新弹窗）；
     * - 当前没有更高版本时，requireNewVersion 默认的消息一律不显示；
     * - 已按公告 id 关闭过或仍在冷却期内的不再自动弹；最多只取优先级最高的 1 条。
     */
    fun checkStartupReminders() {
        if (!startupReminderAttempted.compareAndSet(false, true)) return
        viewModelScope.launch {
            val latestInfo = updateChecker.checkUpdate(application).getOrNull()
            val hasNewVersion = latestInfo?.needUpdate(_currentVersion.value, _currentVersionCode.value) ?: false

            val list = announcementChecker.fetchAnnouncements(application).getOrElse { emptyList() }
            if (list.isEmpty()) return@launch

            val closedTimes = readClosedTimes()
            val selected = AnnouncementFilter.selectForAutoShow(
                candidates = list,
                hasNewVersion = hasNewVersion,
                closedTimes = closedTimes,
                nowMillis = System.currentTimeMillis()
            ) ?: return@launch

            if (_activeReminder.value == null &&
                _updateState.value !is UpdateState.UpdateAvailable &&
                _updateState.value !is UpdateState.Checking
            ) {
                _activeReminder.value = selected
            }
        }
    }

    /** 关闭当前自动提醒：记录该公告 id 的关闭时间，不自动接着弹下一条。 */
    fun dismissActiveReminder() {
        val current = _activeReminder.value
        _activeReminder.value = null
        if (current == null) return
        viewModelScope.launch {
            val updated = readClosedTimes().toMutableMap()
            updated[current.id] = System.currentTimeMillis()
            saveClosedTimes(updated)
        }
    }

    /** 多格式提醒按钮统一分发。 */
    fun performReminderAction(announcement: AnnouncementInfo, action: AnnouncementAction) {
        when (action.action) {
            AnnouncementAction.ACTION_DISMISS -> dismissActiveReminder()

            AnnouncementAction.ACTION_OPEN_PAGE -> {
                val route = action.url.trim()
                if (route.isNotEmpty()) {
                    _events.tryEmit(UpdateUiEvent.NavigateRoute(route))
                    dismissActiveReminder()
                } else {
                    _events.tryEmit(UpdateUiEvent.ShowMessage("未配置跳转页面"))
                }
            }

            AnnouncementAction.ACTION_OPEN_URL -> {
                val target = action.url.ifBlank { announcement.url }
                    .ifBlank { announcement.version?.effectiveReleasePageUrl().orEmpty() }
                if (target.isNotBlank()) {
                    _events.tryEmit(UpdateUiEvent.OpenUrl(target))
                } else {
                    _events.tryEmit(UpdateUiEvent.ShowMessage("未配置链接地址"))
                }
            }

            AnnouncementAction.ACTION_DOWNLOAD_APK -> {
                val apkUrl = action.url.ifBlank { announcement.version?.apkUrl.orEmpty() }
                val releasePage = announcement.version?.effectiveReleasePageUrl()
                    ?: announcement.url.takeIf { it.contains("/releases") }
                if (apkUrl.isBlank()) {
                    _events.tryEmit(UpdateUiEvent.ShowMessage("未配置 APK 直链，已为你打开发布页"))
                    _events.tryEmit(UpdateUiEvent.OpenUrl(resolveFallbackReleaseUrl("", releasePage)))
                } else {
                    val sha = announcement.version?.sha256?.takeIf { it.isNotBlank() }
                    startDownload(apkUrl, sha, releasePage)
                }
            }

            else -> {
                val target = action.url.ifBlank { announcement.url }
                if (target.isNotBlank()) _events.tryEmit(UpdateUiEvent.OpenUrl(target))
            }
        }
    }

    /** 默认走应用内下载（进度 + SHA-256 + 签名校验），失败时自动改用浏览器打开发布页。 */
    fun startDownload(url: String, sha256: String? = null, releasePageUrl: String? = null) {
        if (_downloadState.value is DownloadState.Downloading) {
            _events.tryEmit(UpdateUiEvent.ShowMessage("正在下载更新，请稍候"))
            return
        }
        pendingFallbackReleaseUrl = resolveFallbackReleaseUrl(url, releasePageUrl)
        ApkDownloadManager.downloadApk(application, url, sha256)
    }

    fun downloadApk(url: String, sha256: String? = null) {
        startDownload(url, sha256, null)
    }

    fun installApk(file: File) {
        try {
            ApkDownloadManager.installApk(application, file)
        } catch (e: Exception) {
            val fallback = pendingFallbackReleaseUrl ?: DEFAULT_RELEASES_URL
            pendingFallbackReleaseUrl = null
            resetDownloadState()
            _events.tryEmit(UpdateUiEvent.ShowMessage(e.message ?: "安装校验失败，已切换浏览器下载"))
            _events.tryEmit(UpdateUiEvent.OpenUrl(fallback))
        }
    }

    private fun observeDownloadStateInternal() {
        viewModelScope.launch {
            ApkDownloadManager.downloadState.asFlow().collect { state ->
                when (state) {
                    is ApkDownloadManager.DownloadState.Idle -> {
                        _downloadState.value = DownloadState.Idle
                    }
                    is ApkDownloadManager.DownloadState.Downloading -> {
                        _downloadState.value = DownloadState.Downloading(state.progress)
                    }
                    is ApkDownloadManager.DownloadState.Success -> {
                        _downloadState.value = DownloadState.Success(state.file)
                    }
                    is ApkDownloadManager.DownloadState.Error -> {
                        val fallback = pendingFallbackReleaseUrl
                        pendingFallbackReleaseUrl = null
                        if (fallback != null && state.message != "下载已取消") {
                            resetDownloadState()
                            _events.tryEmit(UpdateUiEvent.OpenUrl(fallback))
                            _events.tryEmit(UpdateUiEvent.ShowMessage("应用内下载失败，已切换浏览器下载"))
                        } else {
                            _downloadState.value = DownloadState.Error(state.message)
                            if (state.message == "下载已取消") resetDownloadState()
                        }
                    }
                }
            }
        }
    }

    fun resetDownloadState() {
        pendingFallbackReleaseUrl = null
        _downloadState.value = DownloadState.Idle
        ApkDownloadManager.resetState()
    }

    fun dismissUpdate() {
        _updateState.value = UpdateState.Idle
    }

    fun resetUpdateState() {
        _updateState.value = UpdateState.Idle
    }

    fun resetState() {
        _updateState.value = UpdateState.Idle
    }

    private suspend fun readClosedTimes(): Map<String, Long> {
        return try {
            val dataStore = DataStoreManager.getSettingsDataStore(application)
            val raw = dataStore.data
                .map { it[DataStoreManager.SettingsKeys.ANNOUNCEMENT_CLOSED_TIMES_KEY] ?: "" }
                .first()
            AnnouncementFilter.parseClosedTimes(raw)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private suspend fun saveClosedTimes(map: Map<String, Long>) {
        try {
            val dataStore = DataStoreManager.getSettingsDataStore(application)
            dataStore.edit { prefs ->
                prefs[DataStoreManager.SettingsKeys.ANNOUNCEMENT_CLOSED_TIMES_KEY] =
                    AnnouncementFilter.serializeClosedTimes(map)
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "保存公告提醒频控记录失败: ${e.message}")
        }
    }

    private suspend fun saveLastCheckTime(time: Long) {
        try {
            val dataStore = DataStoreManager.getSettingsDataStore(application)
            dataStore.edit { prefs ->
                prefs[DataStoreManager.SettingsKeys.LAST_UPDATE_CHECK_TIME_KEY] = time
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "保存检查时间失败: ${e.message}")
        }
    }
}
