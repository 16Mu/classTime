package com.wind.ggbond.classtime.domain.transfer

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.SettingsRepositoryImpl
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.LocalTime

class TimetableTransferStoreMergeTest {
    private lateinit var db: CourseDatabase
    private lateinit var store: TimetableTransferStore
    private var scheduleId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        val start = LocalDate.of(2026, 9, 1)
        scheduleId = db.scheduleDao().insertCurrentSchedule(
            Schedule(name = "合并测试", startDate = start, endDate = start.plusWeeks(20), totalWeeks = 20)
        )
        db.classTimeDao().insertClassTimes(listOf(
            ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
            ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
            ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)),
            ClassTime(sectionNumber = 4, startTime = LocalTime.of(10, 55), endTime = LocalTime.of(11, 40))
        ))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `合并仅累计本批次周段并更新匹配课程`() = runBlocking {
        val local = Course(
            courseName = "高等数学", teacher = "本地教师", classroom = "本地教室",
            dayOfWeek = 1, startSection = 1, sectionCount = 2,
            weeks = listOf(1, 2), weekExpression = "1-2周", scheduleId = scheduleId,
            note = "本地备注", customStartTime = LocalTime.of(8, 5), customEndTime = LocalTime.of(9, 35)
        )
        val localId = db.courseDao().insertCourse(local)
        val independentId = db.courseDao().insertCourse(
            Course(courseName = "自选研讨", dayOfWeek = 5, startSection = 7, scheduleId = scheduleId)
        )
        val imported = TimetableTransfer(courses = listOf(
            TransferCourse(
                "高等数学", listOf(2), TransferSlot(1, 1, 2),
                details = TransferDetails(teacher = "新教师", location = ""),
                extras = TransferExtras(note = "新备注")
            ),
            TransferCourse("高等数学", listOf(3), TransferSlot(1, 1, 2))
        ))

        assertEquals(0, store.save(imported, createSchedule = false))

        val merged = requireNotNull(db.courseDao().getCourseById(localId))
        assertEquals(listOf(2, 3), merged.weeks)
        assertEquals("新教师", merged.teacher)
        assertEquals("", merged.classroom)
        assertEquals("本地备注", merged.note)
        assertNull(merged.customStartTime)
        assertNull(merged.customEndTime)
        assertEquals(setOf(localId, independentId),
            db.courseDao().getAllCoursesBySchedule(scheduleId).first().map { it.id }.toSet())
    }

    @Test
    fun `同身份重复本地行合入首行并保留全部关联记录`() = runBlocking {
        val firstId = db.courseDao().insertCourse(Course(
            courseName = "英语", dayOfWeek = 2, startSection = 1, sectionCount = 2,
            weeks = listOf(1), scheduleId = scheduleId, note = "最早记录"
        ))
        val laterId = db.courseDao().insertCourse(Course(
            courseName = "英语", dayOfWeek = 2, startSection = 1, sectionCount = 2,
            weeks = listOf(8), scheduleId = scheduleId, note = "后续重复记录"
        ))
        val transfer = TimetableTransfer(courses = listOf(
            TransferCourse("英语", listOf(4), TransferSlot(2, 1, 2))
        ))
        val examId = db.examDao().insertExam(Exam(
            courseId = laterId, courseName = "英语", examType = "期末考试", weekNumber = 10
        ))
        val changeId = db.courseAdjustmentDao().insertAdjustment(CourseAdjustment(
            originalCourseId = laterId, scheduleId = scheduleId,
            originalWeekNumber = 4, originalDayOfWeek = 2, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 5, newDayOfWeek = 3, newStartSection = 3, newSectionCount = 2
        ))

        assertEquals(0, store.save(transfer, createSchedule = false))

        assertEquals(listOf(4), requireNotNull(db.courseDao().getCourseById(firstId)).weeks)
        assertEquals("最早记录", requireNotNull(db.courseDao().getCourseById(firstId)).note)
        assertNull(db.courseDao().getCourseById(laterId))
        assertEquals(firstId, requireNotNull(db.examDao().getExamById(examId)).courseId)
        assertEquals(changeId, requireNotNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(firstId, 4)).id)
    }

    @Test
    fun `重复课程同原周调课冲突时保留记录而不级联删除`() = runBlocking {
        val base = Course(courseName = "英语", dayOfWeek = 2, startSection = 1,
            sectionCount = 2, weeks = listOf(1), scheduleId = scheduleId)
        val firstId = db.courseDao().insertCourse(base)
        val laterId = db.courseDao().insertCourse(base)
        val change = CourseAdjustment(
            originalCourseId = firstId, scheduleId = scheduleId,
            originalWeekNumber = 1, originalDayOfWeek = 2, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 5, newDayOfWeek = 3, newStartSection = 3, newSectionCount = 2
        )
        db.courseAdjustmentDao().insertAdjustment(change)
        db.courseAdjustmentDao().insertAdjustment(change.copy(originalCourseId = laterId, newWeekNumber = 6))

        store.save(TimetableTransfer(courses = listOf(
            TransferCourse("英语", listOf(4), TransferSlot(2, 1, 2))
        )), createSchedule = false)

        assertEquals(2, db.courseDao().getAllCoursesBySchedule(scheduleId).first().size)
        assertEquals(5, requireNotNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(firstId, 1)).newWeekNumber)
        assertEquals(6, requireNotNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(laterId, 1)).newWeekNumber)
    }

    @Test
    fun `不完整时间节次在预览规范化后持久化为正跨度`() = runBlocking {
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"晚课","weeks":[1],"slot":{"day":1,
              "startTime":"10:00","endTime":"10:45","endSection":2}}]}
        """.trimIndent())

        assertNull(transfer.courses.single().slot.endSection)
        store.save(transfer, createSchedule = false)

        val saved = db.courseDao().getAllCoursesBySchedule(scheduleId).first().single()
        assertEquals(3, saved.startSection)
        assertEquals(1, saved.sectionCount)
        assertEquals(LocalTime.of(10, 0), saved.customStartTime)
        assertEquals(LocalTime.of(10, 45), saved.customEndTime)
    }

    @Test
    fun `同原周调课冲突保留本地而新增项和完整重复考试保持幂等`() = runBlocking {
        val courseId = db.courseDao().insertCourse(Course(
            courseName = "数据库", dayOfWeek = 2, startSection = 1, sectionCount = 2,
            weeks = listOf(1, 2, 3, 4), scheduleId = scheduleId
        ))
        val localAdjustment = CourseAdjustment(
            originalCourseId = courseId, scheduleId = scheduleId,
            originalWeekNumber = 1, originalDayOfWeek = 2, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 5, newDayOfWeek = 4, newStartSection = 3, newSectionCount = 2,
            newClassroom = "本地教室", reason = "本地调课"
        )
        db.courseAdjustmentDao().insertAdjustment(localAdjustment)
        val localExam = Exam(
            courseId = courseId, courseName = "数据库", examType = "期中", weekNumber = 3,
            dayOfWeek = 2, startSection = 3, sectionCount = 2, location = "本地考场", note = "本地备注"
        )
        db.examDao().insertExam(localExam)
        val transfer = TimetableTransfer(courses = listOf(TransferCourse(
            name = "数据库", weeks = listOf(1, 2, 3, 4), slot = TransferSlot(2, 1, 2),
            extras = TransferExtras(
                adjustments = listOf(
                    TransferAdjustment(1, 6, TransferSlot(5, 7, 8), "导入冲突地点", "导入冲突"),
                    TransferAdjustment(2, 7, TransferSlot(3, 5, 6), "新教室", "新调课")
                ),
                exams = listOf(TransferExam(
                    week = 3, slot = TransferSlot(2, 3, 4), type = "期中",
                    location = "导入考场", note = "导入备注"
                ))
            )
        )))

        store.save(transfer, createSchedule = false)
        store.save(transfer, createSchedule = false)

        val adjustments = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(scheduleId).associateBy { it.originalWeekNumber }
        assertEquals(setOf(1, 2), adjustments.keys)
        assertEquals(localAdjustment.newWeekNumber, adjustments.getValue(1).newWeekNumber)
        assertEquals(localAdjustment.newClassroom, adjustments.getValue(1).newClassroom)
        assertEquals(7, adjustments.getValue(2).newWeekNumber)
        val exams = db.examDao().getExamsByCourse(courseId).first()
        assertEquals("同周但内容不同的考试不互相覆盖；重复导入新增考试只保留一份", 2, exams.size)
        assertEquals(1, exams.count { it.location == "本地考场" && it.note == "本地备注" })
        assertEquals(1, exams.count { it.location == "导入考场" && it.note == "导入备注" })
    }

    @Test
    fun `导入旧版classtime-1含课程提醒字段时保留课程数据且不改写全局提醒设置`() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = SettingsRepositoryImpl(context)
        val previousEnabled = settings.isReminderEnabled()
        val previousMinutes = settings.getDefaultReminderMinutes()
        try {
            settings.setReminderEnabled(false)
            settings.setDefaultReminderMinutes(10)

            val transfer = TimetableJson.decode("""
                {
                  "format": "classtime-1",
                  "courses": [
                    {
                      "name": "旧版高等数学",
                      "weeks": [1, 2, 3, 4],
                      "slot": { "day": 1, "startSection": 1, "endSection": 2 },
                      "details": { "teacher": "李老师", "location": "教A101", "credit": 4.0, "type": "必修" },
                      "extras": {
                        "courseCode": "MATH-001",
                        "note": "旧版导入备注",
                        "reminderEnabled": true,
                        "reminderMinutes": 25
                      }
                    },
                    {
                      "name": "旧版大学物理",
                      "weeks": [2, 4, 6],
                      "slot": { "day": 3, "startSection": 3, "endSection": 4 },
                      "details": { "teacher": "张老师", "location": "教B202" },
                      "reminderEnabled": true,
                      "reminderMinutes": 25
                    }
                  ]
                }
            """.trimIndent())

            assertEquals(2, store.save(transfer, createSchedule = false))

            val savedCourses = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
                .associateBy { it.courseName }
            assertEquals(setOf("旧版高等数学", "旧版大学物理"), savedCourses.keys)
            val math = requireNotNull(savedCourses["旧版高等数学"])
            assertEquals(listOf(1, 2, 3, 4), math.weeks)
            assertEquals("李老师", math.teacher)
            assertEquals("教A101", math.classroom)
            assertEquals(4.0f, math.credit, 0.001f)
            assertEquals("必修", math.courseType)
            assertEquals("MATH-001", math.courseCode)
            assertEquals("旧版导入备注", math.note)
            val physics = requireNotNull(savedCourses["旧版大学物理"])
            assertEquals(listOf(2, 4, 6), physics.weeks)
            assertEquals("张老师", physics.teacher)
            assertEquals("教B202", physics.classroom)

            assertFalse("导入旧版课表不能开启全局提醒总开关", settings.isReminderEnabled())
            assertEquals("导入旧版课表不能覆盖全局提前提醒分钟数", 10, settings.getDefaultReminderMinutes())
        } finally {
            settings.setReminderEnabled(previousEnabled)
            settings.setDefaultReminderMinutes(previousMinutes)
        }
    }

    @Test
    fun `新建按预览所选日期写入而合并保留原学期起止日期`(): Unit = runBlocking {
        val transfer = TimetableJson.decode("""
            {"startDate":"2024-2-26","totalWeeks":18,"courses":[
              {"name":"设计","weeks":[3],"slot":{"day":3,"startSection":1}}]}
        """.trimIndent())
        val customStart = LocalDate.of(2026, 9, 2)
        val options = TimetableTransferStore.ImportOptions(true, newScheduleStart = customStart)
        store.save(transfer, options)
        val schedule = requireNotNull(db.scheduleDao().getCurrentSchedule())
        assertEquals(customStart, schedule.startDate)
        assertEquals(18, schedule.totalWeeks)
        val courses = db.courseDao().getAllCoursesBySchedule(schedule.id).first()
        val resolver = com.wind.ggbond.classtime.domain.usecase.TimetableResolver(schedule, courses, emptyList(), emptyList())
        assertEquals("设计", resolver.day(customStart.plusWeeks(2)).single().course.courseName)
        db.scheduleDao().switchCurrentSchedule(scheduleId)
        val original = requireNotNull(db.scheduleDao().getCurrentSchedule())
        store.save(transfer, createSchedule = false)
        val merged = requireNotNull(db.scheduleDao().getCurrentSchedule())
        assertEquals(original.startDate, merged.startDate)
        assertEquals(original.endDate, merged.endDate)
        assertEquals(original.totalWeeks, merged.totalWeeks)
    }

    @Test
    fun `无开学日期的JSON新建课表默认对齐本周周一且今日课表和第1周周一均可见`(): Unit = runBlocking {
        // 先放一张过期旧课表作为 current，确认新建 JSON 课表不会误继承旧开学日期
        val expiredStart = LocalDate.of(2024, 3, 4)
        val expiredId = db.scheduleDao().insertCurrentSchedule(
            Schedule(name = "过期旧课表", startDate = expiredStart, endDate = expiredStart.plusWeeks(16), totalWeeks = 16)
        )
        assertEquals(expiredId, db.scheduleDao().getCurrentSchedule()?.id)

        val today = LocalDate.now()
        val expectedMonday = com.wind.ggbond.classtime.util.DateUtils.getMondayOfWeek(today, 1)
        val transfer = TimetableJson.decode(
            """
            {
              "courses": [
                {"name": "周一首课", "weeks": [1, 2], "slot": {"day": 1, "startSection": 1, "endSection": 2}},
                {"name": "今日课程", "weeks": [1, 2], "slot": {"day": ${today.dayOfWeek.value}, "startSection": 3, "endSection": 4}}
              ]
            }
            """.trimIndent()
        )
        assertEquals(2, store.save(transfer, createSchedule = true))

        val created = requireNotNull(db.scheduleDao().getCurrentSchedule())
        assertEquals("新建无日期JSON课表应默认从本周周一开始", expectedMonday, created.startDate)
        assertEquals(1, com.wind.ggbond.classtime.domain.usecase.timetableWeek(created.startDate, today))
        val courses = db.courseDao().getAllCoursesBySchedule(created.id).first()
        val times = db.classTimeDao().getClassTimesByConfigSync(created.classTimeConfigName)
        val resolver = com.wind.ggbond.classtime.domain.usecase.TimetableResolver(created, courses, emptyList(), times)
        assertEquals(
            "第1周周一与今日课程均不应被开学日期裁掉",
            setOf("周一首课", "今日课程"),
            resolver.week(1).map { it.course.courseName }.toSet(),
        )
        assertTrue(
            "今日课表应查到今日课程",
            resolver.day(today).any { it.course.courseName == "今日课程" },
        )
    }

    private fun noOpReminders() = Proxy.newProxyInstance(
        IAlarmScheduler::class.java.classLoader,
        arrayOf(IAlarmScheduler::class.java)
    ) { _, _, _ -> Unit } as IAlarmScheduler
}
