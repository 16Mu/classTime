package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.shiguang.SchoolAdapter
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncRunCoordinator
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangNavigationUrls
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding
import com.wind.ggbond.classtime.service.shiguang.ShiguangPromptAnswer
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangWarehouse
import com.wind.ggbond.classtime.service.shiguang.WarehouseSchool
import com.wind.ggbond.classtime.service.shiguang.status
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
internal class ShiguangImportViewModel @Inject constructor(
    private val warehouse: ShiguangWarehouse,
    private val store: TimetableTransferStore,
    private val sessions: ShiguangSessionStore,
    private val preferences: ShiguangAutoSyncPreferences,
    private val scheduler: ShiguangAutoSyncScheduler,
    private val runCoordinator: ShiguangAutoSyncRunCoordinator
) : ViewModel() {
    data class Selection(val school: WarehouseSchool, val adapter: SchoolAdapter, val catalog: ShiguangWarehouse.Catalog,
        val binding: ShiguangSessionBinding? = null)
    val catalog = warehouse.catalog
    private val _status = MutableStateFlow("")
    val status = _status.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _selection = MutableStateFlow<Selection?>(null)
    val selection = _selection.asStateFlow()
    private val _script = MutableStateFlow<String?>(null)
    val script = _script.asStateFlow()
    private val _preview = MutableStateFlow<TimetableTransfer?>(null)
    val preview = _preview.asStateFlow()
    private val _saveError = MutableStateFlow<String?>(null)
    val saveError = _saveError.asStateFlow()
    private val _target = MutableStateFlow<TimetableTransferStore.ImportTarget?>(null)
    val target = _target.asStateFlow()
    private var sourcePageUrl: String? = null
    private var sourcePromptAnswers = emptyList<ShiguangPromptAnswer>()

    init { work { warehouse.load() } }

    fun update() = work {
        val result = warehouse.checkForUpdate()
        _status.value = if (result.changed) "适配库已更新 · ${result.catalog.source}" else "适配库已是当前版本"
    }

    fun select(school: WarehouseSchool, adapter: SchoolAdapter) = work {
        val current = catalog.value ?: return@work
        _status.value = ""
        sourcePageUrl = null
        sourcePromptAnswers = emptyList()
        val binding = try {
            sessions.load()?.takeIf { it.schoolId == school.id && it.adapterId == adapter.id }
                ?.copy(loginUrl = adapter.loginUrl)
        }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { _status.value = "旧绑定无法读取，请完成登录后重新绑定"; null }
        _script.value = null
        _selection.value = Selection(school, adapter, current, binding)
        _script.value = warehouse.script(current, adapter)
    }

    fun prepare() = work {
        val selected = selection.value ?: return@work
        _script.value = warehouse.script(selected.catalog, selected.adapter)
    }

    fun clearScript() { _script.value = null }
    fun message(text: String) { _status.value = text }
    fun rememberAnswers(answers: List<ShiguangPromptAnswer>) { sourcePromptAnswers = answers }
    fun back() { _selection.value = null; _preview.value = null; sourcePageUrl = null; clearScript(); _status.value = "" }
    fun showPreview(result: TimetableTransfer, pageUrl: String) = work {
        _saveError.value = null
        sourcePageUrl = pageUrl
        _target.value = store.target()
        _preview.value = result
    }
    fun dismissPreview() { if (!_busy.value) _preview.value = null }

    fun syncBoundSchedule(result: TimetableTransfer, pageUrl: String) = work {
        val binding = selection.value?.binding ?: return@work
        // 与周期同步共用同一把运行锁，避免周期任务用旧抓取结果覆盖手动同步的落库结果
        val changes = runCoordinator.mutex.withLock {
            val applied = store.applyAutoSync(binding.scheduleId, result, binding.sourceCourseIds)
            val cleanedPageUrl = ShiguangNavigationUrls.cleanPageUrl(pageUrl)
            sessions.update(binding) {
                it.copy(loginUrl = binding.loginUrl, pageUrl = cleanedPageUrl, sourceCourseIds = applied.sourceCourseIds,
                    promptAnswers = sourcePromptAnswers)
            }
            applied
        }
        val wasPaused = preferences.current().requiresUserAction
        preferences.recordSync(changes.status(), requiresUserAction = false)
        if (wasPaused) scheduler.refresh()
        back()
        _status.value = changes.status()
    }

    fun save(options: TimetableTransferStore.ImportOptions) = work {
        val draft = _preview.value ?: return@work
        try {
            _saveError.value = null
            val selected = selection.value ?: error("学校绑定信息已丢失，请重新选择学校")
            val pageUrl = sourcePageUrl?.takeIf(String::isNotBlank)
                ?.let(ShiguangNavigationUrls::cleanPageUrl)
                ?: error("无法确认教务页面地址，请重新读取课表")
            val target = _target.value ?: error("请重新读取课表后选择导入位置")
            val summary = runCoordinator.mutex.withLock {
                val saved = store.saveAcademic(draft, options, target)
                val action = if (!options.createSchedule && target.hasCourses) "已覆盖「${target.schedule?.name}」" else "已导入"
                val summary = "$action，共 ${saved.count} 条课程"
                try {
                    val credentials = if (selected.binding == null) null else sessions.load()?.takeIf {
                        it.schoolId == selected.school.id && it.adapterId == selected.adapter.id
                    }?.credentials
                    sessions.save(ShiguangSessionBinding(
                        schoolId = selected.school.id,
                        schoolName = selected.school.name,
                        adapterId = selected.adapter.id,
                        adapterName = selected.adapter.name,
                        scriptPath = selected.adapter.scriptPath,
                        loginUrl = selected.adapter.loginUrl,
                        pageUrl = pageUrl,
                        scheduleId = saved.scheduleId,
                        sourceCourseIds = saved.sourceCourseIds,
                        promptAnswers = sourcePromptAnswers,
                        credentials = credentials
                    ))
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    back()
                    _status.value = "$summary，但无法保存教务绑定，请重新绑定"
                    return@work
                }
                summary
            }
            if (preferences.current().requiresUserAction) {
                try {
                    preferences.recordSync("已重新登录，自动同步已恢复", requiresUserAction = false)
                    scheduler.refresh()
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    back()
                    _status.value = "${summary}，但自动同步未能恢复：${e.message ?: "请稍后重试"}"
                    return@work
                }
            }
            back()
            _status.value = "$summary，已绑定${selected.school.name}"
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { _saveError.value = e.message ?: "无法保存课程" }
    }

    private fun work(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _status.value = e.message ?: "教务适配操作失败" }
            finally { _busy.value = false }
        }
    }
}
