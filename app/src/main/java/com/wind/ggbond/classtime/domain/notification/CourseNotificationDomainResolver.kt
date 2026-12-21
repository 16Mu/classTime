package com.wind.ggbond.classtime.domain.notification

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.usecase.CourseOccurrences
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import java.time.LocalDate
import java.time.ZoneId

enum class CourseReminderKind {
    START,
    END,
    NEXT,
}

internal data class TimetableSnapshot(
    val schedule: Schedule,
    val courses: List<Course>,
    val adjustments: List<CourseAdjustment>,
    val baseTimes: List<ClassTime>,
)

internal data class TimedCourseOccurrence(
    val scheduleId: Long,
    val occurrence: CourseOccurrences.Occurrence,
    val actualWeek: Int,
    val originalWeek: Int,
    val startMillis: Long,
    val endMillis: Long,
) {
    val course: Course
        get() = occurrence.course

    val occurrenceKey: String
        get() = "$scheduleId:${course.id}:$originalWeek"
}

internal object CourseNotificationDomainResolver {
    val NEXT_COURSE_SECTIONS = listOf(2, 4, 6, 8, 10)
    const val CLASS_END_REMINDER_MINUTES = 1
    const val NEXT_COURSE_REMINDER_MINUTES = 1

    private const val ONE_MINUTE_MILLIS = 60_000L
    private const val ONE_HOUR_MILLIS = 60 * ONE_MINUTE_MILLIS
    private const val TEST_LIVE_UPCOMING_LEAD_MILLIS = 5 * ONE_MINUTE_MILLIS
    private const val TEST_LIVE_DURATION_MILLIS = 10 * ONE_MINUTE_MILLIS

    val OCCURRENCE_COMPARATOR: Comparator<TimedCourseOccurrence> = compareBy(
        { it.startMillis },
        { it.endMillis },
        { it.course.startSection },
        { it.course.id },
        { it.originalWeek },
    )

    private data class DatedOccurrence(
        val date: LocalDate,
        val timed: TimedCourseOccurrence,
    )

    fun evaluate(
        snapshot: TimetableSnapshot,
        nowMillis: Long,
        zone: ZoneId,
        policy: CourseNotificationPolicy,
        capabilities: NotificationCapabilities,
    ): List<NotificationSourceEvaluation> {
        val schedule = snapshot.schedule
        if (schedule.totalWeeks < 1 || schedule.endDate.isBefore(schedule.startDate)) {
            return listOf(
                NotificationSourceEvaluation(sourceId = CourseNotificationSources.REMINDER),
                NotificationSourceEvaluation(sourceId = CourseNotificationSources.LIVE),
            )
        }

        val resolver = TimetableResolver(
            schedule = schedule,
            courses = snapshot.courses,
            adjustments = snapshot.adjustments,
            baseTimes = snapshot.baseTimes,
        )

        val datedOccurrences = buildList {
            for (week in 1..schedule.totalWeeks) {
                resolver.week(week).forEach { resolved ->
                    val date = resolved.date
                    if (date.isBefore(schedule.startDate) || date.isAfter(schedule.endDate)) return@forEach
                    val startTime = resolved.timing.start ?: return@forEach
                    val endTime = resolved.timing.end ?: return@forEach
                    if (!endTime.isAfter(startTime)) return@forEach

                    val startMillis = date.atTime(startTime).atZone(zone).toInstant().toEpochMilli()
                    val endMillis = date.atTime(endTime).atZone(zone).toInstant().toEpochMilli()
                    if (endMillis <= startMillis) return@forEach

                    val originalWeek = resolved.occurrence.adjustment?.originalWeekNumber ?: week
                    add(
                        DatedOccurrence(
                            date = date,
                            timed = TimedCourseOccurrence(
                                scheduleId = schedule.id,
                                occurrence = resolved.occurrence,
                                actualWeek = week,
                                originalWeek = originalWeek,
                                startMillis = startMillis,
                                endMillis = endMillis,
                            ),
                        )
                    )
                }
            }
        }

        val leadMillis = policy.sanitizedLeadMinutes * ONE_MINUTE_MILLIS
        val byDate = datedOccurrences.groupBy(
            keySelector = { it.date },
            valueTransform = { it.timed },
        )

        val rawOneShotEvents = buildList {
            byDate.keys.sorted().forEach { date ->
                val dayItems = byDate.getValue(date).sortedWith(OCCURRENCE_COMPARATOR)
                dayItems.forEach { item ->
                    val course = item.course

                    if (item.endMillis > nowMillis) {
                        // START
                        val startEventId = "${item.occurrenceKey}:${CourseReminderKind.START.name}"
                        val startTrigger = item.startMillis - leadMillis
                        // With zero lead, only the exact class-start instant is valid.
                        // A delayed trigger after the boundary must not backfill START.
                        val startFireUntil = if (leadMillis == 0L) item.startMillis + 1L else item.startMillis
                        add(
                            ScheduledNotificationEvent(
                                content = NotificationContent(
                                    sourceId = CourseNotificationSources.REMINDER,
                                    eventId = startEventId,
                                    title = formatOneShotTitle(course, CourseReminderKind.START),
                                    body = formatOneShotBody(course),
                                    status = NotificationStatus.UPCOMING,
                                    startMillis = item.startMillis,
                                    endMillis = item.endMillis,
                                    countdownTargetMillis = item.startMillis,
                                    destination = NotificationDestination.CourseDetail(course.id),
                                    lifecycle = NotificationLifecycle.ONE_SHOT,
                                    dedupKey = startEventId,
                                ),
                                triggerAtMillis = startTrigger,
                                fireUntilMillis = startFireUntil,
                                retainUntilMillis = item.endMillis,
                            )
                        )

                        // END
                        val endTrigger = item.endMillis - CLASS_END_REMINDER_MINUTES * ONE_MINUTE_MILLIS
                        if (endTrigger >= item.startMillis) {
                            val endEventId = "${item.occurrenceKey}:${CourseReminderKind.END.name}"
                            add(
                                ScheduledNotificationEvent(
                                    content = NotificationContent(
                                        sourceId = CourseNotificationSources.REMINDER,
                                        eventId = endEventId,
                                        title = formatOneShotTitle(course, CourseReminderKind.END),
                                        body = formatOneShotBody(course),
                                        status = NotificationStatus.ENDING_SOON,
                                        startMillis = item.startMillis,
                                        endMillis = item.endMillis,
                                        countdownTargetMillis = item.endMillis,
                                        destination = NotificationDestination.CourseDetail(course.id),
                                        lifecycle = NotificationLifecycle.ONE_SHOT,
                                        dedupKey = null,
                                    ),
                                    triggerAtMillis = endTrigger,
                                    fireUntilMillis = item.endMillis,
                                    retainUntilMillis = item.endMillis,
                                )
                            )
                        }
                    }

                    // NEXT：即使前序课程刚刚结束，只要下节课尚未结束，仍保留 NEXT 有效窗口与保留期。
                    val endSection = course.startSection + course.sectionCount - 1
                    val nextTrigger = item.endMillis - NEXT_COURSE_REMINDER_MINUTES * ONE_MINUTE_MILLIS
                    if (endSection in NEXT_COURSE_SECTIONS && nextTrigger >= item.startMillis) {
                        val next = dayItems.firstOrNull { candidate ->
                            candidate.course.startSection == endSection + 1 &&
                                candidate.startMillis > item.endMillis &&
                                candidate.startMillis - item.endMillis < ONE_HOUR_MILLIS
                        }
                        if (next != null && next.endMillis > nowMillis) {
                            val nextEventId = "${next.occurrenceKey}:${CourseReminderKind.NEXT.name}"
                            add(
                                ScheduledNotificationEvent(
                                    content = NotificationContent(
                                        sourceId = CourseNotificationSources.REMINDER,
                                        eventId = nextEventId,
                                        title = formatOneShotTitle(next.course, CourseReminderKind.NEXT),
                                        body = formatOneShotBody(next.course),
                                        status = NotificationStatus.NEXT_UP,
                                        startMillis = next.startMillis,
                                        endMillis = next.endMillis,
                                        countdownTargetMillis = next.startMillis,
                                        destination = NotificationDestination.CourseDetail(next.course.id),
                                        lifecycle = NotificationLifecycle.ONE_SHOT,
                                        dedupKey = null,
                                    ),
                                    triggerAtMillis = nextTrigger,
                                    fireUntilMillis = next.startMillis,
                                    retainUntilMillis = next.endMillis,
                                )
                            )
                        }
                    }
                }
            }
        }

        val oneShotEvents = rawOneShotEvents
            .sortedWith(
                compareBy<ScheduledNotificationEvent>(
                    { it.triggerAtMillis },
                    { it.content.startMillis },
                    { it.content.endMillis },
                    { it.content.eventId },
                )
            )
            .distinctBy { it.content.eventId }

        val nextReminderEval = oneShotEvents.asSequence()
            .filter { it.triggerAtMillis < it.fireUntilMillis }
            .map { it.triggerAtMillis }
            .filter { it > nowMillis }
            .minOrNull()

        val reminderEvaluation = NotificationSourceEvaluation(
            sourceId = CourseNotificationSources.REMINDER,
            oneShotEvents = oneShotEvents,
            nextEvaluationMillis = nextReminderEval,
        )

        val liveEvaluation = run {
            val sortedOccurrences = datedOccurrences
                .asSequence()
                .map { it.timed }
                .filter { it.endMillis > nowMillis }
                .sortedWith(OCCURRENCE_COMPARATOR)
                .toList()
            val appearsAt: (TimedCourseOccurrence) -> Long = { it.startMillis - leadMillis }

            val activeCandidates = sortedOccurrences.filter {
                nowMillis >= appearsAt(it) && nowMillis < it.endMillis
            }
            val selected = activeCandidates.firstOrNull { nowMillis >= it.startMillis }
                ?: activeCandidates.firstOrNull()

            val activeLive = selected?.let { buildLiveContent(it, nowMillis) }
            val nextLiveEval = sortedOccurrences.asSequence()
                .flatMap { sequenceOf(appearsAt(it), it.startMillis, it.endMillis) }
                .filter { it > nowMillis }
                .minOrNull()

            NotificationSourceEvaluation(
                sourceId = CourseNotificationSources.LIVE,
                activeLive = activeLive.takeIf { capabilities.liveSupported },
                liveOccurrence = activeLive,
                suppressedDedupKeys = if (capabilities.liveSupported) {
                    setOfNotNull(activeLive?.dedupKey)
                } else {
                    emptySet()
                },
                nextEvaluationMillis = nextLiveEval.takeIf { capabilities.liveSupported },
            )
        }

        return listOf(reminderEvaluation, liveEvaluation)
    }

    fun buildTestContent(
        course: Course,
        kind: CourseReminderKind,
        nowMillis: Long,
        liveActive: Boolean,
    ): NotificationContent {
        val eventId = "test:${course.id}:${kind.name}"
        if (liveActive) {
            val startMillis = if (kind == CourseReminderKind.END) {
                nowMillis - ONE_MINUTE_MILLIS
            } else {
                nowMillis + TEST_LIVE_UPCOMING_LEAD_MILLIS
            }
            val endMillis = nowMillis + TEST_LIVE_DURATION_MILLIS
            val isUpcoming = nowMillis < startMillis
            return NotificationContent(
                sourceId = CourseNotificationSources.LIVE,
                eventId = eventId,
                title = course.courseName,
                body = formatLiveBody(course, isUpcoming),
                status = if (isUpcoming) NotificationStatus.UPCOMING else NotificationStatus.ONGOING,
                startMillis = startMillis,
                endMillis = endMillis,
                countdownTargetMillis = if (isUpcoming) startMillis else endMillis,
                destination = NotificationDestination.CourseDetail(course.id),
                lifecycle = NotificationLifecycle.ONGOING_LIVE,
                dedupKey = null,
            )
        }

        val endMillis = nowMillis + TEST_LIVE_DURATION_MILLIS
        val status = when (kind) {
            CourseReminderKind.START -> NotificationStatus.UPCOMING
            CourseReminderKind.END -> NotificationStatus.ENDING_SOON
            CourseReminderKind.NEXT -> NotificationStatus.NEXT_UP
        }
        return NotificationContent(
            sourceId = CourseNotificationSources.REMINDER,
            eventId = eventId,
            title = formatOneShotTitle(course, kind),
            body = formatOneShotBody(course),
            status = status,
            startMillis = nowMillis,
            endMillis = endMillis,
            countdownTargetMillis = if (kind == CourseReminderKind.END) endMillis else nowMillis,
            destination = NotificationDestination.CourseDetail(course.id),
            lifecycle = NotificationLifecycle.ONE_SHOT,
            dedupKey = null,
        )
    }

    private fun buildLiveContent(
        item: TimedCourseOccurrence,
        nowMillis: Long,
    ): NotificationContent {
        val course = item.course
        val isUpcoming = nowMillis < item.startMillis
        return NotificationContent(
            sourceId = CourseNotificationSources.LIVE,
            eventId = "${item.occurrenceKey}:LIVE",
            title = course.courseName,
            body = formatLiveBody(course, isUpcoming),
            status = if (isUpcoming) NotificationStatus.UPCOMING else NotificationStatus.ONGOING,
            startMillis = item.startMillis,
            endMillis = item.endMillis,
            countdownTargetMillis = if (isUpcoming) item.startMillis else item.endMillis,
            destination = NotificationDestination.CourseDetail(course.id),
            lifecycle = NotificationLifecycle.ONGOING_LIVE,
            dedupKey = "${item.occurrenceKey}:${CourseReminderKind.START.name}",
        )
    }

    private fun formatOneShotTitle(course: Course, kind: CourseReminderKind): String = when (kind) {
        CourseReminderKind.START -> course.courseName
        CourseReminderKind.NEXT -> "下节课 · ${course.courseName}"
        CourseReminderKind.END -> "即将下课 · ${course.courseName}"
    }

    private fun formatOneShotBody(course: Course): String {
        val start = course.startSection
        val tail = start + course.sectionCount - 1
        val sections = if (tail == start) "第${start}节" else "第${start}–${tail}节"
        return listOfNotNull(course.classroom.takeIf(String::isNotBlank), sections)
            .joinToString(" · ")
    }

    private fun formatLiveBody(course: Course, isUpcoming: Boolean): String {
        val phaseLabel = if (isUpcoming) "距上课" else "上课中 · 距下课"
        return listOfNotNull(course.classroom.takeIf(String::isNotBlank), phaseLabel)
            .joinToString(" · ")
    }
}
