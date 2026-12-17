package com.wind.ggbond.classtime.data.local.dao

import androidx.room.*
import com.wind.ggbond.classtime.data.local.entity.Course
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {

    @Query("SELECT * FROM courses ORDER BY scheduleId, dayOfWeek, startSection")
    suspend fun getAllCourses(): List<Course>

    @Query("SELECT * FROM courses WHERE scheduleId = :scheduleId ORDER BY dayOfWeek, startSection")
    fun getAllCoursesBySchedule(scheduleId: Long): Flow<List<Course>>

    @Query("SELECT * FROM courses WHERE scheduleId = :scheduleId AND dayOfWeek = :dayOfWeek ORDER BY startSection")
    fun getCoursesByDay(scheduleId: Long, dayOfWeek: Int): Flow<List<Course>>

    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseById(courseId: Long): Course?

    @Query("SELECT * FROM courses WHERE id = :courseId")
    fun getCourseByIdFlow(courseId: Long): Flow<Course?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: Course): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourses(courses: List<Course>): List<Long>

    @Update
    suspend fun updateCourse(course: Course)

    @Update
    suspend fun updateCourses(courses: List<Course>)

    /**
     * 批量切换某课表的提醒开关。
     * 关闭时保留每门课已设置的提前分钟数；开启时只把未设置（<=0）的分钟数补成默认值。
     */
    @Query("""
        UPDATE courses
        SET reminderEnabled = :enabled,
            reminderMinutes = CASE WHEN :enabled AND reminderMinutes <= 0 THEN :minutes ELSE reminderMinutes END,
            updatedAt = :updatedAt
        WHERE scheduleId = :scheduleId
        AND (reminderEnabled != :enabled OR (:enabled AND reminderMinutes <= 0))
    """)
    suspend fun updateReminderBySchedule(scheduleId: Long, enabled: Boolean, minutes: Int, updatedAt: Long): Int

    @Query("DELETE FROM courses WHERE id IN (:ids)")
    suspend fun deleteCoursesByIds(ids: List<Long>)

    @Delete
    suspend fun deleteCourse(course: Course)

    @Query("DELETE FROM courses WHERE scheduleId = :scheduleId")
    suspend fun deleteAllCoursesBySchedule(scheduleId: Long)

    /**
     * 删除某课程在指定周相关的调课记录。
     * originalWeekNumber 或 newWeekNumber 命中该周时都视为依赖该课次。
     */
    @Query("""
        DELETE FROM course_adjustments
        WHERE originalCourseId = :courseId
        AND (originalWeekNumber = :weekNumber OR newWeekNumber = :weekNumber)
    """)
    suspend fun deleteWeekAdjustments(courseId: Long, weekNumber: Int): Int

    /** 删除课程，并在同一事务内清理其在该周的调课记录。 */
    @Transaction
    suspend fun deleteCourseAndAdjustmentsForWeek(course: Course, weekNumber: Int) {
        deleteWeekAdjustments(course.id, weekNumber)
        deleteCourse(course)
    }

    /** 更新课程周次，并在同一事务内清理其在该周的调课记录。 */
    @Transaction
    suspend fun updateCourseAndAdjustmentsForWeek(course: Course, weekNumber: Int) {
        deleteWeekAdjustments(course.id, weekNumber)
        updateCourse(course)
    }

    @Query("DELETE FROM courses WHERE id = :courseId")
    suspend fun deleteCourseById(courseId: Long)

    @Query("""
        SELECT * FROM courses 
        WHERE scheduleId = :scheduleId 
        AND dayOfWeek = :dayOfWeek 
        AND startSection < :endSection 
        AND (startSection + sectionCount) > :startSection
    """)
    suspend fun getCoursesInTimeRange(
        scheduleId: Long,
        dayOfWeek: Int,
        startSection: Int,
        endSection: Int
    ): List<Course>

    @Transaction
    suspend fun replaceCoursesForSchedule(scheduleId: Long, courses: List<Course>) {
        deleteAllCoursesBySchedule(scheduleId)
        insertCourses(courses)
    }
}
