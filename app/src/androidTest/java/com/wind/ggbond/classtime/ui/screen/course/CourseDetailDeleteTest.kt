package com.wind.ggbond.classtime.ui.screen.course

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class CourseDetailDeleteTest {
    @Test
    fun 删除失败时保留全部关联记录且重试成功后一起删除() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        try {
            val courses = CourseUseCase(CourseRepository(context, db.courseDao()))
            val scheduleId = db.scheduleDao().insertSchedule(Schedule(name = "课程详情测试"))
            val row = Course(courseName = "高等数学", dayOfWeek = 1, startSection = 1, scheduleId = scheduleId)
            val course = row.copy(id = db.courseDao().insertCourse(row))
            val reminderId = db.reminderDao().insertReminder(
                Reminder(courseId = course.id, weekNumber = 1, dayOfWeek = 1, triggerTime = 1L)
            )
            val examId = db.examDao().insertExam(
                Exam(courseId = course.id, courseName = course.courseName, examType = "期末考试", weekNumber = 12)
            )
            db.courseAdjustmentDao().insertAdjustment(
                CourseAdjustment(
                    originalCourseId = course.id, scheduleId = scheduleId,
                    originalWeekNumber = 1, originalDayOfWeek = 1, originalStartSection = 1, originalSectionCount = 1,
                    newWeekNumber = 2, newDayOfWeek = 1, newStartSection = 1, newSectionCount = 1
                )
            )

            // SQLite 在外键联动后执行 AFTER DELETE，让本次删除在最后一步失败。
            val sql = db.openHelper.writableDatabase
            sql.execSQL("""
                CREATE TRIGGER reject_course_delete AFTER DELETE ON courses
                BEGIN SELECT RAISE(ABORT, '模拟课程删除失败'); END
            """.trimIndent())
            try {
                courses.deleteCourse(course)
                fail("课程删除被拒绝时应向调用方报告失败")
            } catch (_: SQLiteConstraintException) {
                assertNotNull(db.courseDao().getCourseById(course.id))
                assertNotNull(db.reminderDao().getReminderById(reminderId))
                assertNotNull(db.examDao().getExamById(examId))
                assertNotNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(course.id, 1))
            }

            sql.execSQL("DROP TRIGGER reject_course_delete")
            courses.deleteCourse(course)
            assertNull(db.courseDao().getCourseById(course.id))
            assertNull(db.reminderDao().getReminderById(reminderId))
            assertNull(db.examDao().getExamById(examId))
            assertNull(db.courseAdjustmentDao().getAdjustmentByCourseAndWeek(course.id, 1))
            assertNotNull(db.scheduleDao().getScheduleById(scheduleId))
        } finally {
            db.close()
        }
    }
}
