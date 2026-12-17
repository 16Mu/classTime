package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.ui.screen.main.components.GridWeekView
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import com.wind.ggbond.classtime.ui.screen.main.components.grid.EmptyCell
import com.wind.ggbond.classtime.util.DateUtils
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WallpaperRenderingTest {
    @get:Rule val compose = createComposeRule()
    private val course = Course(id = 1, courseName = "嵌入式技术及应用", teacher = "徐老师", classroom = "电子产品开发综合实训室", dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1), color = "#88CCAA")
    private val times = (1..12).map { ClassTime(sectionNumber = it, startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L), endTime = LocalTime.of(8, 40).plusMinutes((it - 1) * 50L)) }

    @Test fun `经典周课表按课程分色且教室标签贴合内容`() {
        fun row(id: Long, name: String, room: String, day: Int, start: Int, credit: Int) = course.copy(
            id = id, courseName = name, classroom = room, dayOfWeek = day, startSection = start,
            teacher = listOf("陈老师", "李老师", "王老师", "吴老师")[day % 4], credit = credit.toFloat(), color = "#42A5F5")
        val rows = listOf(
            row(1, "体育", "运动场", 1, 1, 2), row(2, "智能应用系统集成", "51206", 2, 1, 4),
            row(3, "传感技术及应用", "4304", 3, 1, 3), row(4, "大学英语", "31311", 5, 1, 3),
            row(5, "通信与网络技术", "4307", 3, 3, 3), row(6, "通信与网络技术", "4307", 5, 3, 3),
            row(7, "智能应用系统集成", "51206", 1, 7, 4), row(8, "电子装联技术及应用", "4304", 2, 7, 3),
            row(9, "传感技术及应用", "4309", 5, 7, 3), row(10, "大学语文", "31508", 1, 9, 2))
        compose.setContent {
            CourseScheduleTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("screen")) {
                    GridWeekView(1, rows.groupBy(Course::dayOfWeek), times, compactModeEnabled = true,
                        showWeekend = true, onCourseClick = {}, semesterStartDate = LocalDate.now(),
                        courseColorMap = timetableCourseColors(true, rows, 0L))
                }
            }
        }
        compose.onNodeWithText("大学语文").assertIsDisplayed()
        val label = compose.onNodeWithText("31311", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("大学英语", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("短教室标签不应铺满整列", label.width < title.width)
        val colors = rows.map { it.courseName }.distinct().map { name ->
            val card = compose.onAllNodesWithContentDescription(name, substring = true)[0].captureToImage().asAndroidBitmap()
            card.getPixel(card.width / 2, card.height - 10)
        }
        assertEquals(7, colors.distinct().size)
        save("grid-classic.png")
    }

    @Test fun `可见课程卡片即时换色且重建保留同色`() {
        var palette by mutableStateOf(mapOf(course.courseName to "#88CCAA"))
        var generation by mutableIntStateOf(0)
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                CompositionLocalProvider(LocalWallpaperEnabled provides true) {
                    key(generation) { CourseCardCell(1, course, times, onCourseClick = {}, courseColorMap = palette,
                        modifier = Modifier.size(120.dp, 200.dp).testTag("course"), semesterStartDate = LocalDate.now()) }
                }
            }
        }
        fun image() = compose.onNodeWithTag("course").captureToImage().asAndroidBitmap()
        val before = image()
        compose.runOnIdle { palette = mapOf(course.courseName to "#CC88BB") }
        val after = image()
        assertFalse("同一页面必须立即更新", before.sameAs(after))
        compose.runOnIdle { generation++ }
        assertTrue("重新创建卡片应使用相同颜色", after.sameAs(image()))
    }

    @Test fun `空格完全透出壁纸且没有底纹`() {
        val background = Color(0xFF284756)
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                CompositionLocalProvider(LocalWallpaperEnabled provides true) {
                    Box(Modifier.size(120.dp).background(background).testTag("empty")) {
                        EmptyCell(1, 1, false, onEmptyCellClick = { _, _ -> }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
        val pixels = compose.onNodeWithTag("empty").captureToImage().toPixelMap()
        for (x in 0 until pixels.width step 3) for (y in 0 until pixels.height step 3) {
            assertEquals("空闲区域应是原始背景", background, pixels[x, y])
        }
    }

    @Test fun `壁纸下表单弹窗优先保证文字对比`() {
        var wallpaperEnabled by mutableStateOf(true)
        var alpha = 0f
        compose.setContent {
            CourseScheduleTheme(darkTheme = false) {
                CompositionLocalProvider(LocalWallpaperEnabled provides wallpaperEnabled) {
                    val panelColor = wallpaperDialogColor()
                    SideEffect { alpha = panelColor.alpha }
                    Box(Modifier.fillMaxSize().background(Color(0xFF456789))) {
                        Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(100.dp)
                            .background(panelColor).testTag("dialog-panel"))
                    }
                }
            }
        }
        compose.waitForIdle()
        // Compose 的 Color 将 alpha 量化为8位通道，0.92 实际存储为 235/255。
        assertEquals("壁纸弹窗应更实，让下方课程文字不再穿透混读", .92f, alpha, 1f / 255f)
        compose.runOnIdle { wallpaperEnabled = false }
        compose.waitForIdle()
        assertEquals("关闭壁纸时弹窗沿用完整主题表面", 1f, alpha, .001f)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `十二节总览与聚焦以及滚动模式截图`() {
        var focus by mutableStateOf(false)
        var overview by mutableStateOf(true)
        // 这个场景验证总览、聚焦和滚动的行布局；长字段与单屏边界另有专门场景。
        val screenshotCourse = course.copy(courseName = "课程", teacher = "", classroom = "")
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                CompositionLocalProvider(LocalWallpaperEnabled provides true) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF284756)).testTag("screen")) {
                        Scaffold(containerColor = Color.Transparent,
                            topBar = { TopAppBar(title = { Text("第 1 周") }, colors = wallpaperTopAppBarColors()) }) { padding ->
                            GridWeekView(1, mapOf(1 to listOf(screenshotCourse), 3 to listOf(screenshotCourse.copy(id = 2, dayOfWeek = 3, startSection = 7))),
                                times, compactModeEnabled = focus, displayMode = overview, isWallpaperEnabled = true,
                                onCourseClick = {}, modifier = Modifier.fillMaxSize().padding(padding), semesterStartDate = LocalDate.now())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()
        save("grid-overview.png")
        compose.runOnIdle { focus = true }
        compose.waitForIdle()
        compose.onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()
        save("grid-overview-focus.png")
        compose.runOnIdle { overview = false }
        compose.waitForIdle()
        save("grid-scroll-focus.png")
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `七日课表在节次栏右侧铺满且课程名优先完整显示`() {
        val courses = (1..7).associateWith { day ->
            listOf(course.copy(id = day.toLong(), dayOfWeek = day, startSection = 1, sectionCount = 2))
        }
        compose.setContent {
            CourseScheduleTheme(darkTheme = true) {
                CompositionLocalProvider(
                    LocalWallpaperEnabled provides true,
                    LocalTimetableNow provides LocalDateTime.of(2026, 3, 2, 7, 30),
                ) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF284756)).testTag("screen")) {
                        Scaffold(containerColor = Color.Transparent,
                            topBar = { TopAppBar(title = { Text("第 1 周") }, colors = wallpaperTopAppBarColors()) }) { padding ->
                            GridWeekView(1, courses, times, compactModeEnabled = false, displayMode = true,
                                isWallpaperEnabled = true, onCourseClick = {},
                                modifier = Modifier.fillMaxSize().padding(padding), semesterStartDate = LocalDate.of(2026, 3, 2))
                        }
                    }
                }
            }
        }
        for (day in 1..7) {
            compose.onAllNodesWithText(DateUtils.getDayOfWeekShortName(day), useUnmergedTree = true).assertCountEquals(2)
        }
        val titles = compose.onAllNodesWithText(course.courseName, useUnmergedTree = true)
        titles.assertCountEquals(7)
        titles[0].assertIsDisplayed()
        save("grid-seven-day-before-text-check.png")

        // 首尾星期标题和课程卡片共用列边界；检查真正测量出的画面，避免
        // 只数节点却漏掉整组课程列偏移、列间距不一的问题。
        val weekBounds = compose.onNodeWithTag("timetable-week-1")
            .fetchSemanticsNode().boundsInRoot
        fun headerCenter(day: Int): Float = compose
            .onAllNodesWithText(DateUtils.getDayOfWeekShortName(day), useUnmergedTree = true)
            .get(0).fetchSemanticsNode().boundsInRoot.center.x
        val mondayCenter = headerCenter(1)
        val sundayCenter = headerCenter(7)
        val density = InstrumentationRegistry.getInstrumentation().targetContext
            .resources.displayMetrics.density
        val dayAreaLeft = weekBounds.left + 40f * density
        val dayWidth = (weekBounds.right - dayAreaLeft) / 7
        assertEquals("周一紧随节次栏", dayAreaLeft + dayWidth / 2, mondayCenter, density * 1.5f)
        assertEquals("周日之后不预留空列", weekBounds.right - dayWidth / 2, sundayCenter, density * 1.5f)
        val cards = compose.onAllNodesWithContentDescription(
            course.courseName, substring = true, useUnmergedTree = true,
        )
        val cardNodes = cards.fetchSemanticsNodes()
        assertEquals("七天的课程卡片都应保留", 7, cardNodes.size)
        val centers = cardNodes.map { it.boundsInRoot.center.x }
        assertEquals(mondayCenter, centers.first(), density * 1.5f)
        assertEquals(sundayCenter, centers.last(), density * 1.5f)
        val gaps = centers.zipWithNext { first, second -> second - first }
        assertTrue("七列的左右间距应一致：$gaps", gaps.all { it > 0f && kotlin.math.abs(it - gaps.first()) <= density * 1.5f })

        // 检查每个字段实际排出来的文字，而非 Semantics 中原始字符串；
        // 原始字符串即使被 TextOverflow.Ellipsis 截掉，仍会被 Compose 暴露。
        fun assertNoEllipsis(text: String) {
            val interactions = compose.onAllNodesWithText(text, useUnmergedTree = true)
            val semanticsNodes = interactions.fetchSemanticsNodes()
            assertEquals("应找到七天的完整「$text」字段", 7, semanticsNodes.size)
            semanticsNodes.forEachIndexed { index, _ ->
                val layouts = mutableListOf<TextLayoutResult>()
                interactions[index].performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                    it(layouts)
                }
                assertEquals("第${index + 1}天「$text」必须有实际文字布局", 1, layouts.size)
                val layout = layouts.single()
                val ellipsizedLines = (0 until layout.lineCount).filter(layout::isLineEllipsized)
                assertTrue(
                    "第${index + 1}天「$text」被省略：${layout.lineCount} 行，省略行=$ellipsizedLines，" +
                        "文字宽度=${interactions[index].fetchSemanticsNode().boundsInRoot.width / density} dp",
                    ellipsizedLines.isEmpty(),
                )
            }
        }
        assertNoEllipsis(course.courseName)
        // 总览优先保留课程名称；地点按可用空间省略，完整信息仍在课程详情及无障碍描述中。
        compose.onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()

        val firstCard = cards[0].captureToImage().toPixelMap()
        assertEquals("圆角卡片外侧保留壁纸，不退回方块底纹", Color(0xFF284756), firstCard[0, 0])
        val expectedCardColor = Color(0xFF88CCAA).copy(alpha = .95f * .88f)
            .compositeOver(Color(0xFF284756)).toArgb()
        var matchingCardPixels = 0
        for (x in 0 until firstCard.width step 3) {
            for (y in 0 until firstCard.height step 3) {
                val actual = firstCard[x, y].toArgb()
                val channelsMatch = (0..2).all { index ->
                    val shift = 16 - index * 8
                    kotlin.math.abs((actual ushr shift and 0xFF) - (expectedCardColor ushr shift and 0xFF)) <= 1
                }
                if (channelsMatch) matchingCardPixels++
            }
        }
        assertTrue(
            "壁纸课程色应在卡片内容区按状态透明度复合到底图，像素数=$matchingCardPixels",
            matchingCardPixels > 300,
        )

        save("grid-seven-day-overview.png")
    }

    @Test fun 五天和七天聚焦时末列可点且空格沿用页面背景() {
        var weekend by mutableStateOf(false)
        var dark by mutableStateOf(false)
        var focus by mutableStateOf(false)
        var background = Color.Unspecified
        var clicked = 0
        compose.setContent {
            CourseScheduleTheme(darkTheme = dark) {
                val color = MaterialTheme.colorScheme.background
                SideEffect { background = color }
                GridWeekView(1, mapOf(1 to listOf(course)), times, compactModeEnabled = focus,
                    showWeekend = weekend, onCourseClick = {}, onEmptyCellClick = { day, _ -> clicked = day },
                    modifier = Modifier.fillMaxSize().testTag("screen"), semesterStartDate = LocalDate.now())
            }
        }
        for (day in listOf(5, 7)) {
            compose.runOnIdle { weekend = day == 7; dark = weekend; focus = weekend }
            compose.waitForIdle()
            val last = compose.onNodeWithContentDescription("${DateUtils.getDayOfWeekName(day)}，第4节，空闲", substring = true)
            val viewport = compose.onNodeWithTag("timetable-grid-viewport").fetchSemanticsNode().boundsInRoot
            assertEquals(viewport.right, last.fetchSemanticsNode().boundsInRoot.right, 1f)
            val pixels = last.captureToImage().toPixelMap()
            assertEquals(background, pixels[pixels.width / 2, pixels.height / 2])
            save("grid-$day-days.png")
            last.performTouchInput { click(Offset(width - 2f, centerY)) }
            compose.runOnIdle { assertEquals(day, clicked) }
        }
    }

    private fun save(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val directory = File(context.filesDir, "wallpaper-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        context.getExternalFilesDir("review")?.let { external ->
            File(external, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
