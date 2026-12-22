package com.wind.ggbond.classtime.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.data.model.normalized
import com.wind.ggbond.classtime.data.repository.CourseCardStyleRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltViewModel
class CourseCardStyleViewModel @Inject constructor(
    private val repository: CourseCardStyleRepository,
) : ViewModel() {
    val target get() = repository.target
    private val _styles = MutableStateFlow(TimetableCardStyles.Default)
    val styles: StateFlow<TimetableCardStyles> = _styles.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private var revision = 0L
    private val pendingRevisions = mutableMapOf<CourseCardMode, Long>()
    // 这里只保留等待防抖的任务，已经开始的写入由 saveMutex 串行完成。
    private val saveJobs = mutableMapOf<CourseCardMode, Job>()
    private val saveMutex = Mutex()

    init {
        viewModelScope.launch {
            repository.styles.collect { stored ->
                _styles.update { current ->
                    CourseCardMode.values().fold(current) { merged, mode ->
                        if (mode in pendingRevisions) merged else merged.withStyle(mode, stored.forMode(mode))
                    }
                }
                _isLoaded.value = true
            }
        }
    }

    fun setStyle(mode: CourseCardMode, style: CourseCardStyle, save: Boolean) {
        val normalized = style.normalized(mode)
        _styles.update { it.withStyle(mode, normalized) }
        pendingRevisions[mode] = ++revision
        if (save) scheduleSave(mode)
    }

    fun restoreDefaults(mode: CourseCardMode) {
        setStyle(mode, CourseCardStyleDefaults.forMode(mode), save = true)
    }

    fun restoreAllDefaults() {
        CourseCardMode.values().forEach { mode ->
            saveJobs.remove(mode)?.cancel()
            setStyle(mode, CourseCardStyleDefaults.forMode(mode), save = false)
        }
        viewModelScope.launch {
            saveMutex.withLock {
                // 在获得写锁后取最新配置，保留重置之后发生的编辑。
                val revisions = pendingRevisions.toMap()
                repository.saveAll(_styles.value)
                markSaved(revisions)
            }
        }
    }

    fun scheduleSave(mode: CourseCardMode) {
        saveJobs.remove(mode)?.cancel()
        saveJobs[mode] = viewModelScope.launch {
            delay(120)
            saveJobs.remove(mode)
            persistPending(setOf(mode))
        }
    }

    suspend fun flush(mode: CourseCardMode) {
        saveJobs.remove(mode)?.cancel()
        persistPending(setOf(mode))
    }

    suspend fun flushAll() {
        val modes = CourseCardMode.values().toSet()
        modes.forEach { saveJobs.remove(it)?.cancel() }
        persistPending(modes)
    }

    fun disableFocusMode() {
        viewModelScope.launch {
            flushAll()
            repository.setCompactModeEnabled(false)
        }
    }

    fun switchToScrollMode() {
        viewModelScope.launch {
            flushAll()
            repository.setDisplayModeAdaptive(false)
        }
    }

    fun disableFocusAndSwitchToScroll() {
        viewModelScope.launch {
            flushAll()
            repository.setDisplayModeAdaptive(false)
            repository.setCompactModeEnabled(false)
        }
    }

    private suspend fun persistPending(modes: Set<CourseCardMode>) {
        saveMutex.withLock {
            while (true) {
                val revisions = pendingRevisions.filterKeys { it in modes }
                if (revisions.isEmpty()) return@withLock
                val snapshot = _styles.value
                if (revisions.size == CourseCardMode.values().size) {
                    repository.saveAll(snapshot)
                } else {
                    revisions.keys.forEach { mode -> repository.save(mode, snapshot.forMode(mode)) }
                }
                markSaved(revisions)
            }
        }
    }

    private fun markSaved(revisions: Map<CourseCardMode, Long>) {
        revisions.forEach { (mode, savedRevision) ->
            // 旧写入完成时不能清掉保存期间产生的新编辑。
            if (pendingRevisions[mode] == savedRevision) pendingRevisions.remove(mode)
        }
    }
}
