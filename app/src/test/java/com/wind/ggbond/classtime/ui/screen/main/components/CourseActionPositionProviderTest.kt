package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseActionPositionProviderTest {

    private val window = IntSize(360, 720)
    private val parent = IntRect(0, 0, 360, 720)
    private val popup = IntSize(160, 36)
    private val gap = 6
    private val edgeMargin = 6

    @Test
    fun middleCardPrefersAboveWithAnchorGapAndCenteredArrow() {
        val anchor = Rect(140f, 300f, 190f, 400f)
        val placement = CourseActionPositionProvider(anchor, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.ABOVE, placement.side)
        assertEquals(300 - gap - popup.height, placement.offset.y)
        assertEquals(165 - popup.width / 2, placement.offset.x)
        assertNotNull(placement.arrowCenterX)
        assertEquals(popup.width / 2f, placement.arrowCenterX!!, 0.5f)
    }

    @Test
    fun topLeftCornerCardPlacesBelowClampedToLeftEdgeWithArrowPointingToAnchorCenter() {
        val anchor = Rect(24f, 0f, 70f, 80f)
        val placement = CourseActionPositionProvider(anchor, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.BELOW, placement.side)
        assertEquals(edgeMargin, placement.offset.x)
        assertEquals(80 + gap, placement.offset.y)
        assertNotNull(placement.arrowCenterX)
        assertEquals(anchor.center.x - edgeMargin, placement.arrowCenterX!!, 0.5f)
    }

    @Test
    fun topRightCornerCardPlacesBelowClampedToRightEdgeWithoutOverflow() {
        val anchor = Rect(310f, 4f, 360f, 84f)
        val placement = CourseActionPositionProvider(anchor, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.BELOW, placement.side)
        assertEquals(window.width - edgeMargin - popup.width, placement.offset.x)
        assertEquals(84 + gap, placement.offset.y)
        assertTrue(placement.offset.x + popup.width <= parent.right - edgeMargin)
        assertNotNull(placement.arrowCenterX)
        assertEquals(anchor.center.x - placement.offset.x, placement.arrowCenterX!!, 0.5f)
    }

    @Test
    fun bottomLeftAndBottomRightCornerCardsPlaceAboveWithoutOverflow() {
        val bottomLeft = Rect(24f, 640f, 70f, 720f)
        val leftPlacement = CourseActionPositionProvider(bottomLeft, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.ABOVE, leftPlacement.side)
        assertEquals(edgeMargin, leftPlacement.offset.x)
        assertEquals(640 - gap - popup.height, leftPlacement.offset.y)
        assertEquals(bottomLeft.center.x - leftPlacement.offset.x, leftPlacement.arrowCenterX!!, 0.5f)

        val bottomRight = Rect(310f, 640f, 360f, 720f)
        val rightPlacement = CourseActionPositionProvider(bottomRight, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.ABOVE, rightPlacement.side)
        assertEquals(window.width - edgeMargin - popup.width, rightPlacement.offset.x)
        assertEquals(640 - gap - popup.height, rightPlacement.offset.y)
        assertEquals(bottomRight.center.x - rightPlacement.offset.x, rightPlacement.arrowCenterX!!, 0.5f)
    }

    @Test
    fun leftmostAndRightmostColumnsClampToExactEdgeMarginWithoutExcessPadding() {
        val leftmost = Rect(0f, 300f, 48f, 380f)
        val leftPlacement = CourseActionPositionProvider(leftmost, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.ABOVE, leftPlacement.side)
        assertEquals(edgeMargin, leftPlacement.offset.x)

        val rightmost = Rect(312f, 300f, 360f, 380f)
        val rightPlacement = CourseActionPositionProvider(rightmost, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.ABOVE, rightPlacement.side)
        assertEquals(window.width - edgeMargin - popup.width, rightPlacement.offset.x)
    }

    @Test
    fun tallSpanningCardFallsBackToRightOrLeftSideWhenAboveAndBelowDoNotFit() {
        // 左侧超长卡片：上下都放不下，优先放右侧
        val tallLeftCard = Rect(36f, 20f, 86f, 700f)
        val rightSide = CourseActionPositionProvider(tallLeftCard, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.RIGHT, rightSide.side)
        assertEquals(86 + gap, rightSide.offset.x)
        assertTrue(rightSide.offset.x + popup.width <= parent.right - edgeMargin)
        assertTrue(rightSide.offset.y >= edgeMargin && rightSide.offset.y + popup.height <= parent.bottom - edgeMargin)
        assertNull(rightSide.arrowCenterX)

        // 右侧超长卡片：上下都放不下，优先放左侧
        val tallRightCard = Rect(274f, 20f, 324f, 700f)
        val leftSide = CourseActionPositionProvider(tallRightCard, gap, edgeMargin)
            .calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.LEFT, leftSide.side)
        assertEquals(274 - gap - popup.width, leftSide.offset.x)
        assertTrue(leftSide.offset.x >= edgeMargin)
        assertTrue(leftSide.offset.y >= edgeMargin && leftSide.offset.y + popup.height <= parent.bottom - edgeMargin)
        assertNull(leftSide.arrowCenterX)
    }

    @Test
    fun tallCardInNarrowViewportFallsBackToCenterInsideSafeBounds() {
        val narrowWindow = IntSize(220, 140)
        val narrowParent = IntRect(0, 0, 220, 140)
        val tallCard = Rect(60f, 10f, 160f, 130f)
        val placement = CourseActionPositionProvider(tallCard, gap, edgeMargin)
            .calculatePlacement(narrowParent, narrowWindow, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.CENTER, placement.side)
        assertTrue(placement.offset.x >= edgeMargin)
        assertTrue(placement.offset.x + popup.width <= narrowParent.right - edgeMargin)
        assertTrue(placement.offset.y >= edgeMargin)
        assertTrue(placement.offset.y + popup.height <= narrowParent.bottom - edgeMargin)
        assertNull(placement.arrowCenterX)
    }

    @Test
    fun viewportTopProtectsWeekdayHeaderAndForcesBelowPlacement() {
        val headerHeight = 48
        // 第 1 节紧贴表头下方，如果不保护 viewportTop 会压住星期表头
        val firstSectionAnchor = Rect(120f, 52f, 170f, 132f)
        val placement = CourseActionPositionProvider(
            anchor = firstSectionAnchor,
            anchorGap = gap,
            edgeMargin = edgeMargin,
            viewportTop = headerHeight
        ).calculatePlacement(parent, window, LayoutDirection.Ltr, popup)

        assertEquals(PlacementSide.BELOW, placement.side)
        assertTrue(placement.offset.y >= headerHeight + edgeMargin)
        assertEquals(132 + gap, placement.offset.y)
    }

    @Test
    fun calculatePositionMatchesCalculatePlacementOffsetAndHandlesNonZeroAnchorBounds() {
        val offsetParent = IntRect(0, 72, 360, 672)
        val anchor = Rect(40f, 0f, 90f, 60f)
        val provider = CourseActionPositionProvider(anchor, gap, edgeMargin)
        val placement = provider.calculatePlacement(offsetParent, window, LayoutDirection.Ltr, popup)
        val position = provider.calculatePosition(offsetParent, window, LayoutDirection.Ltr, popup)

        assertEquals(placement.offset, position)
        assertTrue(position.x >= offsetParent.left)
        assertTrue(position.x + popup.width <= offsetParent.right)
        assertTrue(position.y >= offsetParent.top)
        assertTrue(position.y + popup.height <= offsetParent.bottom)
    }
}
