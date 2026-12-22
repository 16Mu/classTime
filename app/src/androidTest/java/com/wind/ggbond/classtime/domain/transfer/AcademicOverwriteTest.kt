package com.wind.ggbond.classtime.domain.transfer

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

class AcademicOverwriteTest {
    private lateinit var db: CourseDatabase
    private lateinit var store: TimetableTransferStore
    private lateinit var target: TimetableTransferStore.ImportTarget
    private val options = TimetableTransferStore.ImportOptions(false, syncSemester = true, syncTimes = true)
    private val incoming = TimetableTransfer(
        courses = listOf(TransferCourse("数学", listOf(1, 3), TransferSlot(1, 1, 2))),
        schedule = TransferSchedule(name = "新学期", totalWeeks = 16),
        classTimes = listOf(TransferTimeSlot(1, "08:30", "09:15"), TransferTimeSlot(2, "09:25", "10:10"))
    )
    private var other = 0L

    @Before fun prepare(): Unit = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val alarms = Proxy.newProxyInstance(IAlarmScheduler::class.java.classLoader,
            arrayOf(IAlarmScheduler::class.java)) { _, _, _ -> Unit } as IAlarmScheduler
        store = TimetableTransferStore(context, db, alarms, BackgroundThemeManager(context))
        other = db.scheduleDao().insertSchedule(Schedule(name = "另一张课表"))
        db.courseDao().insertCourse(Course(courseName = "英语", dayOfWeek = 4, startSection = 1, scheduleId = other))
        db.scheduleDao().insertCurrentSchedule(Schedule(name = "我的课表", totalWeeks = 24))
        store.save(TimetableTransfer(courses = listOf(
            TransferCourse("数学", listOf(22), TransferSlot(1, 1, 2), details = TransferDetails(teacher = "旧教师"),
                extras = TransferExtras(exams = listOf(TransferExam(22)),
                    adjustments = listOf(TransferAdjustment(22, 23, TransferSlot(2, 3, 4))))),
            TransferCourse("旧课程", listOf(1), TransferSlot(5, 3, 4))
        )), false)
        target = store.target()
    }

    @After fun close() { db.close() }

    @Test fun 覆盖清除旧安排保留课表身份且下次同步仍命中新课程(): Unit = runBlocking {
        val saved = store.saveAcademic(incoming, options, target)
        assertEquals(target.schedule!!.id, saved.scheduleId)
        assertEquals(1, saved.count)
        val current = store.target()
        assertEquals("我的课表", current.schedule!!.name)
        assertEquals(16, current.schedule!!.totalWeeks)
        assertEquals(incoming.classTimes, current.times)
        val row = db.courseDao().getAllCoursesBySchedule(saved.scheduleId).first().single()
        assertEquals("", row.teacher)
        assertEquals(listOf(1, 3), row.weeks)
        assertEquals(row.id, saved.sourceCourseIds["name:数学"])
        assertTrue(db.examDao().getAllExams().first().isEmpty())
        assertTrue(db.courseAdjustmentDao().getAdjustmentsByScheduleSync(saved.scheduleId).isEmpty())
        assertEquals("英语", db.courseDao().getAllCoursesBySchedule(other).first().single().courseName)
        val next = incoming.copy(courses = listOf(incoming.courses.single().copy(weeks = listOf(2))))
        val sync = store.applyAutoSync(saved.scheduleId, next, saved.sourceCourseIds)
        assertEquals(0, sync.added)
        assertEquals(listOf(2), db.courseDao().getCourseById(row.id)!!.weeks)
    }

    @Test fun 空抓取及写入中途失败均保留旧课程与作息(): Unit = runBlocking {
        val before = store.read()
        val invalid = incoming.courses + TransferCourse("无效课程", listOf(1), TransferSlot(2, 4, 3))
        for (rows in listOf(emptyList(), invalid)) {
            val error = runCatching { store.saveAcademic(incoming.copy(courses = rows), options, target) }.exceptionOrNull()
            assertTrue("应拒绝空课表或非法节次", error is IllegalArgumentException)
            assertEquals(before, store.read())
            assertEquals(target, store.target())
        }
    }

    @Test fun 预览后切换课表不误删任何一张(): Unit = runBlocking {
        val before = store.read()
        db.scheduleDao().switchCurrentSchedule(other)
        assertTrue(runCatching { store.saveAcademic(incoming, options, target) }.isFailure)
        assertEquals(before, store.read(target.schedule!!.id))
        assertEquals("英语", store.read().courses.single().name)
    }

    @Test fun 新建和覆盖不勾选作息时分别遵守各自选项(): Unit = runBlocking {
        val saved = store.saveAcademic(incoming, TimetableTransferStore.ImportOptions(false), target)
        assertEquals(target.schedule!!.id, saved.scheduleId)
        assertEquals(target.times, store.target().times)
        assertEquals(24, store.target().schedule!!.totalWeeks)
        val created = store.saveAcademic(incoming, TimetableTransferStore.ImportOptions(true), store.target())
        assertNotEquals(saved.scheduleId, created.scheduleId)
        assertEquals(created.scheduleId, store.target().schedule!!.id)
        assertEquals("数学", store.read(saved.scheduleId).courses.single().name)
    }
}
