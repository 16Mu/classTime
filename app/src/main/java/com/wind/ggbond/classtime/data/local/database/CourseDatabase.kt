package com.wind.ggbond.classtime.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.wind.ggbond.classtime.data.local.converter.Converters
import com.wind.ggbond.classtime.data.local.dao.*
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule

/**
 * 课程数据库
 */
@Database(
    entities = [
        Course::class,
        ClassTime::class,
        Schedule::class,
        CourseAdjustment::class,
        Exam::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class CourseDatabase : RoomDatabase() {
    
    abstract fun courseDao(): CourseDao
    abstract fun classTimeDao(): ClassTimeDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun courseAdjustmentDao(): CourseAdjustmentDao
    abstract fun examDao(): ExamDao
    
    companion object {
        const val DATABASE_NAME = "course_schedule.db"
    }
}
