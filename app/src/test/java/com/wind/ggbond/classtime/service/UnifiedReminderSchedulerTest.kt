package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import com.wind.ggbond.classtime.data.local.dao.ReminderDao
import com.wind.ggbond.classtime.data.local.dao.ScheduleDao
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.Kind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class UnifiedReminderSchedulerTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val monday = LocalDate.of(2026, 9, 7)
    private val schedule = Schedule(id = 1, name = "测试课表", startDate = monday, totalWeeks = 2)
    private val course = Course(id = 1, courseName = "高等数学", dayOfWeek = 1, startSection = 1,
        sectionCount = 2, weeks = listOf(1), reminderMinutes = 10, reminderEnabled = true)
    private val times = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
        ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45))
    )

    @Test
    fun `上课与下课按节次和提前时间生成提醒`() {
        val rows = CourseReminderTimeline.create(schedule, listOf(course), emptyList(), times, epoch(monday, 7, 0), zone)
        assertEquals(listOf(Kind.START, Kind.END), rows.map(CourseReminderTimeline::kind))
        assertEquals(listOf(epoch(monday, 7, 50), epoch(monday, 9, 39)), rows.map { it.triggerTime })
    }

    @Test
    fun `跨周调课移除原课次并按目标周次生成提醒`() {
        val moved = CourseAdjustment(originalCourseId = 1, scheduleId = 1, originalWeekNumber = 1,
            originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 2,
            newWeekNumber = 2, newDayOfWeek = 2, newStartSection = 2, newSectionCount = 2)
        val rows = CourseReminderTimeline.create(schedule, listOf(course), listOf(moved), times, epoch(monday, 7, 0), zone)
        assertEquals(listOf(2, 2), rows.map { it.weekNumber })
        assertEquals(listOf(2, 2), rows.map { it.dayOfWeek })
        assertEquals(epoch(monday.plusDays(8), 8, 45), rows.first().triggerTime)
        assertEquals(epoch(monday.plusDays(8), 10, 44), rows.last().triggerTime)
    }

    @Test
    fun `同日紧邻的下一门课在下课前提醒`() {
        val next = course.copy(id = 2, courseName = "大学物理", startSection = 3, sectionCount = 1)
        val rows = CourseReminderTimeline.create(schedule, listOf(course, next), emptyList(), times, epoch(monday, 7, 0), zone)
        val notice = rows.single { CourseReminderTimeline.kind(it) == Kind.NEXT }
        assertEquals(2L, notice.courseId)
        assertEquals(epoch(monday, 9, 39), notice.triggerTime)
    }

    @Test
    fun `禁用课程与已经下课的课程不安排提醒`() {
        assertTrue(CourseReminderTimeline.create(schedule, listOf(course.copy(reminderEnabled = false)),
            emptyList(), times, epoch(monday, 7, 0), zone).isEmpty())
        assertTrue(CourseReminderTimeline.create(schedule, listOf(course), emptyList(), times,
            epoch(monday, 10, 0), zone).isEmpty())
    }

    @Test
    fun `未来提醒查询维持一小时窗口`() = runTest {
        val context = mockk<Context>()
        val db = mockk<CourseDatabase>()
        val dao = mockk<ReminderDao>()
        every { context.getSystemService(AlarmManager::class.java) } returns mockk<AlarmManager>()
        every { context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE) } returns mockk<SharedPreferences>()
        every { db.reminderDao() } returns dao
        coEvery { dao.getRemindersInTimeRange(any(), any()) } returns emptyList()
        val scheduler = UnifiedReminderScheduler(context, db, mockk<SettingsRepository>(), mockk<ReminderAlarmManager>())
        scheduler.getUpcomingReminders()
        val start = slot<Long>()
        val end = slot<Long>()
        coVerify(exactly = 1) { dao.getRemindersInTimeRange(capture(start), capture(end)) }
        assertEquals(3_600_000L, end.captured - start.captured)
    }

    @Test
    fun `闹钟迟到时仍从计划触发点查询待投递提醒`() = runTest {
        val trigger = 1_700_000_000_000L
        val context = mockk<Context>(relaxed = true)
        val db = mockk<CourseDatabase>(relaxed = true)
        val dao = mockk<ReminderDao>(relaxed = true)
        val scheduleDao = mockk<ScheduleDao>(relaxed = true)
        val settings = mockk<SettingsRepository>(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { context.getSystemService(AlarmManager::class.java) } returns mockk(relaxed = true)
        every { context.getSystemService(NotificationManager::class.java) } returns mockk(relaxed = true)
        every { context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE) } returns prefs
        every { prefs.edit() } returns editor
        every { prefs.getLong("due", 0) } returns trigger
        coEvery { settings.isReminderEnabled() } returns true
        every { db.reminderDao() } returns dao
        every { db.scheduleDao() } returns scheduleDao
        coEvery { scheduleDao.getCurrentSchedule() } returns schedule
        coEvery { dao.getDueReminders(any(), any()) } returns emptyList()
        val scheduler = UnifiedReminderScheduler(context, db, settings, mockk(relaxed = true))

        scheduler.deliver(trigger)

        val start = slot<Long>()
        coVerify(exactly = 1) { dao.getDueReminders(capture(start), any()) }
        assertEquals(trigger, start.captured)
    }

    @Test
    fun `单次删除会记录被抑制的提醒请求`() = runTest {
        val reminder = Reminder(id = 7, courseId = 1, weekNumber = 1, dayOfWeek = 1,
            triggerTime = 1_700_000_050_000L, workRequestId = "timeline:START:1:1700000000000")
        val context = mockk<Context>(relaxed = true)
        val db = mockk<CourseDatabase>(relaxed = true)
        val dao = mockk<ReminderDao>(relaxed = true)
        val settings = mockk<SettingsRepository>(relaxed = true)
        val prefs = mockk<SharedPreferences>(relaxed = true)
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { context.getSystemService(AlarmManager::class.java) } returns mockk(relaxed = true)
        every { context.getSystemService(NotificationManager::class.java) } returns mockk(relaxed = true)
        every { context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE) } returns prefs
        every { prefs.edit() } returns editor
        every { prefs.getStringSet("suppressed", emptySet()) } returns mutableSetOf()
        val saved = mutableListOf<Set<String>>()
        every { editor.putStringSet("suppressed", capture(saved)) } returns editor
        coEvery { settings.isReminderEnabled() } returns false
        every { db.reminderDao() } returns dao
        val scheduler = UnifiedReminderScheduler(context, db, settings, mockk(relaxed = true))

        scheduler.deleteSingleReminder(reminder)

        coVerify(exactly = 1) { dao.deleteReminder(reminder) }
        assertTrue(reminder.workRequestId in saved.single())
    }

    private fun epoch(date: LocalDate, hour: Int, minute: Int) = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
}
