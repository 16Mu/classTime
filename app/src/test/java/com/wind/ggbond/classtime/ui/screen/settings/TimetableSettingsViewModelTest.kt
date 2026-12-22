package com.wind.ggbond.classtime.ui.screen.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModelStore
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class TimetableSettingsViewModelTest {
    @get:Rule val directory = TemporaryFolder()
    private val context = mockk<Context>(relaxed = true)
    private val schedules = mockk<ScheduleRepository>()
    private val views = ViewModelStore()
    private lateinit var scope: CoroutineScope
    private lateinit var store: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>

    @Before fun setup() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        store = PreferenceDataStoreFactory.create(scope = scope,
            produceFile = { directory.root.resolve("settings.preferences_pb") })
        mockkObject(DataStoreManager)
        every { DataStoreManager.getSettingsDataStore(context) } returns store
        every { schedules.getCurrentScheduleFlow() } returns MutableStateFlow(null)
    }

    @After fun cleanup() {
        views.clear()
        scope.cancel()
        unmockkObject(DataStoreManager)
        Dispatchers.resetMain()
    }

    @Test fun `非本周课程显示默认开启且关闭后重建仍保留并同步外部设置`() = runTest {
        val original = TimetableSettingsViewModel(context, schedules).also { views.put("original", it) }
        assertTrue(original.showNonCurrentWeekCourses.value)
        original.updateShowNonCurrentWeekCourses(false)
        val key = DataStoreManager.SettingsKeys.SHOW_NON_CURRENT_WEEK_COURSES_KEY
        assertFalse(store.data.first { it[key] == false }[key]!!)

        val recreated = TimetableSettingsViewModel(context, schedules).also { views.put("recreated", it) }
        assertFalse(recreated.showNonCurrentWeekCourses.first { !it })
        store.edit { it[key] = true }
        assertTrue(original.showNonCurrentWeekCourses.first { it })
        assertTrue(recreated.showNonCurrentWeekCourses.first { it })
    }
}
