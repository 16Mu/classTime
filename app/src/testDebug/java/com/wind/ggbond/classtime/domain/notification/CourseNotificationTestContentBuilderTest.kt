package com.wind.ggbond.classtime.domain.notification

import com.wind.ggbond.classtime.data.local.entity.Course
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CourseNotificationTestContentBuilderTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val monday = LocalDate.of(2026, 9, 7)

    private fun epoch(date: LocalDate, hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `buildTestContent produces valid ordinary and live NotificationContent for START, END, and NEXT`() {
        val math = Course(
            id = 42L,
            courseName = "数据结构",
            classroom = "理教204",
            dayOfWeek = 1,
            startSection = 3,
            sectionCount = 2,
            weeks = listOf(1),
            scheduleId = 1L,
        )
        val now = epoch(monday, 12, 0)

        // Ordinary mode
        val ordStart = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.START, now, liveActive = false)
        assertEquals(CourseNotificationSources.REMINDER, ordStart.sourceId)
        assertEquals("test:42:START", ordStart.eventId)
        assertEquals("数据结构", ordStart.title)
        assertEquals("理教204 · 第3–4节", ordStart.body)
        assertEquals(NotificationStatus.UPCOMING, ordStart.status)
        assertEquals(NotificationLifecycle.ONE_SHOT, ordStart.lifecycle)
        assertEquals(NotificationDestination.CourseDetail(42L), ordStart.destination)
        assertEquals(now, ordStart.countdownTargetMillis)
        assertNull(ordStart.dedupKey)

        val ordEnd = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.END, now, liveActive = false)
        assertEquals("test:42:END", ordEnd.eventId)
        assertEquals("即将下课 · 数据结构", ordEnd.title)
        assertEquals(NotificationStatus.ENDING_SOON, ordEnd.status)
        assertEquals(now + 10 * 60_000L, ordEnd.countdownTargetMillis)

        val ordNext = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.NEXT, now, liveActive = false)
        assertEquals("test:42:NEXT", ordNext.eventId)
        assertEquals("下节课 · 数据结构", ordNext.title)
        assertEquals(NotificationStatus.NEXT_UP, ordNext.status)
        assertEquals(now, ordNext.countdownTargetMillis)

        // Live mode
        val liveStart = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.START, now, liveActive = true)
        assertEquals(CourseNotificationSources.LIVE, liveStart.sourceId)
        assertEquals("test:42:START", liveStart.eventId)
        assertEquals("数据结构", liveStart.title)
        assertEquals("理教204 · 距上课", liveStart.body)
        assertEquals(NotificationStatus.UPCOMING, liveStart.status)
        assertEquals(NotificationLifecycle.ONGOING_LIVE, liveStart.lifecycle)
        assertEquals(now + 5 * 60_000L, liveStart.startMillis)
        assertEquals(now + 10 * 60_000L, liveStart.endMillis)
        assertEquals(liveStart.startMillis, liveStart.countdownTargetMillis)
        assertEquals(NotificationDestination.CourseDetail(42L), liveStart.destination)
        assertNull(liveStart.dedupKey)

        val liveNext = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.NEXT, now, liveActive = true)
        assertEquals(NotificationStatus.UPCOMING, liveNext.status)
        assertEquals(liveNext.startMillis, liveNext.countdownTargetMillis)

        val liveEnd = CourseNotificationTestContentBuilder.buildTestContent(math, CourseReminderKind.END, now, liveActive = true)
        assertEquals(CourseNotificationSources.LIVE, liveEnd.sourceId)
        assertEquals("test:42:END", liveEnd.eventId)
        assertEquals("理教204 · 上课中 · 距下课", liveEnd.body)
        assertEquals(NotificationStatus.ONGOING, liveEnd.status)
        assertEquals(now - 60_000L, liveEnd.startMillis)
        assertEquals(now + 10 * 60_000L, liveEnd.endMillis)
        assertEquals(liveEnd.endMillis, liveEnd.countdownTargetMillis)
    }
}
