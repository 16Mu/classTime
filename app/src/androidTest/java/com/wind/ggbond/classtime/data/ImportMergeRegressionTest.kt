package com.wind.ggbond.classtime.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import java.time.LocalDate
import java.time.LocalTime

/**
 * P0 导入回归：重复导入不产生重复课程、调课原周次越界仍可导入。
 */
class ImportMergeRegressionTest {
    private lateinit var db: CourseDatabase
    private lateinit var store: TimetableTransferStore

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        // 导入会触发提醒重排，这里用空实现隔离。
        val reminders = Proxy.newProxyInstance(IAlarmScheduler::class.java.classLoader,
            arrayOf(IAlarmScheduler::class.java)) { _, _, _ -> Unit } as IAlarmScheduler
        store = TimetableTransferStore(context, db, reminders, BackgroundThemeManager(context))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun seedSchedule(): Long {
        val start = LocalDate.of(2026, 12, 7)
        val id = db.scheduleDao().insertCurrentSchedule(
            Schedule(name = "导入回归", startDate = start, endDate = start.plusWeeks(20), totalWeeks = 20)
        )
        db.classTimeDao().insertClassTimes(listOf(
            ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
            ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
        ))
        return id
    }

    @Test
    fun 同一课程改周次后重复导入不会产生第二条() = runBlocking {
        val scheduleId = seedSchedule()
        val first = TimetableJson.decode("""
            {"courses":[{"name":"高等数学","weeks":[1,2,3,4,5,6,7,8],"slot":{"day":1,"startSection":1,"endSection":2},
              "details":{"teacher":"张三","location":"教A101"}}]}
        """.trimIndent())
        store.save(first, createSchedule = false)
        assertEquals(1, db.courseDao().getAllCoursesBySchedule(scheduleId).first().size)

        // 只把周次改成 1..16，其余不变。
        val second = TimetableJson.decode("""
            {"courses":[{"name":"高等数学","weeks":[1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16],
              "slot":{"day":1,"startSection":1,"endSection":2},
              "details":{"teacher":"张三","location":"教A101"}}]}
        """.trimIndent())
        store.save(second, createSchedule = false)

        val rows = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
        assertEquals("重复导入后仍应只有一门课", 1, rows.size)
        assertEquals((1..16).toList(), rows.single().weeks)
    }

    @Test
    fun 同一批次内同课不同周段合并为一条并保留全部周次() = runBlocking {
        val scheduleId = seedSchedule()
        val transfer = TimetableJson.decode("""
            {"courses":[
              {"name":"大学英语","weeks":[1,2,3],"slot":{"day":2,"startSection":1,"endSection":2}},
              {"name":"大学英语","weeks":[4,5,6],"slot":{"day":2,"startSection":1,"endSection":2}}
            ]}
        """.trimIndent())
        store.save(transfer, createSchedule = false)

        val rows = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
        assertEquals("同课不同周段应合并成一条", 1, rows.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), rows.single().weeks)
    }

    @Test
    fun 调课原周次不在课程周次内仍能整包导入() = runBlocking {
        val scheduleId = seedSchedule()
        // 课程周次 2..3，但调课记录来自第 1 周：旧实现会整包抛异常。
        val transfer = TimetableJson.decode("""
            {"courses":[{"name":"数据结构","weeks":[2,3],"slot":{"day":1,"startSection":1},
              "extras":{"adjustments":[{"fromWeek":1,"toWeek":5,"slot":{"day":3,"startSection":1}}]}}]}
        """.trimIndent())
        store.save(transfer, createSchedule = false)

        val rows = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
        assertEquals(1, rows.size)
        val adjustments = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(scheduleId)
        assertEquals("调课记录应保留", 1, adjustments.size)
        assertEquals(1, adjustments.single().originalWeekNumber)
        assertTrue("课程周次不被调课记录污染", rows.single().weeks.containsAll(listOf(2, 3)))
    }
}
