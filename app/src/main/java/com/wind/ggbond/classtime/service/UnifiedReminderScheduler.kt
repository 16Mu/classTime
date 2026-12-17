package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.withTransaction
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.data.repository.SettingsRepository
import com.wind.ggbond.classtime.domain.usecase.CourseOccurrences
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline
import com.wind.ggbond.classtime.domain.usecase.CourseLiveTimeline
import com.wind.ggbond.classtime.receiver.CourseReminderReceiver
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UnifiedReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CourseDatabase,
    private val settings: SettingsRepository,
    private val testAlarmManager: ReminderAlarmManager
) : IAlarmScheduler {
    private val alarm = context.getSystemService(AlarmManager::class.java)
    private val dao = db.reminderDao()
    private val lock = Mutex()
    private val runtime = context.getSharedPreferences("reminder_timeline", Context.MODE_PRIVATE)

    override suspend fun rescheduleAllReminders() = lock.withLock {
        val now = System.currentTimeMillis()
        val enabled = settings.isReminderEnabled()
        db.withTransaction {
            val schedule = db.scheduleDao().getCurrentSchedule()
            val oldRows = dao.getAllReminders()
            if (enabled && schedule != null) {
                val rows = db.courseDao().getAllCoursesBySchedule(schedule.id).first()
                val changes = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(schedule.id)
                val times = db.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName)
                val events = CourseReminderTimeline.create(schedule, rows, changes, times, now, ZoneId.systemDefault(),
                    includeActiveCourseEvents = CourseReminderNotifications.liveActive(context))
                // 单次删除的 workRequestId 含开始时间：课程时间变化后不再命中，本次裁剪即自然失效。
                val generated = events.map(Reminder::workRequestId).toSet()
                val suppressed = runtime.getStringSet(SUPPRESSED, emptySet()).orEmpty().intersect(generated)
                runtime.edit().putStringSet(SUPPRESSED, suppressed).apply()
                val previous = oldRows.associateBy { key(it) }
                // 只重排当前课表：其它课表遗留的提醒行不会再被调度，却仍会出现在提醒管理页与统计里，
                // 因此这里整体清空后按当前课表重建，而不是只删当前课表的行。
                dao.deleteAllReminders()
                dao.insertReminders(events.filter { it.workRequestId !in suppressed }.distinctBy(::key).map { event ->
                    val saved = previous[key(event)]
                    event.copy(isEnabled = saved?.isEnabled ?: true)
                })
            } else {
                // 总开关关闭或没有当前课表时同样清空，避免残留提醒继续统计或被再次调度。
                dao.deleteAllReminders()
            }
        }
        resetAlarm(now)
    }

    private fun key(row: Reminder): String = "${row.courseId}:${row.workRequestId.substringBeforeLast(':')}"

    private fun arm(time: Long?) {
        val intent = Intent(context, CourseReminderReceiver::class.java)
        intent.action = CourseReminderReceiver.ACTION_DUE
        if (time == null) {
            PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { alarm.cancel(it) }
            runtime.edit().remove("due").commit()
            return
        }
        val pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent.putExtra("due", time),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // 同步落盘，进程被杀死后 deliver() 仍能核对本次触发。
        runtime.edit().putLong("due", time).commit()
        try {
            ReminderAlarmSchedulingPolicy.schedule(
                canScheduleExact = { ReminderAlarmSchedulingPolicy.canScheduleExact(alarm) },
                exact = { alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending) },
                inexactAllowWhileIdle = { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending) },
                inexact = { alarm.set(AlarmManager.RTC_WAKEUP, time, pending) }
            )
        } catch (error: Exception) {
            AppLogger.e(TAG, "安排课程提醒闹钟失败", error)
        }
    }

    internal suspend fun deliver(trigger: Long) = lock.withLock {
        if (trigger <= 0 || trigger != runtime.getLong("due", 0)) return@withLock
        val now = System.currentTimeMillis()
        val enabled = settings.isReminderEnabled()
        val schedule = if (enabled) db.scheduleDao().getCurrentSchedule() else null
        // 从计划触发点查到现在，闹钟迟到多久都不会漏掉本次应投递的提醒。
        val due = if (schedule != null) dao.getDueReminders(trigger, now) else emptyList()
        resetAlarm(now)
        if (schedule == null || due.isEmpty()) return@withLock
        val courses = db.courseDao().getAllCoursesBySchedule(schedule.id).first()
        val changes = db.courseAdjustmentDao().getAdjustmentsByScheduleSync(schedule.id)
        val headsUp = settings.isHeadsUpNotificationEnabled()
        due.groupBy(Reminder::weekNumber).forEach { (week, events) ->
            val occurrences = CourseOccurrences.inWeek(courses, changes, week)
            events.forEach { row ->
                val originalWeek = row.workRequestId.split(':').getOrNull(2)?.toIntOrNull()
                val course = occurrences.firstOrNull {
                    it.course.id == row.courseId && (it.adjustment?.originalWeekNumber ?: week) == originalWeek
                }?.course ?: return@forEach
                val kind = CourseReminderTimeline.kind(row)
                CourseReminderNotifications.post(context, course, row, kind, headsUp)
            }
        }
    }

    override suspend fun scheduleCourseReminders(course: Course) = rescheduleAllReminders()
    override suspend fun scheduleAllCourseReminders(scheduleId: Long) = rescheduleAllReminders()
    override suspend fun rescheduleRemindersForAdjustment(adjustment: CourseAdjustment) = rescheduleAllReminders()
    override suspend fun updateReminderTime(courseId: Long, newReminderMinutes: Int) = rescheduleAllReminders()
    override suspend fun toggleCourseReminder(courseId: Long, enabled: Boolean) = rescheduleAllReminders()
    override suspend fun cancelCourseReminders(courseId: Long) = lock.withLock {
        dao.deleteRemindersByCourse(courseId)
        resetAlarm()
    }
    override suspend fun cancelAllCourseReminders(scheduleId: Long) = lock.withLock {
        dao.deleteRemindersBySchedule(scheduleId)
        resetAlarm()
    }
    override suspend fun cancelAllReminders() = lock.withLock {
        dao.deleteAllReminders()
        arm(null)
        CourseReminderNotifications.cancelLive(context)
    }
    override suspend fun cleanExpiredReminders() = lock.withLock {
        val now = System.currentTimeMillis()
        val schedule = if (settings.isReminderEnabled() && CourseReminderNotifications.liveActive(context)) {
            db.scheduleDao().getCurrentSchedule()
        } else null
        val retainedKeys = schedule?.let {
            CourseReminderTimeline.create(it, db.courseDao().getAllCoursesBySchedule(it.id).first(),
                db.courseAdjustmentDao().getAdjustmentsByScheduleSync(it.id),
                db.classTimeDao().getClassTimesByConfigSync(it.classTimeConfigName), now, ZoneId.systemDefault(),
                includeActiveCourseEvents = true).map(::key).toSet()
        }.orEmpty()
        // 已触发的课前提醒仍控制正在展示的实时通知，课程结束前保留其单次开关。
        val rows = dao.getAllReminders()
        val retainedIds = rows.filter { key(it) in retainedKeys }.map(Reminder::id).toSet()
        // 先在内存中排除保留项，再按 SQLite 绑定参数上限分批删除，避免 retainedIds 过长。
        rows.filter { it.triggerTime < now && it.id !in retainedIds }.map(Reminder::id)
            .chunked(DB_BATCH_SIZE).forEach { ids -> dao.deleteRemindersByIds(ids) }
        resetAlarm(now)
    }
    override suspend fun toggleSingleReminder(reminder: Reminder, enabled: Boolean) = lock.withLock {
        dao.updateReminder(reminder.copy(isEnabled = enabled))
        resetAlarm()
    }
    override suspend fun deleteSingleReminder(reminder: Reminder) = lock.withLock {
        // 记录被单次删除的请求，避免下一次重排把它重新生成。
        runtime.edit().putStringSet(SUPPRESSED,
            runtime.getStringSet(SUPPRESSED, emptySet()).orEmpty() + reminder.workRequestId).apply()
        dao.deleteReminder(reminder)
        resetAlarm()
    }

    private suspend fun resetAlarm(now: Long = System.currentTimeMillis()) {
        val enabled = settings.isReminderEnabled()
        val schedule = if (enabled && CourseReminderNotifications.liveActive(context)) db.scheduleDao().getCurrentSchedule() else null
        val live = schedule?.let {
            CourseLiveTimeline.create(it, db.courseDao().getAllCoursesBySchedule(it.id).first(),
                db.courseAdjustmentDao().getAdjustmentsByScheduleSync(it.id),
                db.classTimeDao().getClassTimesByConfigSync(it.classTimeConfigName), now, ZoneId.systemDefault(), dao.getAllReminders())
        }
        CourseReminderNotifications.refreshLive(context, live?.current, now)
        arm(listOfNotNull(if (enabled) dao.nextActiveReminderTime(now) else null, live?.nextChange).minOrNull())
    }

    override suspend fun getTodayReminders(): List<Reminder> {
        val today = LocalDate.now().atStartOfDay(ZoneId.systemDefault())
        return dao.getRemindersInTimeRange(today.toInstant().toEpochMilli(), today.plusDays(1).toInstant().toEpochMilli() - 1)
    }

    override suspend fun getUpcomingReminders(): List<Reminder> {
        val now = System.currentTimeMillis()
        return dao.getRemindersInTimeRange(now, now + 60 * 60_000L)
    }

    override suspend fun getReminderStats(): IAlarmScheduler.ReminderStats {
        val rows = dao.getAllReminders()
        val now = System.currentTimeMillis()
        val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
        val upcoming = dao.getRemindersInTimeRange(tomorrow.toInstant().toEpochMilli(),
            tomorrow.plusDays(7).toInstant().toEpochMilli() - 1)
        return IAlarmScheduler.ReminderStats(rows.size, rows.count { it.triggerTime > now },
            getTodayReminders().size, upcoming.size)
    }

    override fun scheduleTestAlarm(courseId: Long, weekNumber: Int, triggerTime: Long, isNextCourse: Boolean,
        currentCourseName: String, isSameCourseClassroom: Boolean, isClassEnd: Boolean): Boolean {
        val intent = Intent(context, CourseReminderReceiver::class.java)
        intent.action = CourseReminderReceiver.ACTION_TEST
        intent.putExtra("course", courseId).putExtra("week", weekNumber).putExtra("end", isClassEnd).putExtra("next", isNextCourse)
        val code = ReminderAlarmManager.generateTestRequestCode(courseId, weekNumber, isNextCourse, isClassEnd)
        return testAlarmManager.setAlarm(code, intent, triggerTime)
    }

    internal suspend fun test(intent: Intent) {
        val course = db.courseDao().getCourseById(intent.getLongExtra("course", 0)) ?: return
        val kind = when {
            intent.getBooleanExtra("end", false) -> CourseReminderTimeline.Kind.END
            intent.getBooleanExtra("next", false) -> CourseReminderTimeline.Kind.NEXT
            else -> CourseReminderTimeline.Kind.START
        }
        val now = System.currentTimeMillis()
        val row = Reminder(courseId = course.id, weekNumber = intent.getIntExtra("week", 1), dayOfWeek = course.dayOfWeek,
            triggerTime = now, workRequestId = "test")
        if (CourseReminderNotifications.liveActive(context)) {
            val start = if (kind == CourseReminderTimeline.Kind.END) now - 60_000 else now + 300_000
            CourseReminderNotifications.refreshLive(context, CourseLiveTimeline.Entry(course, start, now + 600_000), now)
        } else CourseReminderNotifications.post(context, course, row, kind, settings.isHeadsUpNotificationEnabled())
    }

    companion object {
        private const val TAG = "UnifiedReminderScheduler"
        private const val REQUEST_CODE = 8416
        private const val SUPPRESSED = "suppressed"
        private const val DB_BATCH_SIZE = 900
    }
}
