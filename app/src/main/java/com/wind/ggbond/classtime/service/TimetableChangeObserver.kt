package com.wind.ggbond.classtime.service

import android.content.Context
import androidx.room.InvalidationTracker
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.widget.WidgetRefreshHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 监听已提交的课表变化，覆盖设置、调课、导入及切换课表的全部写入入口。 */
@Singleton
class TimetableChangeObserver @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CourseDatabase,
    private val reminders: IAlarmScheduler,
    private val themes: com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager,
) {
    private val changes = Channel<Unit>(Channel.CONFLATED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val observer = object : InvalidationTracker.Observer("courses", "course_adjustments", "class_times", "schedules") {
        override fun onInvalidated(tables: Set<String>) { changes.trySend(Unit) }
    }
    fun start() {
        db.invalidationTracker.addObserver(observer)
        scope.launch {
            com.wind.ggbond.classtime.data.datastore.DataStoreManager.getSettingsDataStore(context).data
                .map { it[com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys.SHOW_WEEKEND_KEY] ?: true }
                .distinctUntilChanged().drop(1).collect { WidgetRefreshHelper.notifyDataChanged(context) }
        }
        scope.launch {
            themes.wallpapers.map { library ->
                Triple(library.active?.id, library.seedColor, library.active?.courseColors ?: library.defaultCourseColors)
            }.distinctUntilChanged().drop(1).collect { WidgetRefreshHelper.notifyDataChanged(context) }
        }
        scope.launch {
            for (change in changes) {
                // 批量作息写入只在最后一次提交后更新，避免渲染半套时间。
                delay(150)
                while (changes.tryReceive().isSuccess) { }
                WidgetRefreshHelper.notifyDataChanged(context)
                try { reminders.rescheduleAllReminders() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { com.wind.ggbond.classtime.util.AppLogger.e("课表更新", "重排提醒失败", e) }
            }
        }
    }
}
