package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.WallpaperCourseTheme
import com.wind.ggbond.classtime.util.TextCourseParser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class BatchCourseCreateViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var courseRepository: CourseRepository
    private lateinit var scheduleRepository: ScheduleRepository
    private lateinit var reminderScheduler: IAlarmScheduler
    private lateinit var textCourseParser: TextCourseParser
    private lateinit var classTimeRepository: ClassTimeRepository
    private lateinit var themes: BackgroundThemeManager
    private lateinit var draftStorage: BatchCourseDraftStorage
    private lateinit var settingsDataStore: DataStore<Preferences>

    private val activeSchedule = Schedule(
        id = 1L,
        name = "2026秋季学期",
        startDate = LocalDate.now().minusWeeks(1),
        endDate = LocalDate.now().plusWeeks(21),
        totalWeeks = 22,
        isCurrent = true
    )

    private val sampleClassTimes = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
        ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)),
        ClassTime(sectionNumber = 4, startTime = LocalTime.of(10, 55), endTime = LocalTime.of(11, 40))
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = mockk(relaxed = true)
        courseRepository = mockk(relaxed = true)
        scheduleRepository = mockk(relaxed = true)
        reminderScheduler = mockk(relaxed = true)
        textCourseParser = TextCourseParser()
        classTimeRepository = mockk(relaxed = true)
        themes = mockk(relaxed = true)
        draftStorage = mockk(relaxed = true)
        settingsDataStore = mockk(relaxed = true)

        mockkObject(DataStoreManager)
        every { DataStoreManager.getSettingsDataStore(any()) } returns settingsDataStore
        every { settingsDataStore.data } returns flowOf(
            preferencesOf(
                DataStoreManager.SettingsKeys.REMINDER_ENABLED_KEY to true,
                DataStoreManager.SettingsKeys.DEFAULT_REMINDER_MINUTES_KEY to 15
            )
        )

        coEvery { scheduleRepository.getCurrentSchedule() } returns activeSchedule
        coEvery { classTimeRepository.getClassTimesBySchedule(1L) } returns sampleClassTimes
        coEvery { courseRepository.getAllCoursesBySchedule(1L) } returns flowOf(emptyList())
        every { themes.observeCourseTheme(1L) } returns flowOf(
            WallpaperCourseTheme(
                seedColor = 0xFF3F51B5.toInt(),
                manualColors = emptyMap(),
                fromWallpaper = false
            )
        )
        coEvery { draftStorage.load(1L) } returns emptyList()
        coEvery { draftStorage.save(any(), any()) } returns 1000L
        coEvery { draftStorage.clear() } returns Unit
    }

    @After
    fun tearDown() {
        unmockkObject(DataStoreManager)
        Dispatchers.resetMain()
    }

    private fun createViewModel(): BatchCourseCreateViewModel = BatchCourseCreateViewModel(
        context = context,
        courseRepository = courseRepository,
        scheduleRepository = scheduleRepository,
        reminderScheduler = reminderScheduler,
        textCourseParser = textCourseParser,
        classTimeRepository = classTimeRepository,
        themes = themes,
        draftStorage = draftStorage
    )

    @Test
    fun `initial state starts empty when no draft and loads schedule metadata`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        assertTrue(vm.courseItems.value.isEmpty())
        assertEquals(22, vm.totalWeeks.value)
        assertEquals(4, vm.maxSectionCount.value)
    }

    @Test
    fun `restores saved draft for current schedule on startup`() = runTest {
        val draftCourse = BatchCourseItem(
            id = 500L,
            courseName = "操作系统",
            isExpanded = false,
            timeSlots = listOf(TimeSlot(id = 501L, dayOfWeek = 1, startSection = 1, sectionCount = 2, customWeeks = listOf(1, 2, 3)))
        )
        coEvery { draftStorage.load(1L) } returns listOf(draftCourse)

        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(1, vm.courseItems.value.size)
        assertEquals("操作系统", vm.courseItems.value.first().courseName)
        assertTrue("恢复草稿时若全部折叠应自动展开首项", vm.courseItems.value.first().isExpanded)
        assertTrue(vm.draftStatus.value is BatchDraftStatus.Restored)
    }

    @Test
    fun `three-step loop choreography collapses old course, prepends new course, and expands it`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        val firstId = vm.addCourseCollapsed("高等数学", "张老师", "A101")
        vm.expandCourse(firstId)
        assertTrue(vm.courseItems.value.first().isExpanded)

        // 模拟第二门课程添加的三段式操作
        vm.collapseAllCourses()
        val secondId = vm.addCourseCollapsed("大学英语", "李老师", "B202")
        assertEquals(listOf(secondId, firstId), vm.courseItems.value.map { it.id })
        assertFalse(vm.courseItems.value[0].isExpanded)
        assertFalse(vm.courseItems.value[1].isExpanded)

        vm.expandCourse(secondId)
        assertTrue(vm.courseItems.value[0].isExpanded)
        assertFalse(vm.courseItems.value[1].isExpanded)
    }

    @Test
    fun `detects conflicts for both standard sections and custom clock overlaps`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        val courseId = vm.addCourseCollapsed("计算机网络")
        vm.expandCourse(courseId)
        val firstSlotId = vm.addTimeSlot(
            courseId,
            TimeSlot(
                dayOfWeek = 1,
                startSection = 1,
                sectionCount = 2,
                customWeeks = listOf(2, 4, 6, 8, 10)
            )
        )

        // 与第 1-2 节 (08:00-09:40) 冲突的自定义时间 09:00-10:30（即使节次设为 3-4 节，时钟仍重叠！）
        val overlappingCustom = TimeSlot(
            dayOfWeek = 1,
            startSection = 3,
            sectionCount = 2,
            customWeeks = listOf(4, 6),
            customStartTime = LocalTime.of(9, 0),
            customEndTime = LocalTime.of(10, 30)
        )
        val conflict = vm.checkTimeSlotConflictSync(courseId, excludeSlotId = null, candidate = overlappingCustom)
        assertNotNull("自定义时钟与已有节次作息重叠应检出冲突", conflict)
        assertEquals(ConflictType.INTERNAL_SLOT_CONFLICT, conflict!!.conflictType)

        // 自身编辑时排除自身不应误报冲突
        val selfCheck = vm.checkTimeSlotConflictSync(
            courseId,
            excludeSlotId = firstSlotId,
            candidate = vm.courseItems.value.first().timeSlots.first()
        )
        assertNull(selfCheck)

        // 非重叠自定义时间 09:45-10:30 不应冲突
        val nonOverlapping = overlappingCustom.copy(customStartTime = LocalTime.of(9, 45))
        assertNull(vm.checkTimeSlotConflictSync(courseId, excludeSlotId = null, candidate = nonOverlapping))
    }

    @Test
    fun `saveAll inherits global reminder settings, persists customStartTime and customEndTime, and clears draft`() = runTest {
        val insertedSlot = slot<List<Course>>()
        coEvery { courseRepository.insertCourses(capture(insertedSlot)) } returns listOf(101L)

        val vm = createViewModel()
        advanceUntilIdle()

        val courseId = vm.addCourseCollapsed("算法设计", "陈教授", "C301", credit = 3f, courseType = "必修")
        vm.addTimeSlot(
            courseId,
            TimeSlot(
                dayOfWeek = 3,
                startSection = 1,
                sectionCount = 2,
                customWeeks = listOf(2, 4, 6, 8, 10),
                customStartTime = LocalTime.of(8, 30),
                customEndTime = LocalTime.of(10, 5)
            )
        )

        vm.saveAll()
        advanceUntilIdle()

        assertTrue("保存应成功，实际状态: ${vm.saveState.value}", vm.saveState.value is BatchSaveState.Success)
        val savedCourse = insertedSlot.captured.single()
        assertEquals("算法设计", savedCourse.courseName)
        assertEquals("2-10(双)周", savedCourse.weekExpression)
        assertEquals(LocalTime.of(8, 30), savedCourse.customStartTime)
        assertEquals(LocalTime.of(10, 5), savedCourse.customEndTime)
        // 验证统一继承全局提醒配置（true / 15分钟）
        assertTrue(savedCourse.reminderEnabled)
        assertEquals(15, savedCourse.reminderMinutes)
        coVerify { draftStorage.clear() }
    }

    @Test
    fun `two-tier conflicts allow opening save dialog for CreateNew while blocking MergeCurrent`() = runTest {
        val oldCourse = Course(
            id = 88L,
            courseName = "旧学期高等数学",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 2,
            weeks = listOf(1, 2, 3, 4),
            scheduleId = 1L
        )
        coEvery { courseRepository.getAllCoursesBySchedule(1L) } returns flowOf(listOf(oldCourse))

        val vm = createViewModel()
        advanceUntilIdle()

        assertEquals(1, vm.existingCourseCount.value)

        val courseId = vm.addCourseCollapsed("新学期大学物理")
        vm.addTimeSlot(
            courseId,
            TimeSlot(dayOfWeek = 1, startSection = 1, sectionCount = 2, customWeeks = listOf(1, 2, 3))
        )

        // 与旧课表重叠时：放行弹窗校验（includeScheduleConflicts = false），但拦截合并当前课表校验（true）
        assertNull(vm.validateForSave(includeScheduleConflicts = false))
        assertNotNull(vm.validateForSave(includeScheduleConflicts = true))

        // 合并保存应被拦截且不落库
        vm.saveAll(BatchSaveTarget.MergeCurrent)
        advanceUntilIdle()
        assertTrue(vm.saveState.value is BatchSaveState.Error)
        coVerify(exactly = 0) { courseRepository.insertCourses(any()) }
    }

    @Test
    fun `saveAll with CreateNew ignores old schedule conflicts, inherits classTimeConfigName, clamps weeks, and prevents draft resurrection`() = runTest {
        val oldSchedule = activeSchedule.copy(
            schoolName = "示例大学",
            classTimeConfigName = "timetable-1",
            datedTimeSlotsJson = """[{"startDate":"2026-09-01","endDate":"2026-12-31","timeSlots":[]}]"""
        )
        val oldCourse = Course(
            id = 88L,
            courseName = "旧学期课程",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 2,
            weeks = listOf(1, 2, 3, 4),
            scheduleId = 1L
        )
        val createdScheduleSlot = slot<Schedule>()
        val insertedCoursesSlot = slot<List<Course>>()

        coEvery { scheduleRepository.getCurrentSchedule() } returns oldSchedule
        coEvery { courseRepository.getAllCoursesBySchedule(1L) } returns flowOf(listOf(oldCourse))
        coEvery { scheduleRepository.insertCurrentSchedule(capture(createdScheduleSlot)) } returns 99L
        every { themes.observeCourseTheme(99L) } returns flowOf(
            WallpaperCourseTheme(
                seedColor = 0xFF3F51B5.toInt(),
                manualColors = emptyMap(),
                fromWallpaper = false
            )
        )
        coEvery { courseRepository.insertCourses(capture(insertedCoursesSlot)) } returns listOf(901L)

        val vm = createViewModel()
        advanceUntilIdle()

        val courseId = vm.addCourseCollapsed("编译原理")
        vm.addTimeSlot(
            courseId,
            TimeSlot(
                dayOfWeek = 1,
                startSection = 1,
                sectionCount = 2,
                customWeeks = listOf(1, 2, 3, 22) // 最大周次 22 > 请求的 20 周
            )
        )

        clearMocks(draftStorage, answers = false)
        val startDate = LocalDate.of(2027, 3, 1)
        vm.saveAll(
            BatchSaveTarget.CreateNew(
                name = "2026-2027学年第二学期",
                startDate = startDate,
                totalWeeks = 20
            )
        )
        advanceUntilIdle()

        val state = vm.saveState.value
        assertTrue("新建课表保存应成功，实际状态: $state", state is BatchSaveState.Success)
        assertEquals("2026-2027学年第二学期", (state as BatchSaveState.Success).createdScheduleName)

        val createdSchedule = createdScheduleSlot.captured
        assertEquals("timetable-1", createdSchedule.classTimeConfigName)
        assertEquals(oldSchedule.datedTimeSlotsJson, createdSchedule.datedTimeSlotsJson)
        assertEquals("示例大学", createdSchedule.schoolName)
        assertEquals(22, createdSchedule.totalWeeks)
        assertEquals(startDate.plusWeeks(22).minusDays(1), createdSchedule.endDate)

        val inserted = insertedCoursesSlot.captured.single()
        assertEquals(99L, inserted.scheduleId)
        assertEquals("编译原理", inserted.courseName)

        coVerify(exactly = 1) { draftStorage.clear() }
        // 提交成功后即使页面退出触发 flushDraftNow，也不得复活旧草稿
        vm.flushDraftNow()
        advanceUntilIdle()
        coVerify(exactly = 0) { draftStorage.save(any(), any()) }
    }

    @Test
    fun `suggestNextScheduleDefaults advances to next semester when current matches present semester`() {
        val dec = LocalDate.of(2026, 12, 21)
        val currentFall = activeSchedule.copy(name = "2026-2027学年第一学期")
        val suggested = suggestNextScheduleDefaults(currentFall, now = dec)

        assertEquals("2026-2027学年第二学期", suggested.name)
        assertEquals(LocalDate.of(2027, 3, 1), suggested.startDate)
    }
}
