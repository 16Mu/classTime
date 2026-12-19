package com.wind.ggbond.classtime.ui.screen.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.data.repository.AppearanceTarget
import com.wind.ggbond.classtime.data.repository.CourseCardStyleRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CourseCardStyleViewModelTest {
    @get:Rule val temporaryFolder = TemporaryFolder()
    private val dispatcher = StandardTestDispatcher()
    private val repository = mockk<CourseCardStyleRepository>()
    private val stored = MutableSharedFlow<TimetableCardStyles>(replay = 1)
    private val viewModels = mutableListOf<CourseCardStyleViewModel>()

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        every { repository.styles } returns stored
        coEvery { repository.save(any(), any()) } coAnswers {
            val mode = firstArg<CourseCardMode>()
            val style = secondArg<CourseCardStyle>()
            stored.emit(stored.replayCache.last().withStyle(mode, style))
        }
        coEvery { repository.saveAll(any()) } coAnswers {
            stored.emit(firstArg())
        }
        coEvery { repository.setCompactModeEnabled(any()) } returns Unit
        coEvery { repository.setDisplayModeAdaptive(any()) } returns Unit
    }

    @After
    fun cleanup() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun restoringGridBeforeInitialLoadPreservesStoredScroll() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.restoreDefaults(CourseCardMode.GRID)
        val initial = TimetableCardStyles.Default.copy(
            grid = TimetableCardStyles.Default.grid.copy(cornerRadiusDp = 22f),
            scroll = TimetableCardStyles.Default.scroll.copy(horizontalPaddingDp = 23f),
        )
        stored.emit(initial)
        runCurrent()

        assertTrue(viewModel.isLoaded.value)
        assertEquals(TimetableCardStyles.Default.grid, viewModel.styles.value.grid)
        assertEquals(initial.scroll, viewModel.styles.value.scroll)
        advanceUntilIdle()
        assertEquals(initial.copy(grid = TimetableCardStyles.Default.grid), stored.replayCache.last())
        coVerify(exactly = 1) { repository.save(CourseCardMode.GRID, TimetableCardStyles.Default.grid) }
        coVerify(exactly = 0) { repository.save(CourseCardMode.SCROLL, any()) }
    }

    @Test
    fun rapidSliderChangesFlushOnModeSwitchAndExitWithoutWaitingForCommit() = runTest(dispatcher) {
        val initial = TimetableCardStyles.Default.copy(
            scroll = TimetableCardStyles.Default.scroll.copy(cornerRadiusDp = 25f),
        )
        stored.emit(initial)
        val viewModel = createViewModel()
        runCurrent()

        repeat(24) { value ->
            viewModel.setStyle(CourseCardMode.GRID, initial.grid.copy(horizontalPaddingDp = value.toFloat()), save = false)
        }
        val grid = initial.grid.copy(horizontalPaddingDp = 23f)
        viewModel.flush(CourseCardMode.GRID)
        runCurrent()
        assertEquals(initial.copy(grid = grid), stored.replayCache.last())

        repeat(24) { value ->
            viewModel.setStyle(CourseCardMode.SCROLL, initial.scroll.copy(verticalPaddingDp = value.toFloat()), save = false)
        }
        val scroll = initial.scroll.copy(verticalPaddingDp = 23f)
        viewModel.flushAll()
        runCurrent()

        assertEquals(TimetableCardStyles(grid, scroll), stored.replayCache.last())
        coVerify(exactly = 1) { repository.save(CourseCardMode.GRID, grid) }
        coVerify(exactly = 1) { repository.save(CourseCardMode.SCROLL, scroll) }
        coVerify(exactly = 0) { repository.saveAll(any()) }
    }

    @Test
    fun editDuringFlushIsSavedBeforeTheFlushReturns() = runTest(dispatcher) {
        stored.emit(TimetableCardStyles.Default)
        val viewModel = createViewModel()
        runCurrent()
        val first = TimetableCardStyles.Default.grid.copy(cornerRadiusDp = 12f)
        val latest = first.copy(horizontalPaddingDp = 19f)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coEvery { repository.save(CourseCardMode.GRID, any()) } coAnswers {
            val snapshot = secondArg<CourseCardStyle>()
            if (snapshot == first) {
                started.complete(Unit)
                release.await()
            }
            stored.emit(stored.replayCache.last().copy(grid = snapshot))
        }

        viewModel.setStyle(CourseCardMode.GRID, first, save = false)
        val flushing = async { viewModel.flush(CourseCardMode.GRID) }
        runCurrent()
        assertTrue(started.isCompleted)
        viewModel.setStyle(CourseCardMode.GRID, latest, save = false)
        release.complete(Unit)
        flushing.await()
        runCurrent()

        assertEquals(latest, stored.replayCache.last().grid)
        assertEquals(latest, viewModel.styles.value.grid)
        coVerify(exactly = 1) { repository.save(CourseCardMode.GRID, latest) }
    }

    @Test
    fun restoringAllDefaultsCancelsBothTimersAndWaitsForTheActiveWrite() = runTest(dispatcher) {
        val initial = TimetableCardStyles.Default.copy(
            scroll = TimetableCardStyles.Default.scroll.copy(cornerRadiusDp = 24f),
        )
        stored.emit(initial)
        val viewModel = createViewModel()
        runCurrent()
        val first = initial.grid.copy(cornerRadiusDp = 12f)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var cancelled = false
        coEvery { repository.save(CourseCardMode.GRID, any()) } coAnswers {
            val snapshot = secondArg<CourseCardStyle>()
            if (snapshot == first) {
                started.complete(Unit)
                try {
                    release.await()
                } catch (error: CancellationException) {
                    cancelled = true
                    throw error
                }
            }
            stored.emit(stored.replayCache.last().copy(grid = snapshot))
        }

        viewModel.setStyle(CourseCardMode.GRID, first, save = true)
        runCurrent()
        advanceTimeBy(120)
        runCurrent()
        assertTrue(started.isCompleted)
        viewModel.setStyle(CourseCardMode.GRID, first.copy(horizontalPaddingDp = 18f), save = true)
        viewModel.setStyle(CourseCardMode.SCROLL, initial.scroll.copy(verticalPaddingDp = 20f), save = true)
        runCurrent()
        viewModel.restoreAllDefaults()
        val leaving = async { viewModel.flushAll() }
        runCurrent()

        assertFalse(cancelled)
        coVerify(exactly = 0) { repository.saveAll(any()) }
        release.complete(Unit)
        leaving.await()
        advanceUntilIdle()

        assertEquals(TimetableCardStyles.Default, stored.replayCache.last())
        assertEquals(TimetableCardStyles.Default, viewModel.styles.value)
        coVerify(exactly = 1) { repository.saveAll(TimetableCardStyles.Default) }
        coVerify(exactly = 0) { repository.save(CourseCardMode.SCROLL, initial.scroll.copy(verticalPaddingDp = 20f)) }
    }

    @Test
    fun restoringCurrentModeLeavesTheOtherModesPendingEditIntact() = runTest(dispatcher) {
        val initial = TimetableCardStyles.Default.copy(
            grid = TimetableCardStyles.Default.grid.copy(cornerRadiusDp = 12f),
            scroll = TimetableCardStyles.Default.scroll.copy(cornerRadiusDp = 25f),
        )
        stored.emit(initial)
        val viewModel = createViewModel()
        runCurrent()
        val scroll = initial.scroll.copy(verticalPaddingDp = 20f)
        viewModel.setStyle(CourseCardMode.SCROLL, scroll, save = false)
        viewModel.setStyle(CourseCardMode.GRID, initial.grid.copy(horizontalPaddingDp = 21f), save = true)
        viewModel.restoreDefaults(CourseCardMode.GRID)
        advanceUntilIdle()

        assertEquals(initial.copy(grid = TimetableCardStyles.Default.grid), stored.replayCache.last())
        assertEquals(scroll, viewModel.styles.value.scroll)
        coVerify(exactly = 0) { repository.save(CourseCardMode.SCROLL, any()) }
        viewModel.flush(CourseCardMode.SCROLL)
        runCurrent()
        assertEquals(scroll, stored.replayCache.last().scroll)
    }

    @Test
    fun restoreAllDefaultsPersistsBothModesWhenTheDataStoreFileIsReopened() = runTest(dispatcher) {
        val file = File(temporaryFolder.root, "reset-card-styles.preferences_pb")
        val firstJob = SupervisorJob(backgroundScope.coroutineContext[Job])
        val firstStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(dispatcher + firstJob),
            produceFile = { file },
        )
        val firstRepository = CourseCardStyleRepository.withDataStore(firstStore)
        val initial = TimetableCardStyles.Default.copy(
            grid = TimetableCardStyles.Default.grid.copy(horizontalPaddingDp = 17f),
            scroll = TimetableCardStyles.Default.scroll.copy(cornerRadiusDp = 25f),
        )
        firstRepository.save(CourseCardMode.GRID, initial.grid)
        firstRepository.save(CourseCardMode.SCROLL, initial.scroll)
        firstRepository.saveWidth(42, CourseCardWidth(.2f, .8f))
        val viewModel = createViewModel(firstRepository)
        viewModel.isLoaded.first { it }
        assertEquals(initial, viewModel.styles.value)
        viewModel.setStyle(CourseCardMode.GRID, initial.grid.copy(cornerRadiusDp = 22f), save = true)
        viewModel.setStyle(CourseCardMode.SCROLL, initial.scroll.copy(verticalPaddingDp = 21f), save = true)
        runCurrent()
        viewModel.restoreAllDefaults()
        firstRepository.styles.first { it == TimetableCardStyles.Default }
        advanceTimeBy(240)
        runCurrent()
        assertEquals(TimetableCardStyles.Default, firstRepository.styles.first())

        viewModel.viewModelScope.cancel()
        firstJob.cancelAndJoin()
        val reopenedJob = SupervisorJob(backgroundScope.coroutineContext[Job])
        val reopenedStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(dispatcher + reopenedJob),
            produceFile = { file },
        )
        val restored = CourseCardStyleRepository.withDataStore(reopenedStore)
        assertEquals(TimetableCardStyles.Default, restored.styles.first())
        assertEquals(mapOf(42L to CourseCardWidth(.2f, .8f)), restored.widths.first())
        reopenedJob.cancelAndJoin()
    }

    @Test
    fun `锁定提示准确识别课程聚焦与底层总览滚动模式`() {
        assertEquals(
            "当前处于课程聚焦（总览）模式，无法调整「侧边栏宽度」。点右侧按钮可立即关闭，或前往「我的 › 课表设置」调整",
            lockedSettingMessage(CourseCardMode.FOCUS, overview = true, "侧边栏宽度", SettingRequirement.NON_FOCUS_GRID),
        )
        assertEquals(
            LockedSettingAction.DISABLE_FOCUS,
            lockedSettingAction(CourseCardMode.FOCUS, overview = true, SettingRequirement.NON_FOCUS_GRID),
        )
        assertEquals(
            "当前处于课程聚焦（总览）模式，无法调整「格子高度」。点右侧按钮可立即关闭并切到滚动模式，或前往「我的 › 课表设置」调整",
            lockedSettingMessage(CourseCardMode.FOCUS, overview = true, "格子高度", SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            LockedSettingAction.DISABLE_FOCUS_AND_SWITCH_TO_SCROLL,
            lockedSettingAction(CourseCardMode.FOCUS, overview = true, SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            "当前处于课程聚焦（滚动）模式，无法调整「格子高度」。点右侧按钮可立即关闭，或前往「我的 › 课表设置」调整",
            lockedSettingMessage(CourseCardMode.FOCUS, overview = false, "格子高度", SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            LockedSettingAction.DISABLE_FOCUS,
            lockedSettingAction(CourseCardMode.FOCUS, overview = false, SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            "当前处于总览模式，无法调整「24 小时时间轴」。点右侧按钮可立即切到滚动模式，或前往「我的 › 课表设置」调整",
            lockedSettingMessage(CourseCardMode.GRID, overview = true, "24 小时时间轴", SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            LockedSettingAction.SWITCH_TO_SCROLL,
            lockedSettingAction(CourseCardMode.GRID, overview = true, SettingRequirement.SCROLLING_GRID_ONLY),
        )
        assertEquals(
            "当前已开启 24 小时时间轴，无法调整「自动适配高度」，请先关闭上方「24 小时时间轴」",
            lockedSettingMessage(CourseCardMode.GRID_SCROLL, overview = false, "自动适配高度", SettingRequirement.TIMELINE_OFF),
        )
        assertNull(lockedSettingAction(CourseCardMode.GRID_SCROLL, overview = false, SettingRequirement.TIMELINE_OFF))
        assertEquals(
            "当前已开启自动适配高度，无法调整「格子高度」，请先关闭上方「自动适配高度」",
            lockedSettingMessage(CourseCardMode.GRID_SCROLL, overview = false, "格子高度", SettingRequirement.AUTO_HEIGHT_OFF),
        )
        assertNull(lockedSettingAction(CourseCardMode.GRID_SCROLL, overview = false, SettingRequirement.AUTO_HEIGHT_OFF))
    }

    @Test
    fun `一键关闭聚焦或切换滚动模式会先落盘再更新目标模式`() = runTest(dispatcher) {
        val file = File(temporaryFolder.root, "unlock-modes.preferences_pb")
        val storeJob = SupervisorJob(backgroundScope.coroutineContext[Job])
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(dispatcher + storeJob),
            produceFile = { file },
        )
        store.edit {
            it[DataStoreManager.ClassTimeKeys.VIEW_MODE_KEY] = 0
            it[DataStoreManager.ClassTimeKeys.DISPLAY_MODE_KEY] = true
            it[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] = true
        }
        val realRepository = CourseCardStyleRepository.withDataStore(store)
        val viewModel = createViewModel(realRepository)
        viewModel.isLoaded.first { it }
        assertEquals(AppearanceTarget(CourseCardMode.FOCUS, overview = true), viewModel.target.first())

        val editedFocus = TimetableCardStyles.Default.focus.copy(hideDates = true)
        viewModel.setStyle(CourseCardMode.FOCUS, editedFocus, save = false)
        viewModel.disableFocusMode()
        advanceUntilIdle()
        assertEquals(AppearanceTarget(CourseCardMode.GRID, overview = true), viewModel.target.first())
        assertEquals(editedFocus, realRepository.styles.first().focus)

        viewModel.switchToScrollMode()
        advanceUntilIdle()
        assertEquals(AppearanceTarget(CourseCardMode.GRID_SCROLL, overview = false), viewModel.target.first())

        store.edit {
            it[DataStoreManager.ClassTimeKeys.DISPLAY_MODE_KEY] = true
            it[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] = true
        }
        assertEquals(AppearanceTarget(CourseCardMode.FOCUS, overview = true), viewModel.target.first())

        viewModel.disableFocusAndSwitchToScroll()
        advanceUntilIdle()
        assertEquals(AppearanceTarget(CourseCardMode.GRID_SCROLL, overview = false), viewModel.target.first())

        viewModel.viewModelScope.cancel()
        storeJob.cancelAndJoin()
    }

    private fun createViewModel(source: CourseCardStyleRepository = repository) =
        CourseCardStyleViewModel(source).also(viewModels::add)
}
