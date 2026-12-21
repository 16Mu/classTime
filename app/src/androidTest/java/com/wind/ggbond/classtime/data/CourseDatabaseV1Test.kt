package com.wind.ggbond.classtime.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Schedule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CourseDatabaseV1Test {
    @Test
    fun 新建v1数据库仅包含目标表和字段且外键级联删除正常() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "course-database-v1-test"
        context.deleteDatabase(name)
        val db = Room.databaseBuilder(context, CourseDatabase::class.java, name).build()
        try {
            val sqlite = db.openHelper.writableDatabase
            assertEquals("CourseDatabase 版本应为 1", 1, sqlite.version)

            val tables = sqlite.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            val expectedTables = setOf("schedules", "courses", "class_times", "course_adjustments", "exams")
            assertTrue("v1 数据库应包含全部核心业务表：$expectedTables，实际：$tables", tables.containsAll(expectedTables))
            assertFalse("v1 数据库不应包含已移除的 reminders 表", "reminders" in tables)

            val courseColumns = sqlite.query("PRAGMA table_info(courses)").use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow("name")
                buildSet { while (cursor.moveToNext()) add(cursor.getString(nameIndex)) }
            }
            assertFalse("courses 表不应包含 reminderEnabled 列", "reminderEnabled" in courseColumns)
            assertFalse("courses 表不应包含 reminderMinutes 列", "reminderMinutes" in courseColumns)

            val start = LocalDate.of(2026, 9, 1)
            val scheduleId = db.scheduleDao().insertCurrentSchedule(
                Schedule(
                    name = "v1 测试课表",
                    startDate = start,
                    endDate = start.plusWeeks(20),
                    totalWeeks = 20,
                )
            )
            db.classTimeDao().insertClassTime(
                ClassTime(
                    sectionNumber = 1,
                    startTime = LocalTime.of(8, 0),
                    endTime = LocalTime.of(8, 45),
                )
            )
            val courseRow = Course(
                scheduleId = scheduleId,
                courseName = "高等数学",
                teacher = "王老师",
                classroom = "教学楼 101",
                dayOfWeek = 1,
                startSection = 1,
                sectionCount = 2,
                weeks = listOf(1, 2, 3),
                weekExpression = "1-3周",
            )
            val course = courseRow.copy(id = db.courseDao().insertCourse(courseRow))
            val adjustmentId = db.courseAdjustmentDao().insertAdjustment(
                CourseAdjustment(
                    originalCourseId = course.id,
                    scheduleId = scheduleId,
                    originalWeekNumber = 1,
                    originalDayOfWeek = 1,
                    originalStartSection = 1,
                    originalSectionCount = 2,
                    newWeekNumber = 2,
                    newDayOfWeek = 3,
                    newStartSection = 3,
                    newSectionCount = 2,
                    newClassroom = "教学楼 202",
                    reason = "临时调课",
                )
            )
            val examId = db.examDao().insertExam(
                Exam(
                    courseId = course.id,
                    courseName = course.courseName,
                    examType = "期末考试",
                    weekNumber = 18,
                    dayOfWeek = 2,
                    startSection = 1,
                    sectionCount = 2,
                    location = "考场 101",
                )
            )

            sqlite.query("PRAGMA foreign_key_check").use { cursor ->
                assertFalse("插入数据后不应存在外键约束违反", cursor.moveToFirst())
            }
            assertTrue(adjustmentId > 0L)
            assertNotNull(db.examDao().getExamById(examId))
            assertNotNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(course.id, 1))

            db.courseDao().deleteCourse(course)

            sqlite.query("PRAGMA foreign_key_check").use { cursor ->
                assertFalse("级联删除后不应存在外键约束违反", cursor.moveToFirst())
            }
            assertNull("删除课程后应移除课程本身", db.courseDao().getCourseById(course.id))
            assertNull("删除课程后应级联删除关联考试", db.examDao().getExamById(examId))
            assertNull("删除课程后应级联删除关联调课", db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(course.id, 1))
            assertNotNull("删除课程不应删除所属课表", db.scheduleDao().getScheduleById(scheduleId))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
