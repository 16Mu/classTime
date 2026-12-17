package com.wind.ggbond.classtime.data.repository

import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.model.CourseCardStyleCodec
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFieldStyle
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CourseCardStyleRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()
    private var dataStoreJob: kotlinx.coroutines.Job? = null

    @After
    fun closeDataStore() {
        dataStoreJob?.cancel()
    }

    @Test
    fun 旧周课表拆分后四种样式独立保存且模式取自首页() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStoreJob = scope.coroutineContext[kotlinx.coroutines.Job]
        val store = PreferenceDataStoreFactory.create(scope = scope,
            produceFile = { File(temporaryFolder.root, "modes.preferences_pb") })
        val repo = CourseCardStyleRepository.withDataStore(store)
        val legacy = TimetableCardStyles.Default.grid.copy(cellDp = 130f, timeline = true, cornerRadiusDp = 18f)
        store.edit { it[DataStoreManager.SettingsKeys.TIMETABLE_GRID_CARD_STYLE_KEY] = CourseCardStyleCodec.encode(legacy, CourseCardMode.GRID) }
        assertEquals(CourseCardMode.GRID, repo.target.first().mode)
        repo.save(CourseCardMode.GRID, TimetableCardStyles.Default.grid)
        assertEquals(legacy, repo.styles.first().scrollingGrid)
        store.edit { it[DataStoreManager.ClassTimeKeys.DISPLAY_MODE_KEY] = false }
        assertEquals(CourseCardMode.GRID_SCROLL, repo.target.first().mode)
        repo.save(CourseCardMode.GRID_SCROLL, legacy.copy(cellDp = 90f))
        store.edit { it[DataStoreManager.SettingsKeys.COMPACT_MODE_ENABLED_KEY] = true }
        assertEquals(CourseCardMode.FOCUS, repo.target.first().mode)
        repo.save(CourseCardMode.FOCUS, TimetableCardStyles.Default.focus.copy(hideDates = true))
        store.edit { it[DataStoreManager.ClassTimeKeys.VIEW_MODE_KEY] = 2 }
        assertEquals(CourseCardMode.SCROLL, repo.target.first().mode)
        assertEquals(TimetableCardStyles.Default.copy(scrollingGrid = legacy.copy(cellDp = 90f),
            focus = TimetableCardStyles.Default.focus.copy(hideDates = true)), CourseCardStyleRepository.withDataStore(store).styles.first())
    }

    @Test
    fun `逐课程保存宽度且不覆盖既有样式`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStoreJob = scope.coroutineContext[kotlinx.coroutines.Job]
        val store = PreferenceDataStoreFactory.create(scope = scope,
            produceFile = { File(temporaryFolder.root, "widths.preferences_pb") })
        val first = CourseCardStyleRepository.withDataStore(store)
        val restored = CourseCardStyleRepository.withDataStore(store)
        first.save(CourseCardMode.GRID, TimetableCardStyles.Default.grid.copy(cornerRadiusDp = 12f))
        first.saveWidth(42, CourseCardWidth(.2f, 1f))
        first.saveWidth(43, CourseCardWidth(0f, .7f))
        assertEquals(mapOf(42L to CourseCardWidth(.2f, 1f), 43L to CourseCardWidth(0f, .7f)), restored.widths.first())
        assertEquals(12f, restored.styles.first().grid.cornerRadiusDp)
        first.saveWidth(42, CourseCardWidth.Full)
        assertEquals(mapOf(43L to CourseCardWidth(0f, .7f)), restored.widths.first())
    }

    @Test
    fun savesGridAndScrollIndependentlyAcrossRepositoryInstances() = runBlocking {
        val file = File(temporaryFolder.root, "card-styles.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStoreJob = scope.coroutineContext[kotlinx.coroutines.Job]
        val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        val firstRepository = CourseCardStyleRepository.withDataStore(dataStore)
        val scrollRepository = CourseCardStyleRepository.withDataStore(dataStore)
        val gridStyle = TimetableCardStyles.Default.grid.copy(
            fieldStyles = TimetableCardStyles.Default.grid.fieldStyles + (
                CourseCardField.NOTE to CourseCardFieldStyle(visible = true, fontSizeSp = 15f)
            ),
            fontFamily = CourseCardFontFamily.MONOSPACE,
        )
        val scrollStyle = TimetableCardStyles.Default.scroll.copy(cornerRadiusDp = 22f)

        firstRepository.save(CourseCardMode.GRID, gridStyle)
        scrollRepository.save(CourseCardMode.SCROLL, scrollStyle)
        val restored = firstRepository.styles.first()

        assertEquals(gridStyle, restored.grid)
        assertEquals(scrollStyle, restored.scroll)
    }
}
