package com.wind.ggbond.classtime.ui.screen.course

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ExamRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.usecase.CourseUseCase
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.components.CourseDetailBottomSheet
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

class CourseDetailWriteFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun 弹层编辑写入失败保留表单且重试成功才关闭(): Unit = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val db = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val visible = mutableStateOf(true)
        val courses = CourseRepository(context, db.courseDao())
        val reminders = Proxy.newProxyInstance(IAlarmScheduler::class.java.classLoader,
            arrayOf(IAlarmScheduler::class.java)) { _, _, _ -> Unit } as IAlarmScheduler
        val viewModel = CourseDetailViewModel(context, courses, CourseUseCase(courses),
            ScheduleRepository(db.scheduleDao()), ExamRepository(db.examDao()), reminders)
        try {
            val scheduleId = db.scheduleDao().insertCurrentSchedule(Schedule(name = "详情写入验收"))
            val courseId = db.courseDao().insertCourse(Course(
                courseName = "原课程名称", dayOfWeek = 1, startSection = 1, scheduleId = scheduleId,
                weeks = (1..16).toList(), weekExpression = "1-16周"
            ))
            val sql = db.openHelper.writableDatabase
            sql.execSQL("""
                CREATE TRIGGER reject_course_update AFTER UPDATE ON courses
                BEGIN SELECT RAISE(ABORT, '模拟课程保存失败'); END
            """.trimIndent())
            compose.setContent {
                MaterialTheme {
                    if (visible.value) {
                        CourseDetailBottomSheet(
                            courseId = courseId,
                            onDismiss = { visible.value = false },
                            onDelete = {},
                            startInEditMode = true,
                            viewModel = viewModel
                        )
                    } else Text("详情已关闭")
                }
            }

            compose.waitUntil(10_000) { viewModel.course.value?.id == courseId }
            compose.onNodeWithText("课程名称 *").performScrollTo().performTextReplacement("重试后保存的课程")
            compose.onNodeWithContentDescription("保存").performClick()
            compose.waitUntil(10_000) { viewModel.writeState.value?.status == DetailWriteStatus.Failed }
            compose.onNodeWithText("保存失败，请重试").assertIsDisplayed()
            compose.onNodeWithContentDescription("保存").assertIsEnabled()
            compose.onNodeWithText("重试后保存的课程").assertIsDisplayed()
            assertEquals("原课程名称", db.courseDao().getCourseById(courseId)?.courseName)
            screenshot("edit-failed-kept-form.png")

            sql.execSQL("DROP TRIGGER reject_course_update")
            compose.onNodeWithContentDescription("保存").performClick()
            compose.waitUntil(10_000) { !visible.value }
            compose.onNodeWithText("详情已关闭").assertIsDisplayed()
            assertEquals("重试后保存的课程", db.courseDao().getCourseById(courseId)?.courseName)
        } catch (error: Throwable) {
            runCatching { screenshot("edit-flow-failure.png") }
            throw error
        } finally {
            compose.runOnUiThread {
                visible.value = false
                viewModel.viewModelScope.cancel()
            }
            compose.waitForIdle()
            db.close()
        }
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) { "无法获取详情验收截图" }
        try {
            val directory = File(instrumentation.targetContext.filesDir, "detail-write-review").apply { mkdirs() }
            File(directory, name).outputStream().use {
                check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) { "详情验收截图保存失败" }
            }
        } finally {
            image.recycle()
        }
    }
}
