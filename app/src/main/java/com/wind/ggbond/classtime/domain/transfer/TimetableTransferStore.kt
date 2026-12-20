package com.wind.ggbond.classtime.domain.transfer

import androidx.room.withTransaction
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangCourseMatcher
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import android.content.Context
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.WeekParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class TimetableTransferStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CourseDatabase,
    private val reminders: IAlarmScheduler,
    private val themes: com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
) {
    data class ImportOptions(
        val createSchedule: Boolean,
        val syncSemester: Boolean = createSchedule,
        val syncTimes: Boolean = createSchedule,
    )

    data class ImportTarget(val hasCourses: Boolean, val schedule: Schedule?, val times: List<TransferTimeSlot>)
    data class ImportResult(val scheduleId: Long, val count: Int, val sourceCourseIds: Map<String, Long>)
    data class AutoSyncResult(
        val added: Int,
        val updated: Int,
        val unchanged: Int,
        val unmatchedLocal: Int,
        val sourceCourseIds: Map<String, Long>,
        val reconciledAdjustments: Int = 0
    )

    suspend fun target(): ImportTarget = db.withTransaction {
        val current = db.scheduleDao().getCurrentSchedule()
        ImportTarget(current?.let { db.courseDao().getAllCoursesBySchedule(it.id).first().isNotEmpty() } ?: false,
            current, current?.let { db.classTimeDao().getClassTimesByConfigSync(it.classTimeConfigName).map { row ->
                TransferTimeSlot(row.sectionNumber, row.startTime.toString(), row.endTime.toString())
            } }.orEmpty())
    }

    suspend fun sourceCourseIds(scheduleId: Long, transfer: TimetableTransfer): Map<String, Long> = db.withTransaction {
        val schedule = db.scheduleDao().getScheduleById(scheduleId) ?: error("未找到导入课表")
        val times = db.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName)
        val imported = syncImports(transfer, scheduleId, times)
        val sourceRows = imported.map { it.source }
        val existing = db.courseDao().getAllCoursesBySchedule(scheduleId).first()
        buildMap {
            imported.forEach { (row, candidate, _) ->
                val key = ShiguangCourseMatcher.sourceKey(row, sourceRows) ?: return@forEach
                val found = existing.firstOrNull { courseKey(it) == courseKey(candidate) }
                if (found != null) put(key, found.id)
            }
        }
    }
    suspend fun read(scheduleId: Long? = null): TimetableTransfer = db.withTransaction {
        val schedule = (if (scheduleId == null) db.scheduleDao().getCurrentSchedule() else db.scheduleDao().getScheduleById(scheduleId)) ?: error("未找到课表")
        val courses = db.courseDao().getAllCoursesBySchedule(schedule.id).first()
        require(courses.isNotEmpty()) { "当前课表没有课程" }
        val adjustments = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(schedule.id).groupBy { it.originalCourseId }
        val exams = db.examDao().getAllExams().first().groupBy(Exam::courseId)
        val colors = themes.observeManualCourseColors(schedule.id).first()
        TimetableTransfer(
            schedule = TransferSchedule(schedule.name, schedule.schoolName, schedule.startDate.toString(), schedule.totalWeeks),
            classTimes = db.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName).map {
                TransferTimeSlot(it.sectionNumber, it.startTime.toString(), it.endTime.toString())
            },
            datedTimeSlots = TimetableTimes.dated(schedule),
            courses = courses.map { course ->
                exportCourse(course, adjustments[course.id].orEmpty(), exams[course.id].orEmpty())
                    .let { row -> colors[course.courseName]?.let { row.copy(color = it) } ?: row }
            }
        )
    }

    suspend fun save(transfer: TimetableTransfer, createSchedule: Boolean): Int = save(transfer, ImportOptions(createSchedule))

    suspend fun save(transfer: TimetableTransfer, options: ImportOptions): Int =
        persist(transfer, options, academicTarget = null).count

    /** 只有手动教务预览确认后才能覆盖，文件和扫码导入仍按课程合并。 */
    suspend fun saveAcademic(transfer: TimetableTransfer, options: ImportOptions, target: ImportTarget): ImportResult {
        require(transfer.courses.isNotEmpty()) { "教务系统没有返回课程，已保留本地课表" }
        return persist(transfer, options, academicTarget = target)
    }

    private suspend fun persist(transfer: TimetableTransfer, options: ImportOptions, academicTarget: ImportTarget?): ImportResult {
        val result = db.withTransaction {
            val scheduleDao = db.scheduleDao()
            val current = scheduleDao.getCurrentSchedule()
            val courseDao = db.courseDao()
            if (academicTarget != null && !options.createSchedule) {
                require(current != null && current.id == academicTarget.schedule?.id) {
                    "当前课表已切换，请重新读取后确认覆盖对象"
                }
                if (academicTarget.hasCourses) {
                    // 与后续作息、课程、关联记录和来源映射同一事务，失败时一起回滚。
                    courseDao.deleteAllCoursesBySchedule(current.id)
                } else {
                    require(courseDao.getAllCoursesBySchedule(current.id).first().isEmpty()) {
                        "当前课表已有课程，请重新读取后确认是否覆盖"
                    }
                }
            }
            val createSchedule = options.createSchedule || current == null
            val syncSemester = createSchedule || options.syncSemester
            val syncTimes = createSchedule || options.syncTimes
            val config = transfer.schedule
            val maxWeek = newestWeek(transfer)
            val currentWeeks = current?.totalWeeks ?: 20
            val replacesCourses = academicTarget?.hasCourses == true && !options.createSchedule
            val existingMaxWeek = if (!createSchedule && !replacesCourses) {
                db.courseDao().getAllCoursesBySchedule(current.id).first().maxOfOrNull { it.weeks.maxOrNull() ?: 1 } ?: 1
            } else 1
            val totalWeeks = if (syncSemester) maxOf(config?.totalWeeks ?: currentWeeks, maxWeek, existingMaxWeek) else maxOf(currentWeeks, maxWeek)
            val startDate = if (syncSemester) config?.startDate?.let(LocalDate::parse) ?: current?.startDate ?: LocalDate.now()
                else current?.startDate ?: LocalDate.now()
            val periodJson = TimetableJson.encodeDates(transfer.datedTimeSlots)
            val initial = if (createSchedule) {
                val row = Schedule(name = config?.name ?: "导入课表", schoolName = config?.schoolName.orEmpty(),
                    startDate = startDate, endDate = startDate.plusWeeks(totalWeeks.toLong()).minusDays(1),
                    totalWeeks = totalWeeks, datedTimeSlotsJson = periodJson,
                    classTimeConfigName = current?.classTimeConfigName ?: "default")
                row.copy(id = scheduleDao.insertSchedule(row))
            } else requireNotNull(current)
            var schedule = initial
            schedule = initial.copy(totalWeeks = totalWeeks, startDate = startDate,
                endDate = startDate.plusWeeks(totalWeeks.toLong()).minusDays(1),
                datedTimeSlotsJson = if (syncTimes && (transfer.classTimes.isNotEmpty() || transfer.datedTimeSlots.isNotEmpty())) periodJson else initial.datedTimeSlotsJson)
            val base = db.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName)
            val importedSlots = if (syncTimes) transfer.classTimes else emptyList()
            if (importedSlots.isNotEmpty()) {
                val key = "timetable-${schedule.id}"
                val timeDao = db.classTimeDao()
                timeDao.deleteAllByConfig(key)
                timeDao.insertClassTimes(importedSlots.map { slot ->
                    ClassTime(sectionNumber = slot.number, startTime = LocalTime.parse(slot.startTime),
                        endTime = LocalTime.parse(slot.endTime), configName = key)
                })
                schedule = schedule.copy(classTimeConfigName = key)
            }
            if (schedule != initial) scheduleDao.updateSchedule(schedule)
            val effectiveTimes = if (importedSlots.isNotEmpty()) db.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName) else base
            // 同一身份可能已有多行（历史重复导入造成）。合并到第一行，并删除其余同身份副本。
            val existing = db.courseDao().getAllCoursesBySchedule(schedule.id).first()
            val grouped = existing.groupBy(::courseKey)
            val existingByKey = grouped.mapValues { it.value.first() }.toMutableMap()
            // 命中后清理副本前，先迁移仍需保留的考试、提醒及调课记录。
            val duplicateIdsByKey = grouped.mapValues { (_, rows) -> rows.drop(1).map { it.id } }
            // 同一份导入里可能用多行描述同一门课的不同周段，这些周次应合并而不是互相覆盖。
            val touchedKeys = mutableSetOf<CourseKey>()
            var added = 0
            transfer.courses.forEach { row ->
                val proposed = row.toCourse(schedule.id, effectiveTimes)
                val key = courseKey(proposed)
                val found = existingByKey[key]
                val firstTouch = touchedKeys.add(key)
                val id = if (found == null) {
                    val newId = courseDao.insertCourse(proposed)
                    existingByKey[key] = proposed.copy(id = newId)
                    added++
                    newId
                } else {
                    // 首次命中：周次、教室、自定义时间都以本次导入为准，清掉本地过期值；
                    // 同一批次的后续行：并集周次，保留不同周段。
                    val weeks = if (firstTouch) proposed.weeks else (found.weeks + proposed.weeks).distinct().sorted()
                    val merged = found.copy(
                        weeks = weeks,
                        weekExpression = if (firstTouch) proposed.weekExpression else WeekParser.formatWeekList(weeks),
                        dayOfWeek = proposed.dayOfWeek,
                        startSection = proposed.startSection,
                        sectionCount = proposed.sectionCount,
                        classroom = if (firstTouch) proposed.classroom else proposed.classroom.ifBlank { found.classroom },
                        customStartTime = if (firstTouch) proposed.customStartTime else proposed.customStartTime ?: found.customStartTime,
                        customEndTime = if (firstTouch) proposed.customEndTime else proposed.customEndTime ?: found.customEndTime,
                        teacher = proposed.teacher.ifBlank { found.teacher },
                        credit = if (proposed.creditProvided == true || proposed.credit > 0f) proposed.credit else found.credit,
                        creditProvided = proposed.creditProvided ?: found.creditProvided,
                        courseType = proposed.courseType ?: found.courseType,
                        importedColor = proposed.importedColor ?: found.importedColor,
                        courseCode = proposed.courseCode.ifBlank { found.courseCode },
                        note = found.note.ifBlank { proposed.note },
                        updatedAt = System.currentTimeMillis()
                    )
                    if (merged != found) courseDao.updateCourse(merged)
                    existingByKey[key] = merged
                    found.id
                }
                saveExtras(row, proposed.copy(id = id))
            }
            touchedKeys.forEach { key ->
                val target = requireNotNull(existingByKey[key])
                duplicateIdsByKey[key].orEmpty().forEach { duplicateId ->
                    mergeDuplicateCourse(duplicateId, target)
                }
            }
            if (current?.id != schedule.id) scheduleDao.switchCurrentSchedule(schedule.id)
            val sources = if (academicTarget != null) sourceCourseIds(schedule.id, transfer) else emptyMap()
            ImportResult(schedule.id, added, sources)
        }
        WidgetRefreshHelper.notifyDataChanged(context)
        try { reminders.rescheduleAllReminders() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { AppLogger.e("课表导入", "课表已保存，提醒将在下次启动时重新安排", e) }
        return result
    }

    suspend fun applyAutoSync(
        scheduleId: Long,
        transfer: TimetableTransfer,
        sourceCourseIds: Map<String, Long>
    ): AutoSyncResult {
        require(transfer.courses.isNotEmpty()) { "教务系统没有返回课程，已保留本地课表" }
        val result = db.withTransaction {
            val scheduleDao = db.scheduleDao()
            var schedule = scheduleDao.getScheduleById(scheduleId) ?: error("绑定的课表已不存在，请重新导入")
            val timeDao = db.classTimeDao()
            var effectiveTimes = timeDao.getClassTimesByConfigSync(schedule.classTimeConfigName)

            if (transfer.classTimes.isNotEmpty()) {
                val configName = "timetable-${schedule.id}"
                val stored = timeDao.getClassTimesByConfigSync(configName)
                val changed = stored.map { TransferTimeSlot(it.sectionNumber, it.startTime.toString(), it.endTime.toString()) } != transfer.classTimes
                if (changed) {
                    timeDao.deleteAllByConfig(configName)
                    timeDao.insertClassTimes(transfer.classTimes.map { slot ->
                        ClassTime(sectionNumber = slot.number, startTime = LocalTime.parse(slot.startTime),
                            endTime = LocalTime.parse(slot.endTime), configName = configName)
                    })
                }
                if (schedule.classTimeConfigName != configName) {
                    schedule = schedule.copy(classTimeConfigName = configName)
                    scheduleDao.updateSchedule(schedule)
                }
                effectiveTimes = timeDao.getClassTimesByConfigSync(configName)
            }

            if (transfer.datedTimeSlots.isNotEmpty()) {
                val datedJson = TimetableJson.encodeDates(transfer.datedTimeSlots)
                if (schedule.datedTimeSlotsJson != datedJson) {
                    schedule = schedule.copy(datedTimeSlotsJson = datedJson)
                    scheduleDao.updateSchedule(schedule)
                }
            }

            val courseDao = db.courseDao()
            val existing = courseDao.getAllCoursesBySchedule(scheduleId).first()
            val imported = syncImports(transfer, scheduleId, effectiveTimes)
            val candidates = imported.map { it.candidate }
            val sourceRows = imported.map { it.source }
            val updatedSourceIds = sourceCourseIds.toMutableMap()
            val matched = mutableSetOf<Long>()
            var added = 0
            var updated = 0
            var unchanged = 0
            val expectedAdjustments = mutableMapOf<Pair<Long, Int>, CourseAdjustment>()

            // 每个课程身份只匹配一次，避免分段周次让来源码失去唯一性或被重复插入。
            imported.forEach { (row, candidate, segments) ->
                val sourceKey = ShiguangCourseMatcher.sourceKey(row, sourceRows)
                val sourceCourseId = sourceKey?.let(updatedSourceIds::get)
                val found = ShiguangCourseMatcher.match(
                    candidate = candidate,
                    existing = existing,
                    incoming = candidates,
                    sourceCourseId = sourceCourseId,
                    allowExactFallback = sourceCourseId == null,
                    alreadyMatchedIds = matched
                )
                val saved = if (found == null) {
                    val id = courseDao.insertCourse(candidate)
                    added++
                    candidate.copy(id = id)
                } else {
                    matched += found.id
                    val merged = found.copy(
                        courseName = candidate.courseName,
                        teacher = candidate.teacher.ifBlank { found.teacher },
                        classroom = candidate.classroom.ifBlank { found.classroom },
                        dayOfWeek = candidate.dayOfWeek,
                        startSection = candidate.startSection,
                        sectionCount = candidate.sectionCount,
                        weeks = candidate.weeks,
                        weekExpression = candidate.weekExpression,
                        credit = if (candidate.creditProvided == true) candidate.credit else found.credit,
                        courseCode = candidate.courseCode.ifBlank { found.courseCode },
                        courseType = candidate.courseType ?: found.courseType,
                        customStartTime = candidate.customStartTime ?: found.customStartTime,
                        customEndTime = candidate.customEndTime ?: found.customEndTime,
                        creditProvided = candidate.creditProvided ?: found.creditProvided,
                        importedColor = found.importedColor ?: candidate.importedColor,
                        note = found.note.ifBlank { candidate.note }
                    )
                    if (merged != found) {
                        courseDao.updateCourse(merged.copy(updatedAt = System.currentTimeMillis()))
                        updated++
                    } else unchanged++
                    merged
                }
                if (sourceKey != null) {
                    updatedSourceIds.entries.removeAll { it.value == saved.id && it.key != sourceKey }
                    updatedSourceIds[sourceKey] = saved.id
                }
                segments.forEach { segment ->
                    segment.extras?.adjustments.orEmpty().forEach { change ->
                        val expected = change.toCourseAdjustment(saved)
                        expectedAdjustments.putIfAbsent(saved.id to expected.originalWeekNumber, expected)
                    }
                    saveExtras(segment, saved, mergeAdjustments = false)
                }
            }

            val adjustmentDao = db.courseAdjustmentDao()
            val pendingAdjustments = expectedAdjustments.toMutableMap()
            var reconciledAdjustments = 0
            adjustmentDao.getAdjustmentsByScheduleSync(scheduleId)
                .filter { it.originalCourseId in matched }
                .forEach { actual ->
                    val expected = pendingAdjustments.remove(actual.originalCourseId to actual.originalWeekNumber)
                    if (expected == null) {
                        adjustmentDao.deleteAdjustment(actual)
                        reconciledAdjustments++
                    } else if (adjustmentKey(expected) != adjustmentKey(actual)) {
                        adjustmentDao.updateAdjustment(expected.copy(id = actual.id, createdAt = actual.createdAt))
                        reconciledAdjustments++
                    }
                }
            pendingAdjustments.values.forEach {
                adjustmentDao.insertAdjustment(it)
                reconciledAdjustments++
            }

            AutoSyncResult(
                added = added,
                updated = updated,
                unchanged = unchanged,
                unmatchedLocal = existing.count { it.id !in matched },
                sourceCourseIds = updatedSourceIds,
                reconciledAdjustments = reconciledAdjustments
            )
        }
        WidgetRefreshHelper.notifyDataChanged(context)
        try { reminders.rescheduleAllReminders() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { AppLogger.e("教务同步", "课表已更新，提醒将在下次启动时重新安排", e) }
        return result
    }

    private suspend fun saveExtras(row: TransferCourse, course: Course, mergeAdjustments: Boolean = true) {
        val extras = row.extras ?: return
        val adjustments = db.courseAdjustmentDao()
        if (mergeAdjustments) extras.adjustments.forEach { change ->
            val proposed = change.toCourseAdjustment(course)
            val local = adjustments.getAdjustmentByCourseAndWeek(course.id, change.fromWeek)
            when {
                local == null -> adjustments.insertAdjustment(proposed)
                adjustmentKey(local) == adjustmentKey(proposed) -> Unit // 完全重复导入不触碰本地行。
                else -> Unit // 同一课程、同一原周已有本地调课；保留本地优先规则，不猜测覆盖。
            }
        }
        if (extras.exams.isEmpty()) return
        val examDao = db.examDao()
        // 考试没有稳定来源 ID：仅完整内容相同才视为重复，不按周次或类型猜测后覆盖本地考试。
        val existing = examDao.getExamsByCourse(course.id).first().mapTo(mutableSetOf(), ::examKey)
        extras.exams.forEach { test ->
            val slot = test.slot
            val exam = Exam(courseId = course.id, courseName = course.courseName,
                examType = test.type ?: "考试", weekNumber = test.week, dayOfWeek = slot?.day,
                startSection = slot?.startSection, sectionCount = slot?.startSection?.let { (slot.endSection ?: it) - it + 1 } ?: 2,
                examTime = test.time.orEmpty(), location = test.location.orEmpty(), seat = test.seat.orEmpty(),
                reminderEnabled = test.reminderEnabled ?: true, reminderDays = test.reminderDays ?: 3,
                note = test.note.orEmpty())
            if (existing.add(examKey(exam))) examDao.insertExam(exam)
        }
    }

    private fun examKey(exam: Exam) = exam.copy(id = 0, createdAt = 0, updatedAt = 0)

    private fun TransferAdjustment.toCourseAdjustment(course: Course): CourseAdjustment {
        val first = requireNotNull(slot.startSection)
        return CourseAdjustment(
            originalCourseId = course.id,
            scheduleId = course.scheduleId,
            originalWeekNumber = fromWeek,
            originalDayOfWeek = course.dayOfWeek,
            originalStartSection = course.startSection,
            originalSectionCount = course.sectionCount,
            newWeekNumber = toWeek,
            newDayOfWeek = slot.day,
            newStartSection = first,
            newSectionCount = (slot.endSection ?: first) - first + 1,
            newClassroom = location.orEmpty(),
            reason = reason.orEmpty(),
        )
    }

    private fun adjustmentKey(adjustment: CourseAdjustment) = adjustment.copy(id = 0, createdAt = 0, updatedAt = 0)

    /** 同原周存在不同调课时保留副本，其余关联记录迁入保留课程后再清理。调用方负责事务。 */
    private suspend fun mergeDuplicateCourse(duplicateId: Long, target: Course) {
        val adjustmentDao = db.courseAdjustmentDao()
        val changes = adjustmentDao.getAdjustmentsByCourse(duplicateId).first()
        val targetChanges = adjustmentDao.getAdjustmentsByCourse(target.id).first()
            .associateBy { it.originalWeekNumber }
        if (changes.any { change ->
            targetChanges[change.originalWeekNumber]?.let { current ->
                adjustmentKey(current) != adjustmentKey(change.copy(originalCourseId = target.id))
            } == true
        }) return

        changes.forEach { change ->
            if (change.originalWeekNumber in targetChanges) {
                adjustmentDao.deleteAdjustment(change)
            } else {
                adjustmentDao.updateAdjustment(change.copy(originalCourseId = target.id))
            }
        }
        val examDao = db.examDao()
        examDao.getExamsByCourse(duplicateId).first().forEach { exam ->
            examDao.updateExam(exam.copy(courseId = target.id))
        }
        val reminderDao = db.reminderDao()
        reminderDao.getRemindersByCourse(duplicateId).first().forEach { reminder ->
            reminderDao.updateReminder(reminder.copy(courseId = target.id))
        }
        db.courseDao().deleteCourseById(duplicateId)
    }

    /**
     * 课程身份键：只描述「同一门课的同一次上课」——名称、星期、开始节次与节数。
     * 刻意不含 weeks、教室与自定义时间：这些是会被教务更新或用户编辑改变的属性，
     * 一旦放进键里，同一门课就会在每次周次/教室变化后被当成新课插入，产生重复课程。
     */
    private data class CourseKey(val name: String, val day: Int, val start: Int, val count: Int)

    private fun courseKey(course: Course) = CourseKey(course.courseName.trim(), course.dayOfWeek,
        course.startSection, course.sectionCount)

    private data class SyncImport(val source: TransferCourse, val candidate: Course, val segments: List<TransferCourse>)

    /** 周段是同一次上课的多行描述，先统一后再判断来源唯一性；考试与调课仍逐行保存。 */
    private fun syncImports(transfer: TimetableTransfer, scheduleId: Long, times: List<ClassTime>): List<SyncImport> =
        transfer.courses.map { it to it.toCourse(scheduleId, times) }
            .groupBy { courseKey(it.second) }.values.map { segments ->
                val merged = segments.map { it.second }.reduce { previous, next ->
                    val weeks = (previous.weeks + next.weeks).distinct().sorted()
                    previous.copy(
                        weeks = weeks,
                        weekExpression = WeekParser.formatWeekList(weeks),
                        teacher = next.teacher.ifBlank { previous.teacher },
                        classroom = next.classroom.ifBlank { previous.classroom },
                        credit = if (next.creditProvided == true) next.credit else previous.credit,
                        creditProvided = next.creditProvided ?: previous.creditProvided,
                        courseCode = next.courseCode.ifBlank { previous.courseCode },
                        courseType = next.courseType ?: previous.courseType,
                        customStartTime = next.customStartTime ?: previous.customStartTime,
                        customEndTime = next.customEndTime ?: previous.customEndTime,
                        importedColor = previous.importedColor ?: next.importedColor,
                        note = previous.note.ifBlank { next.note }
                    )
                }
                val first = segments.first().first
                val source = first.copy(
                    weeks = merged.weeks,
                    details = (first.details ?: TransferDetails()).copy(teacher = merged.teacher, type = merged.courseType),
                    extras = (first.extras ?: TransferExtras()).copy(courseCode = merged.courseCode)
                )
                SyncImport(source, merged, segments.map { it.first })
            }

    private fun TransferCourse.toCourse(scheduleId: Long, times: List<ClassTime>): Course {
        val sections = slot.resolveSections(times.map {
            TransferTimeSlot(it.sectionNumber, it.startTime.toString(), it.endTime.toString())
        })
        val from = sections.start
        val start = slot.startClock()
        val end = slot.endClock()
        return Course(courseName = name, teacher = details?.teacher.orEmpty(), classroom = details?.location.orEmpty(),
            dayOfWeek = slot.day, startSection = from, sectionCount = sections.count, weeks = weeks,
            weekExpression = WeekParser.formatWeekList(weeks), scheduleId = scheduleId,
            credit = details?.credit ?: 0f, courseType = details?.type, creditProvided = details?.credit?.let { true },
            courseCode = extras?.courseCode.orEmpty(), note = extras?.note.orEmpty(),
            color = color ?: "#42A5F5", importedColor = color, customStartTime = start, customEndTime = end,
            reminderEnabled = extras?.reminderEnabled ?: true, reminderMinutes = extras?.reminderMinutes ?: 10)
    }

    private fun newestWeek(transfer: TimetableTransfer): Int = transfer.courses.maxOf { row ->
        maxOf(row.weeks.maxOrNull() ?: 1, row.extras?.exams?.maxOfOrNull { it.week } ?: 1,
            row.extras?.adjustments?.maxOfOrNull { it.toWeek } ?: 1)
    }

    private fun exportCourse(course: Course, changes: List<CourseAdjustment>, exams: List<Exam>) = TransferCourse(
        name = course.courseName, weeks = course.weeks.sorted(),
        slot = TransferSlot(course.dayOfWeek, course.startSection, course.startSection + course.sectionCount - 1,
            course.customStartTime?.toString(), course.customEndTime?.toString()),
        details = TransferDetails(course.teacher.nonBlank(), course.classroom.nonBlank(),
            course.credit.takeIf { course.creditProvided == true || it > 0f }, course.courseType).takeUnless { it == TransferDetails() },
        color = course.importedColor,
        extras = TransferExtras(course.courseCode.nonBlank(), course.note.nonBlank(), course.reminderEnabled, course.reminderMinutes,
            changes.map { TransferAdjustment(it.originalWeekNumber, it.newWeekNumber,
                TransferSlot(it.newDayOfWeek, it.newStartSection, it.newStartSection + it.newSectionCount - 1),
                it.newClassroom.nonBlank(), it.reason.nonBlank()) },
            exams.map { exam -> TransferExam(exam.weekNumber, exam.dayOfWeek?.let { day ->
                exam.startSection?.let { start -> TransferSlot(day, start, start + exam.sectionCount - 1) }
            }, exam.examType, exam.examTime.nonBlank(), exam.location.nonBlank(), exam.seat.nonBlank(), exam.note.nonBlank(),
                exam.reminderEnabled, exam.reminderDays) })
    )

    private fun String.nonBlank() = takeIf(String::isNotBlank)
}
