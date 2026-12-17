package com.wind.ggbond.classtime.ui.screen.main.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalTime

class TimetableHeightPolicyTest {
    @get:Rule val compose = createComposeRule()
    private val times = (1..12).map {
        ClassTime(sectionNumber = it, startTime = LocalTime.of(8, 0).plusMinutes(it * 50L),
            endTime = LocalTime.of(8, 45).plusMinutes(it * 50L))
    }
    private val courses = (1..7).associateWith { day ->
        listOf(1, 5, 11).map { section ->
            Course(
                id = (day * 100 + section).toLong(), courseName = "嵌入式系统综合实训$day-$section",
                teacher = "任课教师", classroom = "电子产品开发综合实训室",
                dayOfWeek = day, startSection = section, sectionCount = 2, weeks = listOf(1),
            )
        }
    }

    @Test
    fun 窄屏大字与历史固定高度不会撑开总览或遮住末节课程() {
        var dark by mutableStateOf(false)
        var clicked = 0
        val drag = CourseDragState()
        val style = TimetableCardStyles.Default.grid.copy(heightMode = CourseCardHeightMode.FIXED, heightDp = 320f, cellDp = 144f, timeline = true)
        compose.setContent {
            CourseScheduleTheme(darkTheme = dark) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                    Surface {
                        Box(Modifier.size(320.dp, 480.dp).testTag("height-policy-screen")) {
                            GridWeekView(1, courses, times, onCourseClick = { clicked++ }, courseDrag = drag, cardStyle = style)
                        }
                    }
                }
            }
        }
        assertOverview(drag)
        assertFirstCardFieldsFit()
        val before = card(courses.getValue(7).last()).fetchSemanticsNode().boundsInRoot
        compose.onNodeWithTag("timetable-grid-viewport").performTouchInput { swipeUp() }
        assertEquals(before, card(courses.getValue(7).last()).fetchSemanticsNode().boundsInRoot)
        card(courses.getValue(7).last()).performClick()
        compose.runOnIdle { assertEquals(1, clicked) }
        save("overview-narrow-large-text.png")
        compose.runOnIdle { dark = true }
        assertOverview(drag)
        save("overview-dark.png")
    }

    @Test
    fun 滚动后切回总览恢复完整单屏且卡片与节次边界一致() {
        var overview by mutableStateOf(true)
        val drag = CourseDragState()
        compose.setContent {
            MaterialTheme {
                Surface {
                    Box(Modifier.size(360.dp, 560.dp).testTag("height-policy-screen")) {
                        GridWeekView(1, courses, times, onCourseClick = {}, displayMode = overview, courseDrag = drag)
                    }
                }
            }
        }
        assertOverview(drag)
        val before = card(courses.getValue(1).first()).fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { overview = false }
        val viewport = compose.onNodeWithTag("timetable-grid-viewport")
        val range = viewport.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("滚动模式应允许浏览超出视口的课程", range.maxValue() > 0f)
        viewport.performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue("滑动应改变滚动位置", range.value() > 0f) }
        save("scroll-after-swipe.png")
        compose.runOnIdle { overview = true }
        assertOverview(drag)
        assertEquals(before, card(courses.getValue(1).first()).fetchSemanticsNode().boundsInRoot)
        save("overview-restored.png")
    }

    @Test
    fun 短视口聚焦过程与快速反向都保持末节可见() {
        var focus by mutableStateOf(false)
        val sparse = mapOf(1 to listOf(courses.getValue(1).first(), courses.getValue(1).last()))
        val drag = CourseDragState()
        compose.setContent {
            MaterialTheme {
                Surface {
                    Box(Modifier.size(360.dp, 220.dp).testTag("height-policy-screen")) {
                        GridWeekView(1, sparse, times, onCourseClick = {}, compactModeEnabled = focus, courseDrag = drag,
                            preview = true, cardStyle = TimetableCardStyles.Default.grid.copy(cellDp = 144f))
                    }
                }
            }
        }
        assertOverview(drag, sparse)
        assertFirstCardFieldsFit()
        compose.onNodeWithText(sparse.getValue(1).first().courseName, useUnmergedTree = true).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { focus = true }
        compose.mainClock.advanceTimeBy(96)
        assertOverview(drag, sparse)
        compose.runOnIdle { focus = false }
        compose.mainClock.advanceTimeBy(300)
        compose.mainClock.autoAdvance = true
        assertOverview(drag, sparse)
        save("overview-short-viewport.png")
    }

    private fun card(course: Course) = compose.onNodeWithContentDescription(
        "${course.courseName}，",
        substring = true,
        useUnmergedTree = true,
    )

    private fun assertOverview(drag: CourseDragState, expected: Map<Int, List<Course>> = courses) {
        compose.waitForIdle()
        val node = compose.onNodeWithTag("timetable-grid-viewport").fetchSemanticsNode()
        assertFalse("总览不应暴露纵向滚动", node.config.contains(SemanticsProperties.VerticalScrollAxisRange))
        val viewport = node.boundsInRoot
        compose.runOnIdle {
            val grid = requireNotNull(drag.grids[1])
            assertEquals("全部节次应纳入视口", 13, grid.rows.size)
            assertEquals("总览高度必须等于可用高度", viewport.height, grid.rows.last(), 1f)
        }
        expected.values.flatten().forEach { course ->
            val interaction = card(course).assertIsDisplayed()
            val actual = interaction.fetchSemanticsNode().boundsInRoot
            assertTrue("课程不能超出总览底部", actual.bottom <= viewport.bottom + 1f)
            assertTrue("课程不能越过总览顶部", actual.top >= viewport.top - 1f)
            val expectedBounds = compose.runOnIdle { requireNotNull(drag.grids[1]?.cardRectangle(course)) }
            val inset = with(compose.density) { TimetableCardStyles.Default.grid.marginDp.dp.roundToPx().toFloat() }
            assertRectEquals(expectedBounds.deflate(inset), actual)
        }
    }

    private fun assertRectEquals(expected: Rect, actual: Rect) {
        assertEquals("卡片左边界应与网格一致", expected.left, actual.left, 1f)
        assertEquals("卡片顶部应与节次一致", expected.top, actual.top, 1f)
        assertEquals("卡片宽度应与网格一致", expected.width, actual.width, 1f)
        assertEquals("卡片高度应与跨节高度一致", expected.height, actual.height, 1f)
    }

    private fun assertFirstCardFieldsFit() {
        val course = courses.getValue(1).first()
        val bounds = card(course).getUnclippedBoundsInRoot()
        val parent = androidx.compose.ui.test.hasAnyAncestor(
            androidx.compose.ui.test.hasContentDescription("${course.courseName}，", substring = true))
        listOf("course_name", "classroom", "teacher").forEach { field ->
            val nodes = compose.onAllNodes(parent and androidx.compose.ui.test.hasTestTag("course-card-field-$field"),
                useUnmergedTree = true)
            if (field == "course_name") nodes[0].assertIsDisplayed()
            nodes.fetchSemanticsNodes().forEachIndexed { index, node ->
                if (!node.layoutInfo.isPlaced) return@forEachIndexed
                val rect = nodes[index].getUnclippedBoundsInRoot()
                assertTrue("$field 越界：$rect，卡片 $bounds", rect.top >= bounds.top && rect.bottom <= bounds.bottom)
            }
        }
    }
    private fun save(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "height-policy-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            compose.onNodeWithTag("height-policy-screen").captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
