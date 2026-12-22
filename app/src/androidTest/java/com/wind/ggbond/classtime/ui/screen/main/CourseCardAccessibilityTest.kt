package com.wind.ggbond.classtime.ui.screen.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyleDefaults
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCard
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CourseCardAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    private val semesterStart = LocalDate.of(2026, 12, 7)
    private val sampleCourse = Course(
        id = 7,
        courseName = "线性代数",
        teacher = "王明",
        classroom = "教学楼A301",
        dayOfWeek = 1,
        startSection = 3,
        sectionCount = 2,
        weeks = listOf(1),
        customStartTime = LocalTime.of(9, 0),
        customEndTime = LocalTime.of(10, 30),
    )

    @Test
    fun hiddenFieldsKeepFullDescriptionAndLiveStatus() {
        val defaults = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL)
        val hiddenStyle = defaults.copy(
            fieldStyles = defaults.fieldStyles.mapValues { (_, value) -> value.copy(visible = false) },
        )
        var now by mutableStateOf(semesterStart.atTime(8, 59))
        var clicks = 0
        var longClicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalTimetableNow provides now) {
                MaterialTheme {
                    Box(Modifier.width(300.dp)) {
                        CourseCard(
                            weekNumber = 1,
                            course = sampleCourse,
                            onClick = { clicks++ },
                            onLongClick = { longClicks++ },
                            semesterStartDate = semesterStart,
                            todayMode = true,
                            cardStyle = hiddenStyle,
                        )
                    }
                }
            }
        }

        CourseCardField.values().forEach { field ->
            compose.onNodeWithTag("course-card-field-${field.name.lowercase()}", useUnmergedTree = true)
                .assertDoesNotExist()
        }
        val description = "${sampleCourse.courseName}，${sampleCourse.teacher}老师，在${sampleCourse.classroom}，第3-4节"
        val card = compose.onNode(hasClickAction())
        card.assertIsDisplayed().assertHasClickAction()
            .assertContentDescriptionEquals("$description，未开始")
        assertEquals("查看课程详情", card.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        card.performClick()
        card.performSemanticsAction(SemanticsActions.OnLongClick) { action ->
            assertTrue("完整描述必须保留原有长按操作", action())
        }
        compose.runOnIdle {
            assertEquals(1, clicks)
            assertEquals(1, longClicks)
            now = semesterStart.atTime(9, 0)
        }
        card.assertContentDescriptionEquals("$description，正在上课")

        compose.runOnIdle { now = semesterStart.atTime(10, 30) }
        card.assertContentDescriptionEquals("$description，已结束")
    }

    @Test
    fun ellipsizedListFieldsKeepFullDescriptionAndAdjustmentStatus() {
        val course = sampleCourse.copy(
            courseName = "高等数学与线性代数综合应用专题课程",
            teacher = "王明、李华与赵文静联合授课教师组",
            classroom = "综合教学楼东区三层A301多媒体阶梯教室",
        )
        val defaults = CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL)
        val narrowStyle = defaults.copy(
            fieldStyles = defaults.fieldStyles.mapValues { (_, value) ->
                value.copy(maxLines = 1, widthFraction = 0.25f)
            },
        )
        val adjustment = CourseAdjustment(
            originalCourseId = course.id,
            scheduleId = course.scheduleId,
            originalWeekNumber = 1,
            originalDayOfWeek = 2,
            originalStartSection = 1,
            originalSectionCount = 2,
            newWeekNumber = 1,
            newDayOfWeek = course.dayOfWeek,
            newStartSection = course.startSection,
            newSectionCount = course.sectionCount,
            newClassroom = course.classroom,
        )
        var clicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalTimetableNow provides semesterStart.plusDays(1).atTime(8, 0)) {
                MaterialTheme {
                    Box(Modifier.width(300.dp)) {
                        CourseCard(
                            weekNumber = 1,
                            course = course,
                            onClick = { clicks++ },
                            adjustmentInfo = adjustment,
                            semesterStartDate = semesterStart,
                            todayMode = false,
                            cardStyle = narrowStyle,
                        )
                    }
                }
            }
        }

        listOf(CourseCardField.COURSE_NAME, CourseCardField.CLASSROOM, CourseCardField.TEACHER).forEach { field ->
            val results = mutableListOf<TextLayoutResult>()
            compose.onNodeWithTag("course-card-field-${field.name.lowercase()}", useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                    assertTrue("应能读取${field.label}的实际文字布局", action(results))
                }
            assertTrue("${field.label}应实际显示省略号", results.single().isLineEllipsized(0))
        }
        compose.onNode(hasClickAction())
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertContentDescriptionEquals(
                "${course.courseName}，${course.teacher}老师，在${course.classroom}，第3-4节，已结束，已调课",
            )
            .performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
