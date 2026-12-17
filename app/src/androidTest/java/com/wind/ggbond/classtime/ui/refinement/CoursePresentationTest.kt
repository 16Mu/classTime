package com.wind.ggbond.classtime.ui.refinement

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.*
import com.wind.ggbond.classtime.ui.screen.main.components.*
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class CoursePresentationTest {
    @get:Rule val compose = createComposeRule()
    private val monday = LocalDate.of(2026, 12, 7)
    private val courses = listOf(
        Course(id = 1, courseName = "嵌入式技术及应用", classroom = "电子产品开发综合实训室1", teacher = "徐老师", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1), color = "#DBB6EE"),
        Course(id = 2, courseName = "EDA技术与应用", classroom = "电子产品开发综合实训室1", teacher = "包老师", dayOfWeek = 1, startSection = 7, sectionCount = 4, weeks = listOf(1), color = "#ACCC88"))
    private val times = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8,30), endTime = LocalTime.of(9,10)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(9,20), endTime = LocalTime.of(10,0)),
        ClassTime(sectionNumber = 7, startTime = LocalTime.of(14,30), endTime = LocalTime.of(15,10)),
        ClassTime(sectionNumber = 10, startTime = LocalTime.of(17,10), endTime = LocalTime.of(17,50)))

    @Test fun 时间前进后状态逐门更新且今日页展示完整地点() {
        var now by mutableStateOf(monday.atTime(9,0))
        var dark by mutableStateOf(false)
        var today by mutableStateOf(false)
        compose.setContent {
            CourseScheduleTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalTimetableNow provides now) {
                    Surface(Modifier.fillMaxSize().testTag("screen")) {
                        if (today) TodayCourses(1, courses, times, monday, emptyMap(), {}, {})
                        else WeekView(1, mapOf(1 to courses), onCourseClick = {}, semesterStartDate = monday, classTimes = times)
                    }
                }
            }
        }
        compose.onAllNodesWithText("正在上课").assertCountEquals(1)
        compose.runOnIdle { now = monday.atTime(10, 3) }
        compose.onAllNodesWithText("正在上课").assertCountEquals(0)
        save("list-light.png")
        compose.runOnIdle { today = true }
        compose.onNodeWithText("已结束").assertIsDisplayed()
        compose.onNodeWithText("未开始").assertIsDisplayed()
        compose.onAllNodesWithText("电子产品开发综合实训室1").assertCountEquals(2)
        save("today-light.png")
        compose.runOnIdle { dark = true; now = monday.atTime(14,30) }
        compose.onAllNodesWithText("正在上课").assertCountEquals(1)
        save("today-dark.png")
    }

    private fun save(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "ui-refinement").apply { mkdirs() }
        File(directory, name).outputStream().use {
            compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
