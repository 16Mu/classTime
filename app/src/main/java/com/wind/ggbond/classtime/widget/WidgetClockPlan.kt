package com.wind.ggbond.classtime.widget

import com.wind.ggbond.classtime.domain.usecase.CoursePhase
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import java.time.LocalDateTime

/** 时钟只安排下一次变化，不依赖应用前台，也不为每个组件各起一个定时器。 */
internal data class WidgetClockPlan(
    val boundary: LocalDateTime,
    val progress: WidgetProgress?,
    val countdownTarget: LocalDateTime?,
)

internal data class WidgetProgress(val start: LocalDateTime, val end: LocalDateTime)

internal fun widgetClockPlan(resolver: TimetableResolver?, now: LocalDateTime): WidgetClockPlan {
    val rows = resolver?.day(now.toLocalDate()).orEmpty().filter { it.phase(now) != CoursePhase.UNSCHEDULED }
    val boundary = (rows.flatMap { row ->
        listOf(row.date.atTime(row.timing.start!!), row.date.atTime(row.timing.end!!))
    } + now.toLocalDate().plusDays(1).atStartOfDay()).filter { it > now }.min()
    val current = resolver?.next(now)
    val ongoing = current?.takeIf { it.phase(now) == CoursePhase.ONGOING }
    val upcoming = current?.takeIf { it.phase(now) == CoursePhase.UPCOMING }
    return WidgetClockPlan(
        boundary = boundary,
        progress = ongoing?.let { WidgetProgress(it.date.atTime(it.timing.start!!), it.date.atTime(it.timing.end!!)) },
        countdownTarget = when {
            ongoing != null -> ongoing.date.atTime(ongoing.timing.end!!)
            upcoming != null -> upcoming.date.atTime(upcoming.timing.start!!)
            else -> null
        },
    )
}

internal fun widgetProgressValue(start: Long, end: Long, now: Long): Int =
    if (end <= start) 0 else (((now - start).toDouble() / (end - start)) * 1000).toInt().coerceIn(0, 1000)

/** 只在下一分钟边界安排一次任务，且永远不跨过下课或课程变化。 */
internal fun nextWidgetProgressTick(now: Long, limit: Long): Long? {
    val next = (now / 60_000 + 1) * 60_000
    return next.takeIf { it < limit }
}

/** 分钟式倒计时向上取整，直到上下课边界只显示正向剩余时间。 */
internal fun widgetCountdownMinutes(now: Long, target: Long): Int =
    (((target - now).coerceAtLeast(0L) + 59_999L) / 60_000L).toInt()
