package com.wind.ggbond.classtime.ui.screen.main.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardWidth
import com.wind.ggbond.classtime.ui.screen.main.components.grid.CourseCardCell
import com.wind.ggbond.classtime.ui.theme.DarkScheduleColors
import com.wind.ggbond.classtime.ui.theme.LocalScheduleColors
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CourseDragTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var drag: CourseDragState
    private var week by mutableStateOf(1)
    private var clicked = 0
    private var held = 0
    private var dropped: CourseDragTarget? = null
    private var clipboard by mutableStateOf<Pair<Course, Int>?>(null)
    private var pasted: CourseDragTarget? = null
    private var emptyClicked = 0
    private var resized: CourseResizeResult? = null
    private var deleteRequested: Course? = null
    private var widths by mutableStateOf<Map<Long, CourseCardWidth>>(emptyMap())
    private var viewportWidth by mutableStateOf(Dp.Infinity)
    private var course by mutableStateOf(Course(id = 42, courseName = "高等数学", teacher = "王老师", classroom = "A301",
        dayOfWeek = 1, startSection = 1, sectionCount = 2, weeks = listOf(1, 2), color = "#D69E43"))
    private val times = (1..12).map { ClassTime(sectionNumber = it,
        startTime = LocalTime.of(8, 0).plusMinutes((it - 1) * 50L),
        endTime = LocalTime.of(8, 40).plusMinutes((it - 1) * 50L)) }
    private val semesterStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    @Before fun setUp() {
        compose.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(
                    LocalScheduleColors provides DarkScheduleColors,
                    LocalTimetableNow provides semesterStart.atStartOfDay()
                ) {
                    drag = remember { CourseDragState() }
                    Box(Modifier.widthIn(max = viewportWidth).fillMaxSize().testTag("grid-root")
                        .onGloballyPositioned { drag.parent = it }
                        .courseDragInput(drag, currentWeek = { week }, onLongPress = {}, onReady = {},
                            onDrop = { _, target -> dropped = target })) {
                        key(week) {
                            GridWeekView(weekNumber = week, coursesMap = if (week == 1) mapOf(1 to listOf(course)) else emptyMap(),
                                classTimes = times, onCourseClick = { clicked++ }, semesterStartDate = semesterStart,
                                courseDrag = drag, hasClipboard = clipboard != null,
                                courseWidths = widths,
                                onEmptyCellClick = { _, _ -> emptyClicked++ },
                                onSlotActionPaste = { day, section -> pasted = CourseDragTarget(week, day, section) })
                        }
                        CourseDragActions(drag, onAdjust = { held++ },
                            onCopy = { selected, sourceWeek -> clipboard = selected to sourceWeek },
                            onDelete = { deleteRequested = it },
                            onResize = { _, result ->
                                resized = result
                                course = course.copy(startSection = result.startSection, sectionCount = result.sectionCount)
                                widths = mapOf(course.id to result.width)
                            }, preview = { source, result, modifier ->
                                CourseCardCell(source.week, source.course.copy(startSection = result.startSection,
                                    sectionCount = result.sectionCount), times, onCourseClick = {}, modifier = modifier)
                            })
                        drag.source?.let { source ->
                            CourseDragOverlay(drag, week) { modifier ->
                                CourseCardCell(source.week, source.course, times, onCourseClick = {},
                                    modifier = modifier.testTag("floating-card"), semesterStartDate = semesterStart)
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun sourceBounds(): Rect = compose.runOnIdle {
        requireNotNull(drag.grids[1]?.rectangle(1, 1, 2))
    }

    private fun local(point: Offset): Offset = compose.runOnIdle {
        point - requireNotNull(drag.parent).positionInRoot()
    }

    private fun press(duration: Long, fraction: Offset = Offset(.3f, .7f)): Offset {
        val rect = sourceBounds()
        val point = rect.topLeft + Offset(rect.width * fraction.x, rect.height * fraction.y)
        val position = local(point)
        compose.onNodeWithTag("grid-root").performTouchInput {
            down(position)
            advanceEventTime(duration)
            moveTo(position)
        }
        compose.waitForIdle()
        return point
    }

    private fun lift(fraction: Offset = Offset(.3f, .7f)): Offset = press(650 + COURSE_DRAG_HOLD_MILLIS, fraction)

    private fun move(point: Offset) {
        val position = local(point)
        compose.onNodeWithTag("grid-root").performTouchInput { moveTo(position) }
        compose.waitForIdle()
    }

    private fun release() {
        compose.onNodeWithTag("grid-root").performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test fun longPressShowsActionsAndWaitingHintBeforeLifting() {
        press(650)
        compose.runOnIdle { assertFalse("首次长按只能显示操作按钮", drag.lifted); assertFalse(drag.moved) }
        compose.onNodeWithTag("floating-card").assertDoesNotExist()
        compose.onNodeWithText("调课").assertExists()
        compose.onNodeWithText("复制").assertExists()
        compose.onNodeWithText("删除").assertExists()
        compose.onNodeWithText("继续按住以拖动").assertExists()
        compose.onNodeWithText("新增").assertDoesNotExist()
        saveScreen("holding-actions.png")
        release()
        compose.onNodeWithText("继续按住以拖动").assertDoesNotExist()
        compose.onNodeWithText("调课").assertExists()
        assertEquals(0, clicked)
        assertEquals(0, held)
    }

    @Test fun `长按后显示四个控制点且删除只在点击后触发`() {
        press(650); release()
        CourseResizeCorner.values().forEach { compose.onNodeWithTag("course-resize-${it.name}").assertExists() }
        assertNull(deleteRequested)
        saveScreen("resize-handles-dark.png")
        compose.onNodeWithText("删除").performClick()
        assertEquals(course, deleteRequested)
        assertEquals(0, held)
        assertNull(dropped)
    }

    @Test fun `快捷操作收成一条工具栏且四角保留完整触控范围`() {
        press(650); release()
        val bounds = sourceBounds()
        val toolbar = compose.onNodeWithTag("course-action-strip").fetchSemanticsNode().boundsInRoot
        val parentRect = compose.runOnIdle {
            val parent = requireNotNull(drag.parent)
            val origin = parent.positionInRoot()
            Rect(origin.x, origin.y, origin.x + parent.size.width, origin.y + parent.size.height)
        }
        assertTrue("工具栏应保持在课表范围内", toolbar.left >= parentRect.left && toolbar.right <= parentRect.right &&
            toolbar.top >= parentRect.top && toolbar.bottom <= parentRect.bottom)
        assertTrue("工具栏不应遮挡课程卡片主体",
            toolbar.bottom <= bounds.top || toolbar.top >= bounds.bottom ||
                toolbar.right <= bounds.left || toolbar.left >= bounds.right)
        val anchorGapPx = with(compose.density) { 6.dp.toPx() }
        val verticalGap = when {
            toolbar.bottom <= bounds.top -> bounds.top - toolbar.bottom
            toolbar.top >= bounds.bottom -> toolbar.top - bounds.bottom
            else -> 0f
        }
        assertTrue("工具栏应紧贴课程卡片边缘（约 6dp）", verticalGap <= anchorGapPx + 4f)
        compose.onNodeWithText("调课").assertHasClickAction()
        compose.onNodeWithText("复制").assertHasClickAction()
        compose.onNodeWithText("删除").assertHasClickAction()
        val handleSizePx = with(compose.density) { 36.dp.toPx() }
        val handleOutsetPx = with(compose.density) { 6.dp.toPx() }
        for (corner in CourseResizeCorner.values()) {
            val handle = compose.onNodeWithTag("course-resize-${corner.name}").fetchSemanticsNode().boundsInRoot
            assertEquals(handleSizePx, handle.width, 1f)
            assertEquals(handleSizePx, handle.height, 1f)
            val cornerPoint = Offset(if (corner.left) bounds.left else bounds.right,
                if (corner.top) bounds.top else bounds.bottom)
            assertTrue("控制点应覆盖对应卡片角点", handle.contains(cornerPoint))
            val expectedLeft = if (corner.left) cornerPoint.x - handleOutsetPx else cornerPoint.x + handleOutsetPx - handleSizePx
            val expectedTop = if (corner.top) cornerPoint.y - handleOutsetPx else cornerPoint.y + handleOutsetPx - handleSizePx
            assertEquals(expectedLeft, handle.left, 1.5f)
            assertEquals(expectedTop, handle.top, 1.5f)
            assertFalse("工具栏不能与缩放手柄重叠", toolbar.overlaps(handle))
        }
        saveScreen("course-action-toolbar-and-handles.png")
        compose.onNodeWithText("删除").performClick()
        assertEquals(course, deleteRequested)
    }

    @Test fun `拖动下角到半节位置自动吸附并松手保存`() {
        press(650); release()
        val grid = compose.runOnIdle { requireNotNull(drag.grids[1]) }
        val source = compose.runOnIdle { requireNotNull(grid.cardRectangle(course)) }
        val next = compose.runOnIdle { requireNotNull(grid.rectangle(1, 5, 1)) }
        val start = local(source.bottomRight)
        val destination = local(Offset(source.right, next.center.y))
        compose.onNodeWithTag("grid-root").performTouchInput { down(start); moveTo(destination, 200) }
        compose.onNodeWithText("第1–5节").assertExists()
        assertNull(resized)
        saveScreen("resize-preview-dark.png")
        compose.onNodeWithTag("grid-root").performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(5, resized?.endSection)
        assertEquals(5, course.sectionCount)
        assertEquals(0, clicked)
        assertNull(dropped)
    }

    @Test fun `拖动上角能缩短开始节次并保持整列`() {
        press(650); release()
        val bounds = sourceBounds()
        val row = compose.runOnIdle { requireNotNull(drag.grids[1]?.rectangle(1, 2, 1)) }
        val start = local(bounds.topLeft)
        val destination = local(Offset(bounds.left + bounds.width * .2f, row.top))
        compose.onNodeWithTag("grid-root").performTouchInput { down(start); moveTo(destination, 200); up() }
        compose.waitForIdle()
        assertEquals(2, resized?.startSection)
        assertEquals(1, resized?.sectionCount)
        assertEquals(1f, resized!!.width.fraction, .03f)
        val rendered = compose.runOnIdle { requireNotNull(drag.grids[1]?.cardRectangle(course)) }
        assertEquals(bounds.width, rendered.width, 2f)
    }

    @Test fun `系统取消尺寸拖拽后保持原始课节`() {
        press(650); release()
        val bounds = sourceBounds()
        val start = local(bounds.bottomRight)
        val destination = start + Offset(0f, bounds.height)
        compose.onNodeWithTag("grid-root").performTouchInput { down(start); moveTo(destination, 200); cancel() }
        compose.waitForIdle()
        assertNull(resized)
        assertEquals(2, course.sectionCount)
        compose.runOnIdle { assertNull(drag.resize) }
    }

    @Test fun `旧窄卡恢复整列且横拖不保存`() {
        compose.runOnIdle {
            viewportWidth = 320.dp
            widths = mapOf(course.id to CourseCardWidth(.4f, 1f))
        }
        compose.onNodeWithContentDescription("高等数学", substring = true).performTouchInput {
            down(center); advanceEventTime(650); up()
        }
        val bounds = sourceBounds()
        val left = compose.onNodeWithTag("course-resize-TopLeft").fetchSemanticsNode().boundsInRoot
        val right = compose.onNodeWithTag("course-resize-TopRight").fetchSemanticsNode().boundsInRoot
        val start = local(bounds.topLeft)
        val destination = start - Offset(bounds.width * 2f / 3f, 0f)
        compose.onNodeWithTag("grid-root").performTouchInput { down(start); moveTo(destination, 200); up() }
        compose.waitForIdle()
        assertNull(resized)
        val handleOutsetPx = with(compose.density) { 6.dp.toPx() }
        assertEquals(bounds.width, (right.right - handleOutsetPx) - (left.left + handleOutsetPx), 2f)
    }

    @Test fun `长卡片底部空间不足时菜单不能挡住下角`() {
        compose.runOnIdle { course = course.copy(sectionCount = 11) }
        compose.onNodeWithContentDescription("高等数学", substring = true).performTouchInput {
            down(center); advanceEventTime(650); up()
        }
        val bounds = compose.runOnIdle { requireNotNull(drag.grids[1]?.cardRectangle(course)) }
        val start = local(bounds.bottomRight)
        val destination = start - Offset(0f, bounds.height / 11f)
        compose.onNodeWithTag("grid-root").performTouchInput { down(start); moveTo(destination, 200); up() }
        compose.waitForIdle()
        assertEquals(10, resized?.endSection)
        assertEquals(0, held)
        assertNull(clipboard)
    }

    @Test fun floatingCardKeepsOriginalSizeAndContent() {
        val bounds = compose.onNodeWithContentDescription("高等数学", substring = true).fetchSemanticsNode().boundsInRoot
        lift()
        val floating = compose.onNodeWithTag("floating-card").fetchSemanticsNode().boundsInRoot
        assertEquals(bounds.width * 1.04f, floating.width, 2f)
        assertEquals(bounds.height * 1.04f, floating.height, 2f)
        compose.onNodeWithText("第1周 · 周一 · 1–2节").assertDoesNotExist()
    }

    @Test fun cardTracksGrabPointAndLeavesOnlyGrayLandingPlaceholder() {
        val origin = compose.onNodeWithContentDescription("高等数学", substring = true).fetchSemanticsNode().boundsInRoot
        val start = lift()
        val destination = start + Offset(origin.width * 2.35f, origin.height * 1.35f)
        move(destination)
        val root = compose.onNodeWithTag("grid-root")
        val image = root.captureToImage()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(File(context.filesDir, "drag-review").apply { mkdirs() }, "floating-card.png")
        file.outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
        val floating = compose.onNodeWithTag("floating-card").fetchSemanticsNode().boundsInRoot
        assertEquals(destination.x, floating.left + (start.x - origin.left) * 1.04f, 2f)
        assertEquals(destination.y, floating.top + (start.y - origin.top) * 1.04f, 2f)

        val pixels = image.toPixelMap()
        val rootOrigin = root.fetchSemanticsNode().boundsInRoot.topLeft
        val oldCardPixel = origin.center - rootOrigin
        val originalColor = pixels[oldCardPixel.x.toInt(), oldCardPixel.y.toInt()]
        assertFalse("被拿起卡片不应留在原位", isOrange(originalColor))
        val cardPixel = floating.bottomRight - Offset(15f, 15f) - rootOrigin
        assertTrue("浮层应绘制原课程卡片颜色", isOrange(pixels[cardPixel.x.toInt(), cardPixel.y.toInt()]))
        val target = compose.runOnIdle { requireNotNull(drag.grids[week]?.targetAt(week, drag.pointer, 2, 1)) }
        val landing = compose.runOnIdle { requireNotNull(drag.grids[week]?.rectangle(target.day, target.startSection, 2)) }
        val landingPixel = landing.topLeft + Offset(12f, 12f) - rootOrigin
        val landingColor = pixels[landingPixel.x.toInt(), landingPixel.y.toInt()]
        assertTrue("落点应显示中性灰色", kotlin.math.abs(landingColor.red - landingColor.blue) < .09f)
    }

    @Test fun dropPreservesSectionGrabOffset() {
        lift()
        val target = compose.runOnIdle { requireNotNull(drag.grids[1]?.rectangle(3, 4, 2)) }
        move(target.topLeft + drag.grabOffset)
        release()
        assertEquals(CourseDragTarget(1, 3, 4), dropped)
        compose.runOnIdle { assertNull(drag.source); assertFalse(drag.lifted) }
    }

    @Test fun cancellingRestoresSourceWithoutDropping() {
        val start = lift()
        move(start + Offset(100f, 100f))
        compose.onNodeWithTag("grid-root").performTouchInput { cancel() }
        compose.runOnIdle { assertNull(drag.source); assertFalse(drag.lifted) }
        assertNull(dropped)
        assertEquals(0, held)
        compose.onNodeWithTag("floating-card").assertDoesNotExist()
    }

    @Test fun releasingOutsideGridCancelsMove() {
        lift()
        move(compose.runOnIdle { requireNotNull(drag.parent).positionInRoot() + Offset(8f, 8f) })
        release()
        assertNull(dropped)
        compose.runOnIdle { assertNull(drag.source) }
    }

    @Test fun releasingAfterDragBecomesReadyDoesNotOpenAdjustment() {
        lift()
        compose.runOnIdle { assertTrue(drag.lifted) }
        release()
        assertEquals(0, held)
        assertEquals(0, clicked)
        assertNull(dropped)
        compose.onNodeWithText("调课").assertDoesNotExist()
    }

    @Test fun adjustmentOnlyOpensAfterTappingItsButton() {
        press(650)
        release()
        assertEquals(0, held)
        compose.onNodeWithText("调课").performClick()
        assertEquals(1, held)
        assertEquals(0, clicked)
        assertNull(dropped)
        compose.onNodeWithText("复制").assertDoesNotExist()
    }

    @Test fun copyingThenLongPressingAnEmptyCellOffersPaste() {
        press(650)
        release()
        compose.onNodeWithText("复制").performClick()
        assertEquals(course to 1, clipboard)
        val target = compose.runOnIdle { requireNotNull(drag.grids[1]?.rectangle(3, 5, 1)) }
        val point = local(target.center)
        compose.onNodeWithTag("grid-root").performTouchInput {
            down(point); advanceEventTime(650); up()
        }
        compose.onNodeWithText("粘贴").assertExists()
        compose.onNodeWithText("调课").assertDoesNotExist()
        saveScreen("empty-cell-paste.png")
        compose.onNodeWithText("粘贴").performClick()
        assertEquals(CourseDragTarget(1, 3, 5), pasted)
        assertEquals(0, emptyClicked)
        assertEquals(0, held)
    }

    @Test fun cancellationWhileWaitingClearsMenuAndNeverStartsDrag() {
        press(650)
        compose.onNodeWithTag("grid-root").performTouchInput { cancel() }
        compose.runOnIdle { assertNull(drag.source); assertNull(drag.actions); assertFalse(drag.lifted) }
        assertNull(dropped)
        assertEquals(0, held)
    }

    @Test fun movementBeforeReadyAndReleaseCannotDropOrClick() {
        val start = press(650)
        move(start + Offset(80f, 80f))
        release()
        assertNull(dropped)
        assertEquals(0, clicked)
        assertEquals(0, held)
        compose.onNodeWithText("复制").assertExists()
    }

    @Test fun accessibilityLongClickOpensTheSameActionsWithoutStartingDrag() {
        compose.onNodeWithContentDescription("高等数学", substring = true)
            .performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText("调课").assertExists()
        compose.onNodeWithText("复制").assertExists()
        compose.onNodeWithText("继续按住以拖动").assertDoesNotExist()
        compose.runOnIdle { assertNull(drag.source); assertFalse(drag.lifted) }
    }

    @Test fun backDismissesActionsWithoutOpeningAnything() {
        press(650)
        release()
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithText("复制").assertDoesNotExist()
        assertEquals(0, clicked)
        assertEquals(0, held)
    }

    @Test fun actionPositionStaysInsideTimetableAtAllEdges() {
        for (window in listOf(IntSize(360, 640), IntSize(640, 360))) {
            val parent = IntRect(0, 72, window.width, window.height - 48)
            val popup = IntSize(220, 90)
            for (anchor in listOf(Rect(40f, 0f, 80f, 60f),
                Rect(window.width - 50f, parent.height - 70f, window.width.toFloat(), parent.height.toFloat()))) {
                val position = CourseActionPositionProvider(anchor, 8)
                    .calculatePosition(parent, window, LayoutDirection.Ltr, popup)
                assertTrue(position.x >= parent.left)
                assertTrue(position.x + popup.width <= parent.right)
                assertTrue(position.y >= parent.top)
                assertTrue(position.y + popup.height <= parent.bottom)
            }
        }
    }

    @Test fun shortTapKeepsCourseDetailsAction() {
        val point = local(sourceBounds().center)
        compose.onNodeWithTag("grid-root").performTouchInput { down(point); advanceEventTime(70); up() }
        compose.runOnIdle { assertNull(drag.source) }
        assertEquals(1, clicked)
        assertEquals(0, held)
    }

    @Test fun scrollingBeforeLongPressDoesNotLiftCard() {
        val point = local(sourceBounds().center)
        compose.onNodeWithTag("grid-root").performTouchInput {
            down(point); advanceEventTime(40); moveTo(point + Offset(0f, 120f)); up()
        }
        compose.runOnIdle { assertNull(drag.source); assertFalse(drag.lifted) }
        assertNull(dropped)
        assertEquals(0, held)
    }

    @Test fun floatingCardSurvivesSourceWeekDisposal() {
        lift()
        val bounds = drag.sourceBounds
        compose.runOnIdle { week = 2 }
        compose.waitForIdle()
        compose.runOnIdle { assertNull(drag.grids[1]); assertNotNull(drag.source) }
        compose.onNodeWithTag("floating-card").assertExists()
        assertEquals(bounds, drag.sourceBounds)
        val target = compose.runOnIdle { requireNotNull(drag.grids[2]?.rectangle(4, 5, 2)) }
        move(target.topLeft + drag.grabOffset)
        release()
        assertEquals(CourseDragTarget(2, 4, 5), dropped)
    }

    private fun isOrange(color: Color) = color.red > .55f && color.green > .3f && color.blue < .4f && color.red > color.blue * 1.5f

    private fun saveScreen(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val directory = File(instrumentation.targetContext.filesDir, "drag-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
