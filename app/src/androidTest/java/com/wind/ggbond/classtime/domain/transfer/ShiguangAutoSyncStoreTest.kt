package com.wind.ggbond.classtime.domain.transfer

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.shiguang.status
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate

class ShiguangAutoSyncStoreTest {
    @Test
    fun 教务同步撤销教务没有的本地调课() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        try {
            val scheduleId = db.scheduleDao().insertCurrentSchedule(testSchedule())
            val remote = course("线性代数", day = 1, start = 2, end = 3, weeks = listOf(1, 2, 3),
                teacher = "王老师", location = "A101", code = "MATH-101")
            val savedId = db.courseDao().insertCourse(remote.toEntity(scheduleId).copy(
                weekExpression = com.wind.ggbond.classtime.util.WeekParser.formatWeekList(remote.weeks),
            ))
            val sourceIds = store.sourceCourseIds(scheduleId, TimetableTransfer(courses = listOf(remote)))

            db.courseAdjustmentDao().insertAdjustment(CourseAdjustment(
                originalCourseId = savedId,
                scheduleId = scheduleId,
                originalWeekNumber = 3,
                originalDayOfWeek = 1,
                originalStartSection = 2,
                originalSectionCount = 2,
                newWeekNumber = 3,
                newDayOfWeek = 5,
                newStartSection = 1,
                newSectionCount = 2,
                reason = "手动调课",
            ))

            val result = store.applyAutoSync(scheduleId, TimetableTransfer(courses = listOf(remote)), sourceIds)

            assertEquals(0, result.added)
            assertEquals(0, result.updated)
            assertEquals(1, result.unchanged)
            assertEquals(1, result.reconciledAdjustments)
            assertEquals(0, result.unmatchedLocal)
            assertTrue(db.courseAdjustmentDao().getAdjustmentsByScheduleSync(scheduleId).isEmpty())
            assertTrue(result.status().contains("已按教务安排更新"))
            assertTrue(result.status() != "课表已是最新")
            val local = CourseAdjustment(originalCourseId = savedId, scheduleId = scheduleId,
                originalWeekNumber = 3, originalDayOfWeek = 1, originalStartSection = 2,
                originalSectionCount = 2, newWeekNumber = 3, newDayOfWeek = 5,
                newStartSection = 1, newSectionCount = 2, reason = "手动调课")
            db.courseAdjustmentDao().insertAdjustment(local)
            val official = TimetableTransfer(courses = listOf(remote.copy(extras = remote.extras!!.copy(
                adjustments = listOf(TransferAdjustment(3, 3, TransferSlot(4, 5, 6), "B202"))
            ))))
            val replaced = store.applyAutoSync(scheduleId, official, sourceIds)
            assertEquals(1, replaced.reconciledAdjustments)
            val saved = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(scheduleId).single()
            assertEquals(4, saved.newDayOfWeek)
            assertEquals(5, saved.newStartSection)
            assertEquals("B202", saved.newClassroom)
            assertEquals(0, store.applyAutoSync(scheduleId, official, replaced.sourceCourseIds).reconciledAdjustments)
        } finally {
            db.close()
        }
    }

    @Test
    fun 按来源课程更新时间并保留未匹配的本地课程() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        try {
            val scheduleId = db.scheduleDao().insertSchedule(testSchedule())
            val imported = course("线性代数", day = 1, start = 1, end = 2, weeks = listOf(1, 3, 5),
                teacher = "Teacher A", location = "A101", code = "MATH-101")
            val importedId = db.courseDao().insertCourse(imported.toEntity(scheduleId))
            val localId = db.courseDao().insertCourse(
                Course(courseName = "自选研讨", dayOfWeek = 4, startSection = 7, scheduleId = scheduleId)
            )
            val firstImport = TimetableTransfer(courses = listOf(imported))
            val sourceIds = store.sourceCourseIds(scheduleId, firstImport)
            assertEquals(importedId, sourceIds["code:math-101"])

            val moved = course("线性代数", day = 3, start = 5, end = 6, weeks = listOf(2, 4, 6),
                teacher = "Teacher B", location = "B202", code = "MATH-101")
            val result = store.applyAutoSync(scheduleId, TimetableTransfer(courses = listOf(moved)), sourceIds)

            assertEquals(0, result.added)
            assertEquals(1, result.updated)
            assertEquals(1, result.unmatchedLocal)
            assertEquals(importedId, result.sourceCourseIds["code:math-101"])
            val updated = requireNotNull(db.courseDao().getCourseById(importedId))
            assertEquals(3, updated.dayOfWeek)
            assertEquals(5, updated.startSection)
            assertEquals(2, updated.sectionCount)
            assertEquals(listOf(2, 4, 6), updated.weeks)
            assertEquals("Teacher B", updated.teacher)
            assertEquals("B202", updated.classroom)
            val savedCourses = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
            assertEquals(setOf(importedId, localId), savedCourses.map { it.id }.toSet())
            assertEquals("自选研讨", requireNotNull(db.courseDao().getCourseById(localId)).courseName)
        } finally {
            db.close()
        }
    }

    @Test
    fun 重复课程匹配有歧义时不覆盖旧课且空抓取不删除课程() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        try {
            val scheduleId = db.scheduleDao().insertSchedule(testSchedule())
            val duplicate = course("程序设计", day = 2, start = 3, end = 4, weeks = listOf(1, 2, 3),
                teacher = "Teacher C", location = "C303", code = "CS-201")
            val firstId = db.courseDao().insertCourse(duplicate.toEntity(scheduleId))
            val secondId = db.courseDao().insertCourse(duplicate.toEntity(scheduleId))
            val before = db.courseDao().getAllCoursesBySchedule(scheduleId).first()

            val result = store.applyAutoSync(
                scheduleId,
                TimetableTransfer(courses = listOf(duplicate, duplicate)),
                sourceCourseIds = emptyMap()
            )

            assertEquals("不确定来源时新增一条，不猜测覆盖哪条旧课", 1, result.added)
            assertEquals(0, result.updated)
            assertEquals(2, result.unmatchedLocal)
            val afterSync = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
            assertEquals(3, afterSync.size)
            assertTrue(afterSync.any { it.id == firstId })
            assertTrue(afterSync.any { it.id == secondId })
            before.forEach { oldCourse ->
                assertEquals(oldCourse, afterSync.single { it.id == oldCourse.id })
            }

            val emptyFetch = runCatching {
                store.applyAutoSync(scheduleId, TimetableTransfer(courses = emptyList()), result.sourceCourseIds)
            }
            assertTrue("空课表必须被拒绝，不能当作课程已全部删除", emptyFetch.isFailure)
            assertEquals(afterSync.map { it.id }.toSet(),
                db.courseDao().getAllCoursesBySchedule(scheduleId).first().map { it.id }.toSet())
        } finally {
            db.close()
        }
    }

    @Test
    fun 分段周次合并后的来源绑定可更新位置和缩短周次(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        try {
            val scheduleId = db.scheduleDao().insertCurrentSchedule(testSchedule())
            val first = course("大学英语", 1, 1, 2, listOf(1, 3), "王老师", "A101", "ENG-101")
                .let { it.copy(extras = it.extras!!.copy(exams = listOf(TransferExam(6, type = "期中")))) }
            val second = first.copy(weeks = listOf(5, 7),
                extras = first.extras!!.copy(exams = listOf(TransferExam(12, type = "期末"))))
            val initial = TimetableTransfer(courses = listOf(first, second))
            store.save(initial, createSchedule = false)
            val savedId = db.courseDao().getAllCoursesBySchedule(scheduleId).first().single().id
            val sourceIds = store.sourceCourseIds(scheduleId, initial)
            assertEquals(mapOf("code:eng-101" to savedId), sourceIds)

            val moved = TimetableTransfer(courses = listOf(
                first.copy(weeks = listOf(2), slot = TransferSlot(3, 5, 6)),
                second.copy(weeks = listOf(4), slot = TransferSlot(3, 5, 6))
            ))
            val result = store.applyAutoSync(scheduleId, moved, sourceIds)
            assertEquals(0, result.added)
            assertEquals(1, result.updated)
            assertEquals(0, result.unmatchedLocal)
            assertEquals(sourceIds, result.sourceCourseIds)
            val updated = db.courseDao().getAllCoursesBySchedule(scheduleId).first().single()
            assertEquals(savedId, updated.id)
            assertEquals(listOf(2, 4), updated.weeks)
            assertEquals(3, updated.dayOfWeek)
            assertEquals(5, updated.startSection)
            assertEquals(setOf(6, 12), db.examDao().getExamsByCourse(savedId).first().map { it.weekNumber }.toSet())

            val repeated = store.applyAutoSync(scheduleId, moved, result.sourceCourseIds)
            assertEquals(0, repeated.added)
            assertEquals(0, repeated.updated)
            assertEquals(1, repeated.unchanged)
            assertEquals(2, db.examDao().getExamsByCourse(savedId).first().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun 同步新分段课程只新增一行且各段附加数据都保留(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, db, noOpReminders(), BackgroundThemeManager(context))
        try {
            val scheduleId = db.scheduleDao().insertCurrentSchedule(testSchedule())
            val first = course("数据库", 2, 3, 4, listOf(1, 2), "陈老师", "A101", "CS-101")
                .let { it.copy(extras = it.extras!!.copy(exams = listOf(TransferExam(6, type = "期中")))) }
            val second = first.copy(weeks = listOf(3, 4),
                details = TransferDetails(location = "B202"),
                extras = first.extras!!.copy(exams = listOf(TransferExam(12, type = "期末"))))
            val transfer = TimetableTransfer(courses = listOf(first, second))
            val result = store.applyAutoSync(scheduleId, transfer, emptyMap())
            assertEquals(1, result.added)
            val saved = db.courseDao().getAllCoursesBySchedule(scheduleId).first().single()
            assertEquals(listOf(1, 2, 3, 4), saved.weeks)
            assertEquals("陈老师", saved.teacher)
            assertEquals("B202", saved.classroom)
            assertEquals(2, db.examDao().getExamsByCourse(saved.id).first().size)
            assertEquals(mapOf("code:cs-101" to saved.id), result.sourceCourseIds)

            val repeated = store.applyAutoSync(scheduleId, transfer, result.sourceCourseIds)
            assertEquals(0, repeated.added)
            assertEquals(1, repeated.unchanged)
            assertEquals(1, db.courseDao().getAllCoursesBySchedule(scheduleId).first().size)
        } finally {
            db.close()
        }
    }

    private fun testSchedule() = Schedule(
        name = "同步测试课表",
        startDate = LocalDate.of(2026, 9, 1),
        endDate = LocalDate.of(2027, 1, 31),
        totalWeeks = 20,
        isCurrent = true
    )

    private fun noOpReminders() = Proxy.newProxyInstance(
        IAlarmScheduler::class.java.classLoader,
        arrayOf(IAlarmScheduler::class.java)
    ) { _, _, _ -> Unit } as IAlarmScheduler

    private fun course(
        name: String,
        day: Int,
        start: Int,
        end: Int,
        weeks: List<Int>,
        teacher: String,
        location: String,
        code: String
    ) = TransferCourse(
        name = name,
        weeks = weeks,
        slot = TransferSlot(day, start, end),
        details = TransferDetails(teacher = teacher, location = location),
        extras = TransferExtras(courseCode = code)
    )

    private fun TransferCourse.toEntity(scheduleId: Long) = Course(
        courseName = name,
        teacher = details?.teacher.orEmpty(),
        classroom = details?.location.orEmpty(),
        dayOfWeek = slot.day,
        startSection = requireNotNull(slot.startSection),
        sectionCount = requireNotNull(slot.endSection) - requireNotNull(slot.startSection) + 1,
        weeks = weeks,
        scheduleId = scheduleId,
        courseCode = extras?.courseCode.orEmpty()
    )
}
