package com.wind.ggbond.classtime.data.repository

import androidx.room.withTransaction
import androidx.room.InvalidationTracker
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.domain.usecase.TimetableResolver
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 后台消费者与界面共用领域解析；数据库读取在一个事务中完成。 */
@Singleton
internal class TimetableQuery @Inject constructor(
    private val database: CourseDatabase,
    private val themes: BackgroundThemeManager,
) {
    data class Snapshot(val timetable: TimetableResolver, val colors: Map<String, String>)

    /** Glance 会复用仍在运行的会话，刷新期间也要持续观察已提交的数据。 */
    fun observeCurrent(): Flow<Snapshot?> {
        val changes = callbackFlow {
            val observer = object : InvalidationTracker.Observer("courses", "course_adjustments", "class_times", "schedules") {
                override fun onInvalidated(tables: Set<String>) { trySend(Unit) }
            }
            database.invalidationTracker.addObserver(observer)
            trySend(Unit)
            awaitClose { database.invalidationTracker.removeObserver(observer) }
        }.conflate()
        val colors = themes.wallpapers.map { library ->
            Triple(library.active?.id, library.seedColor, library.active?.courseColors ?: library.defaultCourseColors)
        }.distinctUntilChanged()
        return combine(changes, colors) { _, _ -> current() }.flowOn(Dispatchers.IO)
    }

    suspend fun current(): Snapshot? {
        val rows = database.withTransaction {
            val schedule = database.scheduleDao().getCurrentSchedule() ?: return@withTransaction null
            val courses = database.courseDao().getAllCoursesBySchedule(schedule.id).first()
            val changes = database.courseAdjustmentDao().getAdjustmentsByScheduleSync(schedule.id)
            val times = database.classTimeDao().getClassTimesByConfigSync(schedule.classTimeConfigName)
            TimetableResolver(schedule, courses, changes, times) to courses
        } ?: return null
        val theme = themes.observeCourseTheme(rows.first.schedule.id).first()
        return Snapshot(rows.first, WallpaperCoursePalette.colors(rows.second, theme))
    }
}
