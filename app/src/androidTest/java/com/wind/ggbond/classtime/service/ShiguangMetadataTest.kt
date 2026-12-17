package com.wind.ggbond.classtime.service

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.domain.transfer.*
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.*

class ShiguangMetadataTest {
    @Test fun 新建及合并完整保存日期作息且不影响共享旧配置() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val reminders = Proxy.newProxyInstance(IAlarmScheduler::class.java.classLoader, arrayOf(IAlarmScheduler::class.java)) { _, _, _ -> Unit } as IAlarmScheduler
        val store = TimetableTransferStore(context, db, reminders, BackgroundThemeManager(context))
        try {
            val start = LocalDate.of(2026, 9, 1)
            val existing = db.scheduleDao().insertSchedule(Schedule(name = "已有课表", startDate = start, endDate = start.plusWeeks(20), isCurrent = true))
            db.classTimeDao().insertClassTime(ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)))
            db.courseDao().insertCourse(Course(scheduleId = existing, courseName = "原课程", weeks = listOf(1), dayOfWeek = 1, startSection = 1))
            assertTrue(store.target().hasCourses)
            val imported = TimetableJson.decode("""{"schedule":{"name":"学校课表","semesterStartDate":"2026-12-07","semesterTotalWeeks":18},
                "classTimes":[{"number":1,"startTime":"09:00","endTime":"09:45"}],
                "datedTimeSlots":[{"startDate":"2026-12-07","endDate":"2026-12-13","timeSlots":[{"number":1,"startTime":"10:00","endTime":"10:45"}]}],
                "courses":[{"name":"导入课程","weeks":[1,2],"slot":{"day":1,"startSection":1,"endSection":1}}]}""")
            assertEquals(1, store.save(imported, TimetableTransferStore.ImportOptions(true)))
            val created = db.scheduleDao().getCurrentSchedule()!!
            assertNotEquals(existing, created.id)
            assertEquals(LocalDate.of(2026, 12, 7), created.startDate)
            assertEquals(18, created.totalWeeks)
            val times = db.classTimeDao().getClassTimesByConfigSync(created.classTimeConfigName)
            val resolver = TimetableResolver(created, db.courseDao().getAllCoursesBySchedule(created.id).first(), emptyList(), times)
            assertEquals(LocalTime.of(10, 0), resolver.day(created.startDate).single().timing.start)
            assertEquals(LocalTime.of(9, 0), resolver.day(created.startDate.plusWeeks(1)).single().timing.start)
            assertEquals(LocalTime.of(8, 0), db.classTimeDao().getClassTimesByConfigSync("default").single().startTime)

            db.scheduleDao().switchCurrentSchedule(existing)
            store.save(imported, TimetableTransferStore.ImportOptions(false))
            assertEquals(start, db.scheduleDao().getCurrentSchedule()!!.startDate)
            assertEquals("default", db.scheduleDao().getCurrentSchedule()!!.classTimeConfigName)
            store.save(imported, TimetableTransferStore.ImportOptions(false, syncSemester = true, syncTimes = true))
            val merged = db.scheduleDao().getCurrentSchedule()!!
            assertEquals(created.startDate, merged.startDate)
            assertEquals(2, db.courseDao().getAllCoursesBySchedule(existing).first().size)
            assertEquals(LocalTime.of(9, 0), db.classTimeDao().getClassTimesByConfigSync(merged.classTimeConfigName).single().startTime)
            assertEquals(LocalTime.of(8, 0), db.classTimeDao().getClassTimesByConfigSync("default").single().startTime)
            val oldCount = db.scheduleDao().getAllSchedulesList().size
            val invalid = imported.copy(classTimes = listOf(TransferTimeSlot(1, "不是时间", "10:00")))
            assertTrue(runCatching { store.save(invalid, true) }.isFailure)
            assertEquals("失败应回滚新建课表", oldCount, db.scheduleDao().getAllSchedulesList().size)
        } finally { db.close() }
    }
}
