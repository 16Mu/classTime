package com.wind.ggbond.classtime.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.*
import android.os.Build
import android.os.PowerManager
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.compose
import androidx.work.*
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.R
import com.wind.ggbond.classtime.service.contract.IWidgetRefresher
import com.wind.ggbond.classtime.util.AppLogger
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDateTime
import java.time.ZoneId

object WidgetRefreshHelper : IWidgetRefresher {
    internal val providers = listOf(TodayCourseWidgetReceiver::class.java, NextClassWidgetReceiver::class.java,
        WeekGridViewWidgetReceiver::class.java, LargeTodayCourseWidgetProvider::class.java,
        TomorrowCourseWidgetReceiver::class.java, CompactListViewWidgetReceiver::class.java, WeekOverviewWidgetReceiver::class.java)
    private const val PERIODIC = "widget_periodic_refresh"
    internal const val CLOCK_ACTION = BuildConfig.APPLICATION_ID + ".WIDGET_CLOCK"
    // 沿用旧 PendingIntent action，升级后可取消设备上已排入的分钟闹钟。
    internal const val MINUTE_ACTION = BuildConfig.APPLICATION_ID + ".WIDGET_PROGRESS"
    private val clockLock = Mutex()

    override fun hasActiveWidgets(context: Context): Boolean = providers.any {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, it)).isNotEmpty()
    }
    override fun refreshAllWidgets(context: Context) {
        if (!hasActiveWidgets(context)) return
        WorkManager.getInstance(context).enqueueUniqueWork("widget_data_refresh", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetRefreshWorker>().build())
    }
    fun notifyDataChanged(context: Context) = refreshAllWidgets(context)

    override fun startPeriodicRefresh(context: Context) {
        // 系统 provider 的定期刷新负责兜底；取消旧的每十五分钟重复任务。
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        refreshAllWidgets(context)
    }
    override fun stopPeriodicRefresh(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork("widget_data_refresh")
        stopNextClock(context)
    }
    internal fun stopNextClock(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(tickIntent(context, CLOCK_ACTION))
        alarms.cancel(tickIntent(context, MINUTE_ACTION))
        clockStore(context).edit().clear().apply()
    }

    internal suspend fun refreshNow(context: Context) = clockLock.withLock { refreshLocked(context) }

    private suspend fun refreshLocked(context: Context) {
        if (!hasActiveWidgets(context)) { stopPeriodicRefresh(context); return }
        val manager = AppWidgetManager.getInstance(context)
        val glance = GlanceAppWidgetManager(context)
        val targets = buildList {
            // 下节课没有列表服务或 lambda 点击，直接生成系统 RemoteViews，避免等待后台任务队列。
            nextIds(context).forEach { add(WidgetRefreshTarget(NextClassWidgetReceiver::class.java, it)) }
            providers.filter { it != NextClassWidgetReceiver::class.java }.forEach { provider ->
                manager.getAppWidgetIds(ComponentName(context, provider)).forEach { add(WidgetRefreshTarget(provider, it)) }
            }
        }
        refreshWidgetInstances(
            targets = targets,
            update = { target ->
                val glanceId = glance.getGlanceIdBy(target.id)
                if (target.provider == NextClassWidgetReceiver::class.java) {
                    val views = NextClassWidget().compose(context, glanceId, manager.getAppWidgetOptions(target.id))
                    manager.updateAppWidget(target.id, views)
                } else {
                    val widget = when (target.provider) {
                        WeekGridViewWidgetReceiver::class.java, WeekOverviewWidgetReceiver::class.java -> WeekGridViewWidget()
                        else -> TodayCourseWidget()
                    }
                    widget.update(context, glanceId)
                }
            },
            finish = {
                if (nextIds(context).isEmpty()) stopNextClock(context) else scheduleNextChange(context)
            },
            onFailure = { target, error ->
                val operation = if (target == null) "时钟重排失败" else "小组件更新失败：${target.id}"
                AppLogger.e("桌面课表", operation, error)
            }
        )
    }

    internal suspend fun onClock(context: Context, minuteTick: Boolean) = clockLock.withLock {
        val store = clockStore(context)
        val now = System.currentTimeMillis()
        val boundary = store.getLong("boundary", 0)
        val target = store.getLong("countdownTarget", 0)
        val start = store.getLong("start", 0)
        val end = store.getLong("end", 0)
        val accent = widgetAccent(parseCourseColor(store.getString("courseColor", null)), isWidgetDark(context)).toArgb()
        if (!minuteTick || now >= boundary || (target > 0 && now >= target)) {
            refreshLocked(context)
        } else {
            val ids = nextIds(context)
            if (ids.isEmpty()) {
                stopNextClock(context)
                return@withLock
            }
            // 分钟数和进度只更新对应系统控件，不查询数据库、不重建布局；RTC 闹钟不唤醒熄屏设备。
            if (context.getSystemService(PowerManager::class.java).isInteractive) {
                if (target > now) {
                    val countdown = RemoteViews(context.packageName, R.layout.widget_countdown).apply {
                        setTextViewText(R.id.widget_countdown, widgetCountdownMinutes(now, target).toString())
                        setTextColor(R.id.widget_countdown, accent)
                        setTextColor(R.id.widget_countdown_minute_unit, accent)
                    }
                    AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(ids, countdown)
                }
                if (start > 0 && end > start && now in start until end) {
                    val track = if (isWidgetDark(context)) WidgetColors.accentBgNight else WidgetColors.accentBgDay
                    val progress = RemoteViews(context.packageName, R.layout.widget_course_progress).apply {
                        setImageViewBitmap(R.id.widget_course_progress,
                            widgetProgressImage(widgetProgressValue(start, end, now), accent, track.toArgb()))
                    }
                    AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(ids, progress)
                }
            }
            val tickLimit = if (target > 0) minOf(target, boundary) else minOf(end, boundary)
            scheduleMinuteTick(context, now, tickLimit)
        }
    }

    private suspend fun scheduleNextChange(context: Context) {
        val now = LocalDateTime.now()
        val snapshot = WidgetDataProvider.current(context)
        val plan = widgetClockPlan(snapshot?.timetable, now)
        val course = snapshot?.timetable?.next(now)
        val courseColor = course?.let { snapshot.colors[it.course.courseName] ?: it.course.color }
        val zone = ZoneId.systemDefault()
        fun LocalDateTime.millis() = atZone(zone).toInstant().toEpochMilli()
        val boundary = plan.boundary.millis()
        val countdownTarget = plan.countdownTarget?.millis() ?: 0
        val start = plan.progress?.start?.millis() ?: 0
        val end = plan.progress?.end?.millis() ?: 0
        // 进程退出后，系统广播仍可读取当前时间段，且不会持有数据库或界面连接。
        clockStore(context).edit().putLong("boundary", boundary).putLong("countdownTarget", countdownTarget)
            .putLong("start", start).putLong("end", end).putString("courseColor", courseColor).commit()
        setAlarm(context, boundary, CLOCK_ACTION)
        val alarms = context.getSystemService(AlarmManager::class.java)
        alarms.cancel(tickIntent(context, MINUTE_ACTION))
        val tickLimit = if (countdownTarget > 0) minOf(countdownTarget, boundary) else minOf(end, boundary)
        if (tickLimit > 0 && nextIds(context).isNotEmpty()) scheduleMinuteTick(context, now.millis(), tickLimit)
    }

    private fun scheduleMinuteTick(context: Context, now: Long, limit: Long) {
        nextWidgetProgressTick(now, limit)?.let { setAlarm(context, it, MINUTE_ACTION) }
    }
    private fun setAlarm(context: Context, time: Long, action: String) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        // RTC 不唤醒休眠设备；精确权限缺失时遵循系统合并调度，恢复权限后重排。
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            try { alarms.setExact(AlarmManager.RTC, time, tickIntent(context, action)); return }
            catch (_: SecurityException) { /* 权限可能在查询后被用户撤销。 */ }
        }
        alarms.set(AlarmManager.RTC, time, tickIntent(context, action))
    }
    private fun nextIds(context: Context) = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, NextClassWidgetReceiver::class.java))
    private fun clockStore(context: Context) = context.getSharedPreferences("widget_clock", Context.MODE_PRIVATE)
    private fun tickIntent(context: Context, action: String) = PendingIntent.getBroadcast(context, 0,
        Intent(context, WidgetClockReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

class WidgetRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        WidgetRefreshHelper.refreshNow(applicationContext)
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (e: Exception) {
        AppLogger.e("桌面课表", "刷新失败", e)
        if (shouldRetryWidgetRefresh(runAttemptCount)) Result.retry() else Result.failure()
    }
}

class WidgetClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try { WidgetRefreshHelper.onClock(context.applicationContext, intent.action == WidgetRefreshHelper.MINUTE_ACTION) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                AppLogger.e("桌面课表", "时钟刷新失败", e)
                WidgetRefreshHelper.refreshAllWidgets(context)
            } finally { pending.finish() }
        }
    }
}

private data class WidgetRefreshTarget(val provider: Class<*>, val id: Int)

internal suspend fun <T> refreshWidgetInstances(
    targets: Iterable<T>,
    update: suspend (T) -> Unit,
    finish: suspend () -> Unit,
    onFailure: (T?, Exception) -> Unit,
) {
    val failures = mutableListOf<Exception>()
    for (target in targets) {
        try {
            update(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failures += e
            onFailure(target, e)
        }
    }
    try {
        finish()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failures += e
        onFailure(null, e)
    }
    failures.firstOrNull()?.let { throw it }
}

private const val MAX_WIDGET_REFRESH_RETRIES = 2

internal fun shouldRetryWidgetRefresh(runAttemptCount: Int): Boolean =
    runAttemptCount < MAX_WIDGET_REFRESH_RETRIES
