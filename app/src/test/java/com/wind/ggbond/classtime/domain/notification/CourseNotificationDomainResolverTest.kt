package com.wind.ggbond.classtime.domain.notification

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.DatedTimeSlots
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TransferTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class CourseNotificationDomainResolverTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val monday: LocalDate = LocalDate.of(2026, 12, 7)

    private val defaultSchedule = Schedule(
        id = 1L,
        name = "2026秋",
        startDate = monday,
        endDate = monday.plusWeeks(20).minusDays(1),
        totalWeeks = 20,
        isCurrent = true,
    )

    private val standardTimes: List<ClassTime> = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
        ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)),
        ClassTime(sectionNumber = 4, startTime = LocalTime.of(10, 55), endTime = LocalTime.of(11, 40)),
        ClassTime(sectionNumber = 5, startTime = LocalTime.of(14, 0), endTime = LocalTime.of(14, 45)),
        ClassTime(sectionNumber = 6, startTime = LocalTime.of(14, 55), endTime = LocalTime.of(15, 40)),
        ClassTime(sectionNumber = 7, startTime = LocalTime.of(16, 0), endTime = LocalTime.of(16, 45)),
        ClassTime(sectionNumber = 8, startTime = LocalTime.of(16, 55), endTime = LocalTime.of(17, 40)),
        ClassTime(sectionNumber = 9, startTime = LocalTime.of(18, 40), endTime = LocalTime.of(19, 25)),
        ClassTime(sectionNumber = 10, startTime = LocalTime.of(19, 35), endTime = LocalTime.of(20, 20)),
        ClassTime(sectionNumber = 11, startTime = LocalTime.of(20, 30), endTime = LocalTime.of(21, 15)),
        ClassTime(sectionNumber = 12, startTime = LocalTime.of(21, 25), endTime = LocalTime.of(22, 10)),
    )

    private fun epoch(
        date: LocalDate,
        hour: Int,
        minute: Int,
        second: Int = 0,
        zoneId: ZoneId = zone,
    ): Long = date.atTime(hour, minute, second).atZone(zoneId).toInstant().toEpochMilli()

    private fun course(
        id: Long = 1L,
        scheduleId: Long = defaultSchedule.id,
        name: String = "高等数学",
        classroom: String = "教A101",
        dayOfWeek: Int = 1,
        startSection: Int = 1,
        sectionCount: Int = 2,
        weeks: List<Int> = listOf(1),
        customStartTime: LocalTime? = null,
        customEndTime: LocalTime? = null,
    ) = Course(
        id = id,
        scheduleId = scheduleId,
        courseName = name,
        classroom = classroom,
        dayOfWeek = dayOfWeek,
        startSection = startSection,
        sectionCount = sectionCount,
        weeks = weeks,
        customStartTime = customStartTime,
        customEndTime = customEndTime,
    )

    private fun evaluate(
        courses: List<Course>,
        nowMillis: Long,
        schedule: Schedule = defaultSchedule,
        adjustments: List<CourseAdjustment> = emptyList(),
        baseTimes: List<ClassTime> = standardTimes,
        leadMinutes: Int = 10,
        liveSupported: Boolean = true,
        notificationsEnabled: Boolean = true,
        zoneId: ZoneId = zone,
    ): Pair<NotificationSourceEvaluation, NotificationSourceEvaluation> {
        val evals = CourseNotificationDomainResolver.evaluate(
            snapshot = TimetableSnapshot(
                schedule = schedule,
                courses = courses,
                adjustments = adjustments,
                baseTimes = baseTimes,
            ),
            nowMillis = nowMillis,
            zone = zoneId,
            policy = CourseNotificationPolicy(
                enabled = true,
                leadMinutes = leadMinutes,
                headsUpEnabled = true,
            ),
            capabilities = NotificationCapabilities(
                notificationsEnabled = notificationsEnabled,
                liveSupported = liveSupported,
            ),
        )
        val reminder = evals.single { it.sourceId == CourseNotificationSources.REMINDER }
        val live = evals.single { it.sourceId == CourseNotificationSources.LIVE }
        return reminder to live
    }

    @Test
    fun `global lead minutes controls START and LIVE pre-class window while END and NEXT remain fixed 1-minute rules`() {
        assertEquals(DayOfWeek.MONDAY, monday.dayOfWeek)
        val first = course(id = 1L, name = "高等数学", classroom = "A101", startSection = 1, sectionCount = 2)
        val second = course(id = 2L, name = "大学英语", classroom = "B202", startSection = 3, sectionCount = 2)
        val afternoon = course(id = 3L, name = "操作系统", classroom = "C303", startSection = 5, sectionCount = 2)

        val (reminder, liveBeforeLead) = evaluate(
            courses = listOf(first, second, afternoon),
            nowMillis = epoch(monday, 7, 44, 59),
            leadMinutes = 15,
        )

        val byId = reminder.oneShotEvents.associateBy { it.content.eventId }

        val firstStart = requireNotNull(byId["1:1:1:START"])
        assertEquals(epoch(monday, 7, 45), firstStart.triggerAtMillis)
        assertEquals(epoch(monday, 8, 0), firstStart.fireUntilMillis)
        assertEquals(epoch(monday, 9, 40), firstStart.retainUntilMillis)
        assertEquals("高等数学", firstStart.content.title)
        assertEquals("A101 · 第1–2节", firstStart.content.body)
        assertEquals(NotificationStatus.UPCOMING, firstStart.content.status)
        assertEquals("1:1:1:START", firstStart.content.dedupKey)
        assertEquals(NotificationDestination.CourseDetail(1L), firstStart.content.destination)

        val firstEnd = requireNotNull(byId["1:1:1:END"])
        assertEquals(epoch(monday, 9, 39), firstEnd.triggerAtMillis)
        assertEquals(epoch(monday, 9, 40), firstEnd.fireUntilMillis)
        assertEquals(NotificationStatus.ENDING_SOON, firstEnd.content.status)
        assertEquals("即将下课 · 高等数学", firstEnd.content.title)
        assertNull(firstEnd.content.dedupKey)

        // sec 1-2 (endSection = 2) -> sec 3-4 (20 min gap < 1h): emits NEXT for course 2 at 09:39
        val secondNext = requireNotNull(byId["1:2:1:NEXT"])
        assertEquals(epoch(monday, 9, 39), secondNext.triggerAtMillis)
        assertEquals(epoch(monday, 10, 0), secondNext.fireUntilMillis)
        assertEquals(epoch(monday, 11, 40), secondNext.retainUntilMillis)
        assertEquals("下节课 · 大学英语", secondNext.content.title)
        assertEquals("B202 · 第3–4节", secondNext.content.body)
        assertEquals(NotificationStatus.NEXT_UP, secondNext.content.status)
        assertEquals(NotificationDestination.CourseDetail(2L), secondNext.content.destination)
        assertNull(secondNext.content.dedupKey)

        // sec 3-4 ends 11:40 -> sec 5-6 starts 14:00 (gap 140 min >= 1h): NO NEXT event for course 3
        assertNull(byId["1:3:1:NEXT"])

        // LIVE pre-class window respects global leadMinutes = 15 (07:45)
        assertNull(liveBeforeLead.activeLive)
        assertEquals(epoch(monday, 7, 45), liveBeforeLead.nextEvaluationMillis)

        val (_, liveAtLead) = evaluate(
            courses = listOf(first, second, afternoon),
            nowMillis = epoch(monday, 7, 45, 0),
            leadMinutes = 15,
        )
        val liveContent = requireNotNull(liveAtLead.activeLive)
        assertEquals("1:1:1:LIVE", liveContent.eventId)
        assertEquals(NotificationStatus.UPCOMING, liveContent.status)
        assertEquals(epoch(monday, 8, 0), liveContent.countdownTargetMillis)
        assertEquals("A101 · 距上课", liveContent.body)
        assertEquals(setOf("1:1:1:START"), liveAtLead.suppressedDedupKeys)
        assertEquals(epoch(monday, 8, 0), liveAtLead.nextEvaluationMillis)
    }

    @Test
    fun `NEXT reminder enforces even end sections, contiguity, and strictly under one hour gap`() {
        // Odd end section (1 -> 2, gap 10m): no NEXT
        val oddFirst = course(id = 1L, name = "单节", startSection = 1, sectionCount = 1)
        val afterOdd = course(id = 2L, name = "第二节", startSection = 2, sectionCount = 1)

        // Non-contiguous section (endSection = 2 -> startSection = 4 with custom time 09:50): no NEXT
        val sec12 = course(id = 3L, name = "一二节", dayOfWeek = 2, startSection = 1, sectionCount = 2)
        val nonContiguous = course(
            id = 4L,
            name = "跳节课",
            dayOfWeek = 2,
            startSection = 4,
            sectionCount = 1,
            customStartTime = LocalTime.of(9, 50),
            customEndTime = LocalTime.of(10, 35),
        )

        // Exact 60 min gap (endSection = 8 ends 17:40 -> startSection = 9 starts 18:40): strictly < 1h so NO NEXT
        val sec78 = course(id = 5L, name = "七八节", dayOfWeek = 3, startSection = 7, sectionCount = 2)
        val exactHourLater = course(id = 6L, name = "整点晚课", dayOfWeek = 3, startSection = 9, sectionCount = 2)

        // 59 min gap (endSection = 8 ends 17:40 -> startSection = 9 starts 18:39): qualifies for NEXT
        val sec78Day4 = course(id = 7L, name = "周四七八", dayOfWeek = 4, startSection = 7, sectionCount = 2)
        val fiftyNineMinLater = course(
            id = 8L,
            name = "五十九分晚课",
            dayOfWeek = 4,
            startSection = 9,
            sectionCount = 2,
            customStartTime = LocalTime.of(18, 39),
            customEndTime = LocalTime.of(20, 20),
        )

        // End section 10 -> 11 (10 min gap): qualifies for NEXT
        val sec910 = course(id = 9L, name = "九十节", dayOfWeek = 5, startSection = 9, sectionCount = 2)
        val sec1112 = course(id = 10L, name = "十一二节", dayOfWeek = 5, startSection = 11, sectionCount = 2)

        val (reminder, _) = evaluate(
            courses = listOf(
                oddFirst, afterOdd,
                sec12, nonContiguous,
                sec78, exactHourLater,
                sec78Day4, fiftyNineMinLater,
                sec910, sec1112,
            ),
            nowMillis = epoch(monday, 7, 0),
        )

        val nextIds = reminder.oneShotEvents
            .filter { it.content.status == NotificationStatus.NEXT_UP }
            .map { it.content.eventId }
            .toSet()

        assertEquals(setOf("1:8:1:NEXT", "1:10:1:NEXT"), nextIds)
    }

    @Test
    fun `zero and negative lead minutes set START fireUntil to the start boundary and start LIVE at class start`() {
        val math = course(id = 1L, startSection = 1, sectionCount = 2)

        for (rawLead in listOf(0, -15)) {
            val (reminderBefore, liveBefore) = evaluate(
                courses = listOf(math),
                nowMillis = epoch(monday, 7, 59, 59),
                leadMinutes = rawLead,
            )
            val startEvent = reminderBefore.oneShotEvents.single { it.content.eventId == "1:1:1:START" }
            assertEquals(epoch(monday, 8, 0), startEvent.triggerAtMillis)
            assertEquals(epoch(monday, 8, 0) + 1L, startEvent.fireUntilMillis)
            assertEquals(epoch(monday, 9, 40), startEvent.retainUntilMillis)
            assertEquals(epoch(monday, 8, 0), reminderBefore.nextEvaluationMillis)
            assertNull(liveBefore.activeLive)
            assertEquals(epoch(monday, 8, 0), liveBefore.nextEvaluationMillis)

            val (_, liveAtStart) = evaluate(
                courses = listOf(math),
                nowMillis = epoch(monday, 8, 0, 0),
                leadMinutes = rawLead,
            )
            val active = requireNotNull(liveAtStart.activeLive)
            assertEquals("1:1:1:LIVE", active.eventId)
            assertEquals(NotificationStatus.ONGOING, active.status)
            assertEquals(epoch(monday, 9, 40), active.countdownTargetMillis)
            assertEquals("教A101 · 上课中 · 距下课", active.body)
            assertEquals(setOf("1:1:1:START"), liveAtStart.suppressedDedupKeys)
        }
    }

    @Test
    fun `half-open interval ignores missing or inverted times, finished courses, and sub-minute END or NEXT`() {
        val missingTimes = course(id = 1L, name = "无作息", startSection = 20, sectionCount = 1)
        val equalStartEnd = course(
            id = 2L,
            name = "零时长",
            startSection = 1,
            sectionCount = 1,
            customStartTime = LocalTime.of(8, 0),
            customEndTime = LocalTime.of(8, 0),
        )
        val invertedTimes = course(
            id = 3L,
            name = "倒挂时长",
            startSection = 1,
            sectionCount = 1,
            customStartTime = LocalTime.of(9, 0),
            customEndTime = LocalTime.of(8, 30),
        )
        val subMinute = course(
            id = 4L,
            name = "三十秒微课",
            startSection = 1,
            sectionCount = 2,
            customStartTime = LocalTime.of(10, 0, 0),
            customEndTime = LocalTime.of(10, 0, 30),
        )
        val afterSubMinute = course(
            id = 5L,
            name = "紧随课程",
            startSection = 3,
            sectionCount = 1,
            customStartTime = LocalTime.of(10, 10),
            customEndTime = LocalTime.of(10, 55),
        )
        val exactOneMinute = course(
            id = 6L,
            name = "一分钟微课",
            dayOfWeek = 2,
            startSection = 1,
            sectionCount = 1,
            customStartTime = LocalTime.of(11, 0, 0),
            customEndTime = LocalTime.of(11, 1, 0),
        )
        val finishedAtBoundary = course(
            id = 7L,
            name = "刚好下课",
            startSection = 1,
            sectionCount = 1,
            customStartTime = LocalTime.of(7, 0),
            customEndTime = LocalTime.of(7, 30),
        )

        val (reminder, live) = evaluate(
            courses = listOf(
                missingTimes,
                equalStartEnd,
                invertedTimes,
                subMinute,
                afterSubMinute,
                exactOneMinute,
                finishedAtBoundary,
            ),
            nowMillis = epoch(monday, 7, 30, 0),
            leadMinutes = 10,
        )

        val ids = reminder.oneShotEvents.map { it.content.eventId }.toSet()

        // Missing, equal, inverted, and finished (now == end) courses emit nothing
        assertTrue(ids.none { it.startsWith("1:1:") || it.startsWith("1:2:") || it.startsWith("1:3:") || it.startsWith("1:7:") })
        assertNull(live.activeLive)

        // Sub-minute course emits START, but neither END (would precede start) nor NEXT
        assertTrue("1:4:1:START" in ids)
        assertTrue("1:4:1:END" !in ids)
        assertTrue("1:5:1:NEXT" !in ids)

        // Exact 1-minute course has endTrigger == startMillis, so END is emitted cleanly
        assertTrue("1:6:1:START" in ids)
        assertTrue("1:6:1:END" in ids)
        val oneMinEnd = reminder.oneShotEvents.single { it.content.eventId == "1:6:1:END" }
        assertEquals(epoch(monday.plusDays(1), 11, 0, 0), oneMinEnd.triggerAtMillis)
    }

    @Test
    fun `date boundary intersects startDate, endDate, and totalWeeks`() {
        // Week 1 starts on Monday, but semester starts on Wednesday; totalWeeks = 4, yet endDate is Wednesday of Week 3.
        val startDate = monday.plusDays(2) // Week 1 Wed
        val endDate = monday.plusWeeks(2).plusDays(2) // Week 3 Wed
        val boundedSchedule = Schedule(
            id = 5L,
            name = "交集学期",
            startDate = startDate,
            endDate = endDate,
            totalWeeks = 4,
            isCurrent = true,
        )

        val beforeStart = course(id = 1L, scheduleId = 5L, dayOfWeek = 1, weeks = listOf(1)) // Week 1 Mon (< startDate)
        val onStart = course(id = 2L, scheduleId = 5L, dayOfWeek = 3, weeks = listOf(1)) // Week 1 Wed (== startDate)
        val onEnd = course(id = 3L, scheduleId = 5L, dayOfWeek = 3, weeks = listOf(3)) // Week 3 Wed (== endDate)
        val afterEndWithinWeeks = course(id = 4L, scheduleId = 5L, dayOfWeek = 4, weeks = listOf(3, 4)) // > endDate, <= totalWeeks

        val (boundedReminder, _) = evaluate(
            courses = listOf(beforeStart, onStart, onEnd, afterEndWithinWeeks),
            nowMillis = epoch(monday, 0, 0),
            schedule = boundedSchedule,
        )
        val boundedStartIds = boundedReminder.oneShotEvents
            .filter { it.content.status == NotificationStatus.UPCOMING }
            .map { it.content.eventId }
            .toSet()
        assertEquals(setOf("5:2:1:START", "5:3:3:START"), boundedStartIds)

        // Beyond totalWeeks even though before endDate
        val shortWeeksSchedule = Schedule(
            id = 6L,
            name = "短周数",
            startDate = monday,
            endDate = monday.plusWeeks(10),
            totalWeeks = 2,
            isCurrent = true,
        )
        val week2And3 = course(id = 10L, scheduleId = 6L, dayOfWeek = 1, weeks = listOf(2, 3))
        val (shortReminder, _) = evaluate(
            courses = listOf(week2And3),
            nowMillis = epoch(monday, 0, 0),
            schedule = shortWeeksSchedule,
        )
        assertEquals(
            setOf("6:10:2:START"),
            shortReminder.oneShotEvents
                .filter { it.content.status == NotificationStatus.UPCOMING }
                .map { it.content.eventId }
                .toSet(),
        )

        // Invalid schedule (endDate < startDate or totalWeeks < 1) produces no notifications
        val invertedSchedule = defaultSchedule.copy(endDate = monday.minusDays(1))
        val (invReminder, invLive) = evaluate(
            courses = listOf(course()),
            nowMillis = epoch(monday, 7, 0),
            schedule = invertedSchedule,
        )
        assertTrue(invReminder.oneShotEvents.isEmpty())
        assertNull(invLive.activeLive)
        assertNull(invReminder.nextEvaluationMillis)
        assertNull(invLive.nextEvaluationMillis)

        val zeroWeekSchedule = defaultSchedule.copy(totalWeeks = 0)
        val (zeroReminder, zeroLive) = evaluate(
            courses = listOf(course()),
            nowMillis = epoch(monday, 7, 0),
            schedule = zeroWeekSchedule,
        )
        assertTrue(zeroReminder.oneShotEvents.isEmpty())
        assertNull(zeroLive.activeLive)
    }

    @Test
    fun `same-week and cross-week adjustments preserve originalWeek identity while updating time, classroom, and custom clock semantics`() {
        val schedule = defaultSchedule.copy(id = 3L)
        val baseCourse = course(
            id = 10L,
            scheduleId = 3L,
            name = "编译原理",
            classroom = "原教室A101",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 2,
            weeks = listOf(1, 2, 3),
            customStartTime = LocalTime.of(8, 15),
            customEndTime = LocalTime.of(9, 50),
        )

        // Week 1 adjusted within week 1 -> Wed sec 3-4, classroom B202
        val sameWeekAdj = CourseAdjustment(
            id = 101L,
            originalCourseId = 10L,
            scheduleId = 3L,
            originalWeekNumber = 1,
            originalDayOfWeek = 1,
            originalStartSection = 1,
            originalSectionCount = 2,
            newWeekNumber = 1,
            newDayOfWeek = 3,
            newStartSection = 3,
            newSectionCount = 2,
            newClassroom = "新教室B202",
        )
        // Week 2 adjusted across weeks -> Week 4 Tue sec 5-6, classroom C303
        val crossWeekAdj = CourseAdjustment(
            id = 102L,
            originalCourseId = 10L,
            scheduleId = 3L,
            originalWeekNumber = 2,
            originalDayOfWeek = 1,
            originalStartSection = 1,
            originalSectionCount = 2,
            newWeekNumber = 4,
            newDayOfWeek = 2,
            newStartSection = 5,
            newSectionCount = 2,
            newClassroom = "跨周教室C303",
        )

        val (reminder, _) = evaluate(
            courses = listOf(baseCourse),
            adjustments = listOf(sameWeekAdj, crossWeekAdj),
            nowMillis = epoch(monday, 7, 0),
            schedule = schedule,
            leadMinutes = 10,
        )

        val starts = reminder.oneShotEvents
            .filter { it.content.status == NotificationStatus.UPCOMING }
            .associateBy { it.content.eventId }

        assertEquals(setOf("3:10:1:START", "3:10:2:START", "3:10:3:START"), starts.keys)

        // Same-week adjustment keeps originalWeek=1, uses target Wed sec 3-4 (10:00-11:40) and B202 (custom clock cleared)
        val w1Start = requireNotNull(starts["3:10:1:START"])
        val wedWeek1 = monday.plusDays(2)
        assertEquals(epoch(wedWeek1, 9, 50), w1Start.triggerAtMillis)
        assertEquals(epoch(wedWeek1, 10, 0), w1Start.content.startMillis)
        assertEquals(epoch(wedWeek1, 11, 40), w1Start.content.endMillis)
        assertEquals("新教室B202 · 第3–4节", w1Start.content.body)

        // Cross-week adjustment keeps originalWeek=2 even though actual date is Week 4 Tue, uses sec 5-6 (14:00-15:40)
        val w2Start = requireNotNull(starts["3:10:2:START"])
        val tueWeek4 = monday.plusWeeks(3).plusDays(1)
        assertEquals(epoch(tueWeek4, 13, 50), w2Start.triggerAtMillis)
        assertEquals(epoch(tueWeek4, 14, 0), w2Start.content.startMillis)
        assertEquals(epoch(tueWeek4, 15, 40), w2Start.content.endMillis)
        assertEquals("跨周教室C303 · 第5–6节", w2Start.content.body)

        // Unadjusted Week 3 occurrence still applies customStartTime/customEndTime (08:15-09:50) and original classroom
        val w3Start = requireNotNull(starts["3:10:3:START"])
        val monWeek3 = monday.plusWeeks(2)
        assertEquals(epoch(monWeek3, 8, 5), w3Start.triggerAtMillis)
        assertEquals(epoch(monWeek3, 8, 15), w3Start.content.startMillis)
        assertEquals(epoch(monWeek3, 9, 50), w3Start.content.endMillis)
        assertEquals("原教室A101 · 第1–2节", w3Start.content.body)

        // Live event for cross-week adjusted occurrence also keeps originalWeek=2 in eventId & dedupKey
        val (_, liveCrossWeek) = evaluate(
            courses = listOf(baseCourse),
            adjustments = listOf(sameWeekAdj, crossWeekAdj),
            nowMillis = epoch(tueWeek4, 13, 55),
            schedule = schedule,
            leadMinutes = 10,
        )
        val live = requireNotNull(liveCrossWeek.activeLive)
        assertEquals("3:10:2:LIVE", live.eventId)
        assertEquals("3:10:2:START", live.dedupKey)
        assertEquals("跨周教室C303 · 距上课", live.body)
    }

    @Test
    fun `dated time slots override base times when resolving triggers`() {
        val datedJson = TimetableJson.encodeDates(
            listOf(
                DatedTimeSlots(
                    startDate = monday.toString(),
                    endDate = monday.plusDays(6).toString(),
                    timeSlots = listOf(
                        TransferTimeSlot(1, "08:30", "09:15"),
                        TransferTimeSlot(2, "09:25", "10:10"),
                    ),
                )
            )
        )
        val scheduleWithDated = defaultSchedule.copy(datedTimeSlotsJson = datedJson)
        val math = course(id = 1L, startSection = 1, sectionCount = 2, weeks = listOf(1, 2))

        val (reminder, _) = evaluate(
            courses = listOf(math),
            nowMillis = epoch(monday, 7, 0),
            schedule = scheduleWithDated,
            leadMinutes = 10,
        )
        val starts = reminder.oneShotEvents
            .filter { it.content.status == NotificationStatus.UPCOMING }
            .associateBy { it.content.eventId }

        assertEquals(epoch(monday, 8, 20), starts.getValue("1:1:1:START").triggerAtMillis)
        assertEquals(epoch(monday.plusWeeks(1), 7, 50), starts.getValue("1:1:2:START").triggerAtMillis)
    }

    @Test
    fun `overlap arbitration favors ongoing course over upcoming and is permutation invariant`() {
        // Ongoing course has higher id & later section than upcoming candidate, yet ongoing must win
        val ongoing = course(
            id = 99L,
            name = "进行中课程",
            startSection = 1,
            sectionCount = 2,
            customStartTime = LocalTime.of(8, 0),
            customEndTime = LocalTime.of(9, 0),
        )
        val upcoming = course(
            id = 1L,
            name = "即将开始课程",
            startSection = 2,
            sectionCount = 2,
            customStartTime = LocalTime.of(9, 0),
            customEndTime = LocalTime.of(10, 0),
        )

        val (_, liveOrder1) = evaluate(
            courses = listOf(ongoing, upcoming),
            nowMillis = epoch(monday, 8, 55),
            leadMinutes = 10,
        )
        val (_, liveOrder2) = evaluate(
            courses = listOf(upcoming, ongoing),
            nowMillis = epoch(monday, 8, 55),
            leadMinutes = 10,
        )
        assertEquals("1:99:1:LIVE", liveOrder1.activeLive?.eventId)
        assertEquals(liveOrder1.activeLive, liveOrder2.activeLive)

        // Simultaneous overlapping courses: all permutations produce identical winner and event ordering
        val c1 = course(
            id = 10L,
            name = "重叠A",
            startSection = 1,
            sectionCount = 2,
            customStartTime = LocalTime.of(8, 0),
            customEndTime = LocalTime.of(9, 30),
        )
        val c2 = course(
            id = 5L,
            name = "重叠B",
            startSection = 1,
            sectionCount = 2,
            customStartTime = LocalTime.of(8, 0),
            customEndTime = LocalTime.of(9, 30),
        )
        val c3 = course(
            id = 20L,
            name = "重叠C",
            startSection = 1,
            sectionCount = 1,
            customStartTime = LocalTime.of(8, 0),
            customEndTime = LocalTime.of(8, 45),
        )

        val permutations = listOf(
            listOf(c1, c2, c3),
            listOf(c1, c3, c2),
            listOf(c2, c1, c3),
            listOf(c2, c3, c1),
            listOf(c3, c1, c2),
            listOf(c3, c2, c1),
        )

        val baselinePair = evaluate(courses = permutations.first(), nowMillis = epoch(monday, 8, 15))
        // c3 has earliest endMillis (08:45 < 09:30), so it wins OCCURRENCE_COMPARATOR
        assertEquals("1:20:1:LIVE", baselinePair.second.activeLive?.eventId)

        permutations.drop(1).forEach { input ->
            val (rem, live) = evaluate(courses = input, nowMillis = epoch(monday, 8, 15))
            assertEquals(baselinePair.second.activeLive, live.activeLive)
            assertEquals(
                baselinePair.first.oneShotEvents.map { it.content.eventId },
                rem.oneShotEvents.map { it.content.eventId },
            )
        }

        // Tie on startMillis, endMillis, and startSection -> smaller course.id wins deterministically
        val (_, tieOrder1) = evaluate(courses = listOf(c1, c2), nowMillis = epoch(monday, 8, 15))
        val (_, tieOrder2) = evaluate(courses = listOf(c2, c1), nowMillis = epoch(monday, 8, 15))
        assertEquals("1:5:1:LIVE", tieOrder1.activeLive?.eventId)
        assertEquals(tieOrder1.activeLive, tieOrder2.activeLive)
    }

    @Test
    fun `changing ZoneId recalculates epoch trigger timestamps accurately`() {
        val math = course(id = 1L, startSection = 1, sectionCount = 2)
        val shanghai = ZoneId.of("Asia/Shanghai")
        val utc = ZoneId.of("UTC")
        val newYork = ZoneId.of("America/New_York")

        val (shReminder, _) = evaluate(
            courses = listOf(math),
            nowMillis = epoch(monday, 7, 0, zoneId = shanghai),
            leadMinutes = 10,
            zoneId = shanghai,
        )
        val (utcReminder, _) = evaluate(
            courses = listOf(math),
            nowMillis = epoch(monday, 7, 0, zoneId = utc),
            leadMinutes = 10,
            zoneId = utc,
        )
        val (nyReminder, _) = evaluate(
            courses = listOf(math),
            nowMillis = epoch(monday, 7, 0, zoneId = newYork),
            leadMinutes = 10,
            zoneId = newYork,
        )

        val shTrigger = shReminder.oneShotEvents.single { it.content.eventId == "1:1:1:START" }.triggerAtMillis
        val utcTrigger = utcReminder.oneShotEvents.single { it.content.eventId == "1:1:1:START" }.triggerAtMillis
        val nyTrigger = nyReminder.oneShotEvents.single { it.content.eventId == "1:1:1:START" }.triggerAtMillis

        assertEquals(epoch(monday, 7, 50, zoneId = shanghai), shTrigger)
        assertEquals(epoch(monday, 7, 50, zoneId = utc), utcTrigger)
        assertEquals(epoch(monday, 7, 50, zoneId = newYork), nyTrigger)
        assertEquals(8 * 60 * 60_000L, utcTrigger - shTrigger)
        assertEquals(5 * 60 * 60_000L, nyTrigger - utcTrigger)
    }

    @Test
    fun `platform live capability fallback disables activeLive and suppression while preserving ordinary START reminder`() {
        val math = course(id = 1L, startSection = 1, sectionCount = 2)

        val (reminder, live) = evaluate(
            courses = listOf(math),
            nowMillis = epoch(monday, 7, 55),
            leadMinutes = 10,
            liveSupported = false,
        )

        assertNull(live.activeLive)
        assertTrue(live.suppressedDedupKeys.isEmpty())
        assertNull(live.nextEvaluationMillis)

        val startEvent = reminder.oneShotEvents.singleOrNull { it.content.eventId == "1:1:1:START" }
        assertNotNull(startEvent)
        assertEquals(epoch(monday, 7, 50), startEvent!!.triggerAtMillis)
        assertEquals(epoch(monday, 9, 39), reminder.nextEvaluationMillis)
    }

    @Test
    fun `buildTestContent produces valid ordinary and live NotificationContent for START, END, and NEXT`() {
        val math = course(id = 42L, name = "数据结构", classroom = "理教204", startSection = 3, sectionCount = 2)
        val now = epoch(monday, 12, 0)

        // Ordinary mode
        val ordStart = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.START, now, liveActive = false)
        assertEquals(CourseNotificationSources.REMINDER, ordStart.sourceId)
        assertEquals("test:42:START", ordStart.eventId)
        assertEquals("数据结构", ordStart.title)
        assertEquals("理教204 · 第3–4节", ordStart.body)
        assertEquals(NotificationStatus.UPCOMING, ordStart.status)
        assertEquals(NotificationLifecycle.ONE_SHOT, ordStart.lifecycle)
        assertEquals(NotificationDestination.CourseDetail(42L), ordStart.destination)
        assertEquals(now, ordStart.countdownTargetMillis)
        assertNull(ordStart.dedupKey)

        val ordEnd = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.END, now, liveActive = false)
        assertEquals("test:42:END", ordEnd.eventId)
        assertEquals("即将下课 · 数据结构", ordEnd.title)
        assertEquals(NotificationStatus.ENDING_SOON, ordEnd.status)
        assertEquals(now + 10 * 60_000L, ordEnd.countdownTargetMillis)

        val ordNext = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.NEXT, now, liveActive = false)
        assertEquals("test:42:NEXT", ordNext.eventId)
        assertEquals("下节课 · 数据结构", ordNext.title)
        assertEquals(NotificationStatus.NEXT_UP, ordNext.status)
        assertEquals(now, ordNext.countdownTargetMillis)

        // Live mode
        val liveStart = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.START, now, liveActive = true)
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

        val liveNext = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.NEXT, now, liveActive = true)
        assertEquals(NotificationStatus.UPCOMING, liveNext.status)
        assertEquals(liveNext.startMillis, liveNext.countdownTargetMillis)

        val liveEnd = CourseNotificationDomainResolver.buildTestContent(math, CourseReminderKind.END, now, liveActive = true)
        assertEquals(CourseNotificationSources.LIVE, liveEnd.sourceId)
        assertEquals("test:42:END", liveEnd.eventId)
        assertEquals("理教204 · 上课中 · 距下课", liveEnd.body)
        assertEquals(NotificationStatus.ONGOING, liveEnd.status)
        assertEquals(now - 60_000L, liveEnd.startMillis)
        assertEquals(now + 10 * 60_000L, liveEnd.endMillis)
        assertEquals(liveEnd.endMillis, liveEnd.countdownTargetMillis)
    }
}
