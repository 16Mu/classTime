package com.wind.ggbond.classtime.bugfix

import android.app.Application
import com.wind.ggbond.classtime.data.repository.InitializationRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coJustRun
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DisplaySettingsPersistenceTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private lateinit var initializationRepository: InitializationRepository
    private lateinit var scheduleRepository: ScheduleRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var alarmScheduler: IAlarmScheduler
    private lateinit var application: Application
    private lateinit var courseRepository: com.wind.ggbond.classtime.data.repository.CourseRepository
    private lateinit var exportService: com.wind.ggbond.classtime.service.contract.IDataExporter
    private lateinit var classTimeRepository: com.wind.ggbond.classtime.data.repository.ClassTimeRepository
    private lateinit var shiguangSessions: com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
    private lateinit var shiguangScheduler: com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
    private lateinit var shiguangPreferences: com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)

        // Mock dependencies
        initializationRepository = mockk(relaxed = true)
        scheduleRepository = mockk(relaxed = true)
        settingsRepository = mockk(relaxed = true)
        alarmScheduler = mockk(relaxed = true)
        application = mockk(relaxed = true)
        courseRepository = mockk(relaxed = true)
        exportService = mockk(relaxed = true)
        classTimeRepository = mockk(relaxed = true)
        shiguangSessions = mockk(relaxed = true)
        shiguangScheduler = mockk(relaxed = true)
        shiguangPreferences = mockk(relaxed = true)

        // Setup default mock behaviors
        coEvery { initializationRepository.initializeDefaultData() } returns Unit
        coEvery { initializationRepository.preloadCoreData() } returns Unit
        coEvery { alarmScheduler.rescheduleAllReminders() } returns Unit

        // Setup settings repository defaults
        coEvery { settingsRepository.isDisclaimerAccepted() } returns true
        coEvery { settingsRepository.isOnboardingCompleted() } returns true

        // Mock all settings update methods (needed for preservation tests)
        coJustRun { settingsRepository.setCompactModeEnabled(any()) }
        coJustRun { settingsRepository.setShowWeekendEnabled(any()) }
        coJustRun { settingsRepository.setDefaultReminderMinutes(any()) }

        // Setup background theme manager

    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `Property 3 - Compact mode setting SHALL continue to persist and synchronize correctly`() = runTest {
        for (initialValue in listOf(false, true)) for (changedValue in listOf(false, true)) {
            // Given: DataStore contains initial compact mode value
            val compactModeFlow = MutableStateFlow(initialValue)
            coEvery { settingsRepository.isCompactModeEnabled() } returns initialValue
            every { settingsRepository.observeCompactModeEnabled() } returns compactModeFlow

            // Setup other required flows
            every { settingsRepository.observeShowWeekendEnabled() } returns MutableStateFlow(true)

            // When: SettingsViewModel is initialized
            val viewModel = SettingsViewModel(
                context = application,
                courseRepository = courseRepository,
                scheduleRepository = scheduleRepository,
                settingsRepository = settingsRepository,
                exportService = exportService,
                reminderScheduler = alarmScheduler,
                classTimeRepository = classTimeRepository,
                shiguangSessions = shiguangSessions,
                shiguangScheduler = shiguangScheduler,
                shiguangPreferences = shiguangPreferences,
            )

            advanceUntilIdle()

            // Then: Initial value should be loaded correctly
            assertEquals(
                "Compact mode initial value should match DataStore",
                initialValue,
                viewModel.compactModeEnabled.value
            )

            // When: User toggles compact mode
            viewModel.updateCompactModeEnabled(changedValue)
            compactModeFlow.value = changedValue
            advanceUntilIdle()

            // Then: SettingsViewModel should reflect the change
            assertEquals(
                "Compact mode should update when toggled",
                changedValue,
                viewModel.compactModeEnabled.value
            )

            // Verify: DataStore persistence was called
            coVerify { settingsRepository.setCompactModeEnabled(changedValue) }
        }
    }

    @Test
    fun `Property 3 - Show weekend setting SHALL continue to persist and synchronize correctly`() = runTest {
        for (initialValue in listOf(false, true)) for (changedValue in listOf(false, true)) {
            // Given: DataStore contains initial show weekend value
            val showWeekendFlow = MutableStateFlow(initialValue)
            coEvery { settingsRepository.isShowWeekendEnabled() } returns initialValue
            every { settingsRepository.observeShowWeekendEnabled() } returns showWeekendFlow

            // Setup other required flows
            every { settingsRepository.observeCompactModeEnabled() } returns MutableStateFlow(false)

            // When: SettingsViewModel is initialized
            val viewModel = SettingsViewModel(
                context = application,
                courseRepository = courseRepository,
                scheduleRepository = scheduleRepository,
                settingsRepository = settingsRepository,
                exportService = exportService,
                reminderScheduler = alarmScheduler,
                classTimeRepository = classTimeRepository,
                shiguangSessions = shiguangSessions,
                shiguangScheduler = shiguangScheduler,
                shiguangPreferences = shiguangPreferences,
            )

            advanceUntilIdle()

            // Then: Initial value should be loaded correctly
            assertEquals(
                "Show weekend initial value should match DataStore",
                initialValue,
                viewModel.showWeekendEnabled.value
            )

            // When: User toggles show weekend
            viewModel.updateShowWeekendEnabled(changedValue)
            showWeekendFlow.value = changedValue
            advanceUntilIdle()

            // Then: SettingsViewModel should reflect the change
            assertEquals(
                "Show weekend should update when toggled",
                changedValue,
                viewModel.showWeekendEnabled.value
            )

            // Verify: DataStore persistence was called
            coVerify { settingsRepository.setShowWeekendEnabled(changedValue) }
        }
    }

    @Test
    fun `Property 3 - Reminder settings SHALL continue to persist and synchronize correctly`() = runTest {
        for (reminderEnabled in listOf(false, true)) {
            // Given: DataStore contains reminder settings
            val reminderEnabledFlow = MutableStateFlow(reminderEnabled)
            val defaultMinutesFlow = MutableStateFlow(10)
            val headsUpFlow = MutableStateFlow(true)
            coEvery { settingsRepository.isReminderEnabled() } returns reminderEnabled
            coEvery { settingsRepository.getDefaultReminderMinutes() } returns 10
            coEvery { settingsRepository.isHeadsUpNotificationEnabled() } returns true

            // Setup other required flows
            every { settingsRepository.observeCompactModeEnabled() } returns MutableStateFlow(false)
            every { settingsRepository.observeShowWeekendEnabled() } returns MutableStateFlow(true)
            every { settingsRepository.observeReminderEnabled() } returns reminderEnabledFlow
            every { settingsRepository.observeDefaultReminderMinutes() } returns defaultMinutesFlow
            every { settingsRepository.observeHeadsUpNotificationEnabled() } returns headsUpFlow

            // When: SettingsViewModel is initialized
            val viewModel = SettingsViewModel(
                context = application,
                courseRepository = courseRepository,
                scheduleRepository = scheduleRepository,
                settingsRepository = settingsRepository,
                exportService = exportService,
                reminderScheduler = alarmScheduler,
                classTimeRepository = classTimeRepository,
                shiguangSessions = shiguangSessions,
                shiguangScheduler = shiguangScheduler,
                shiguangPreferences = shiguangPreferences,
            )

            advanceUntilIdle()

            // Then: Reminder settings should be loaded correctly
            assertEquals(
                "Reminder enabled should match DataStore",
                reminderEnabled,
                viewModel.reminderEnabled.value
            )

            assertEquals(
                "Default reminder minutes should match DataStore",
                10,
                viewModel.defaultReminderMinutes.value
            )

            // When: User changes reminder settings
            val newMinutes = 15
            viewModel.updateDefaultReminderMinutes(newMinutes)
            defaultMinutesFlow.value = newMinutes
            advanceUntilIdle()

            // Then: SettingsViewModel should reflect the change
            assertEquals(
                "Default reminder minutes should update",
                newMinutes,
                viewModel.defaultReminderMinutes.value
            )

            // Verify: DataStore persistence was called
            coVerify { settingsRepository.setDefaultReminderMinutes(newMinutes) }
        }
        coVerify(exactly = 1) { alarmScheduler.rescheduleAllReminders() }
    }

    @Test
    fun `Property 3 - SettingsViewModel DataStore persistence SHALL continue to work for all settings`() = runTest {
        for (compactMode in listOf(false, true)) for (showWeekend in listOf(false, true)) {
            // Given: DataStore contains various settings
            coEvery { settingsRepository.isCompactModeEnabled() } returns compactMode
            coEvery { settingsRepository.isShowWeekendEnabled() } returns showWeekend

            // Setup required flows
            every { settingsRepository.observeCompactModeEnabled() } returns MutableStateFlow(compactMode)
            every { settingsRepository.observeShowWeekendEnabled() } returns MutableStateFlow(showWeekend)

            // When: SettingsViewModel is initialized
            val viewModel = SettingsViewModel(
                context = application,
                courseRepository = courseRepository,
                scheduleRepository = scheduleRepository,
                settingsRepository = settingsRepository,
                exportService = exportService,
                reminderScheduler = alarmScheduler,
                classTimeRepository = classTimeRepository,
                shiguangSessions = shiguangSessions,
                shiguangScheduler = shiguangScheduler,
                shiguangPreferences = shiguangPreferences,
            )

            advanceUntilIdle()

            // Then: All settings should be loaded correctly from DataStore
            assertEquals(
                "Compact mode should be loaded from DataStore",
                compactMode,
                viewModel.compactModeEnabled.value
            )

            assertEquals(
                "Show weekend should be loaded from DataStore",
                showWeekend,
                viewModel.showWeekendEnabled.value
            )



            // This test confirms that SettingsViewModel's DataStore persistence
            // mechanism works correctly in the unfixed code and must continue
            // to work after the fix is applied
        }
    }

    @Test
    fun `Integration - Multiple settings SHALL continue to work independently`() = runTest {
        for (compactMode in listOf(false, true)) for (showWeekend in listOf(false, true)) {
            // Given: DataStore contains multiple settings
            val compactModeFlow = MutableStateFlow(compactMode)
            val showWeekendFlow = MutableStateFlow(showWeekend)

            coEvery { settingsRepository.isCompactModeEnabled() } returns compactMode
            coEvery { settingsRepository.isShowWeekendEnabled() } returns showWeekend
            every { settingsRepository.observeCompactModeEnabled() } returns compactModeFlow
            every { settingsRepository.observeShowWeekendEnabled() } returns showWeekendFlow

            // When: SettingsViewModel is initialized
            val viewModel = SettingsViewModel(
                context = application,
                courseRepository = courseRepository,
                scheduleRepository = scheduleRepository,
                settingsRepository = settingsRepository,
                exportService = exportService,
                reminderScheduler = alarmScheduler,
                classTimeRepository = classTimeRepository,
                shiguangSessions = shiguangSessions,
                shiguangScheduler = shiguangScheduler,
                shiguangPreferences = shiguangPreferences,
            )

            advanceUntilIdle()

            // When: User toggles both settings
            val newCompactMode = !compactMode
            val newShowWeekend = !showWeekend

            viewModel.updateCompactModeEnabled(newCompactMode)
            compactModeFlow.value = newCompactMode

            viewModel.updateShowWeekendEnabled(newShowWeekend)
            showWeekendFlow.value = newShowWeekend

            advanceUntilIdle()

            // Then: Both settings should update independently
            assertEquals(
                "Compact mode should update independently",
                newCompactMode,
                viewModel.compactModeEnabled.value
            )

            assertEquals(
                "Show weekend should update independently",
                newShowWeekend,
                viewModel.showWeekendEnabled.value
            )

            // This confirms that multiple settings work independently
            // and the fix does not introduce cross-setting interference
        }
    }
}
