package com.wind.ggbond.classtime.domain.transfer

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

internal data class TimetableTransfer(
    val format: String = CURRENT_FORMAT,
    val courses: List<TransferCourse>,
    val schedule: TransferSchedule? = null,
    val classTimes: List<TransferTimeSlot> = emptyList(),
    val datedTimeSlots: List<DatedTimeSlots> = emptyList()
) {
    /** 预览和入库必须覆盖最后一次调课、考试，而不只看常规课次。 */
    fun lastRequiredWeek(): Int = courses.maxOf { row ->
        maxOf(row.weeks.maxOrNull() ?: 1, row.extras?.exams?.maxOfOrNull { it.week } ?: 1,
            row.extras?.adjustments?.maxOfOrNull { it.toWeek } ?: 1)
    }

    companion object {
        const val CURRENT_FORMAT = "classtime-2"
        const val LEGACY_FORMAT_V1 = "classtime-1"
        val SUPPORTED_FORMATS = setOf(CURRENT_FORMAT, LEGACY_FORMAT_V1)
    }
}

internal data class TransferCourse(
    val name: String,
    val weeks: List<Int>,
    val slot: TransferSlot,
    val details: TransferDetails? = null,
    val color: String? = null,
    val extras: TransferExtras? = null
)

internal data class TransferSlot(
    val day: Int,
    val startSection: Int? = null,
    val endSection: Int? = null,
    val startTime: String? = null,
    val endTime: String? = null
)

internal data class TransferDetails(
    val teacher: String? = null,
    val location: String? = null,
    val credit: Float? = null,
    val type: String? = null
)

internal data class TransferExtras(
    val courseCode: String? = null,
    val note: String? = null,
    val adjustments: List<TransferAdjustment> = emptyList(),
    val exams: List<TransferExam> = emptyList()
)

internal data class TransferAdjustment(
    val fromWeek: Int,
    val toWeek: Int,
    val slot: TransferSlot,
    val location: String? = null,
    val reason: String? = null
)

internal data class TransferExam(
    val week: Int,
    val slot: TransferSlot? = null,
    val type: String? = null,
    val time: String? = null,
    val location: String? = null,
    val seat: String? = null,
    val note: String? = null,
    val reminderEnabled: Boolean? = null,
    val reminderDays: Int? = null
)

internal data class TransferSchedule(
    val name: String? = null,
    val schoolName: String? = null,
    val startDate: String? = null,
    val totalWeeks: Int? = null
)

internal data class TransferTimeSlot(val number: Int, val startTime: String, val endTime: String)
internal data class DatedTimeSlots(
    val startDate: String,
    val endDate: String,
    val timeSlots: List<TransferTimeSlot>,
    val name: String? = null
) {
    fun includes(date: LocalDate): Boolean = date >= LocalDate.parse(startDate) && date <= LocalDate.parse(endDate)
}

internal fun TransferSlot.startClock(): LocalTime? = startTime?.let(LocalTime::parse)
internal fun TransferSlot.endClock(): LocalTime? = endTime?.let(LocalTime::parse)

internal data class TransferSections(val start: Int, val end: Int) {
    val count: Int get() = end - start + 1
}

/** 统一解析显式或按时间推导的节次，并保证跨度为正数。 */
internal fun TransferSlot.resolveSections(classTimes: List<TransferTimeSlot>): TransferSections {
    val startTime = startClock()
    val endTime = endClock()
    val first = startSection ?: startTime?.let { time ->
        classTimes.minByOrNull { abs(ChronoUnit.MINUTES.between(LocalTime.parse(it.startTime), time)) }?.number
    } ?: 1
    val last = endSection ?: endTime?.let { time ->
        classTimes.asSequence().filter { it.number >= first }
            .minByOrNull { abs(ChronoUnit.MINUTES.between(LocalTime.parse(it.endTime), time)) }?.number
    } ?: first
    require(first in 1..24 && last in first..24) { "课程节次跨度无效" }
    return TransferSections(first, last)
}
