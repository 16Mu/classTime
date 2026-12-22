package com.wind.ggbond.classtime.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseCardStyleTest {
    @Test
    fun defaultsKeepExistingGridAndScrollFieldsAndTypographySeparate() {
        val defaults = TimetableCardStyles.Default

        assertTrue(defaults.grid.fieldStyles.getValue(CourseCardField.COURSE_NAME).visible)
        assertTrue(defaults.grid.fieldStyles.getValue(CourseCardField.CLASSROOM).visible)
        assertTrue(defaults.grid.fieldStyles.getValue(CourseCardField.TEACHER).visible)
        assertFalse(defaults.grid.fieldStyles.getValue(CourseCardField.NOTE).visible)
        assertFalse(defaults.scroll.fieldStyles.getValue(CourseCardField.CREDIT).visible)
        assertEquals(12f, defaults.grid.fieldStyles.getValue(CourseCardField.COURSE_NAME).fontSizeSp)
        assertEquals(16f, defaults.scroll.fieldStyles.getValue(CourseCardField.COURSE_NAME).fontSizeSp)
        assertEquals(4, defaults.grid.fieldStyles.getValue(CourseCardField.COURSE_NAME).maxLines)
        assertEquals(6, defaults.grid.fieldStyles.getValue(CourseCardField.CLASSROOM).maxLines)
        assertEquals(2, defaults.grid.fieldStyles.getValue(CourseCardField.TEACHER).maxLines)
        assertEquals(3, defaults.scroll.fieldStyles.getValue(CourseCardField.TEACHER).maxLines)
        assertEquals(8f, defaults.grid.cornerRadiusDp)
        assertEquals(16f, defaults.scroll.cornerRadiusDp)
        assertEquals(CourseCardHeightMode.CONTENT, defaults.scroll.heightMode)
    }

    @Test
    fun codecRoundTripsIndependentFieldOrderAndTypography() {
        val grid = TimetableCardStyles.Default.grid.copy(
            fieldOrder = listOf(
                CourseCardField.TEACHER,
                CourseCardField.COURSE_NAME,
                CourseCardField.CLASSROOM,
                CourseCardField.COURSE_CODE,
                CourseCardField.CREDIT,
                CourseCardField.NOTE,
                CourseCardField.WEEK_EXPRESSION,
            ),
            fieldStyles = TimetableCardStyles.Default.grid.fieldStyles + (
                CourseCardField.TEACHER to CourseCardFieldStyle(
                    visible = true,
                    fontSizeSp = 18f,
                    letterSpacingSp = 0.4f,
                    widthFraction = 0.65f,
                    horizontalAlignment = CourseCardHorizontalAlignment.END,
                )
            ),
            fontFamily = CourseCardFontFamily.SERIF,
            cornerRadiusDp = 17f,
        )
        val encoded = CourseCardStyleCodec.encode(grid, CourseCardMode.GRID)
        val decoded = CourseCardStyleCodec.decode(encoded, CourseCardMode.GRID)

        assertEquals(grid.fieldOrder, decoded.fieldOrder)
        assertEquals(grid.fieldStyles.getValue(CourseCardField.TEACHER), decoded.fieldStyles.getValue(CourseCardField.TEACHER))
        assertEquals(CourseCardFontFamily.SERIF, decoded.fontFamily)
        assertEquals(17f, decoded.cornerRadiusDp)
    }

    @Test
    fun normalizationRepairsOrderAndClampsUserControls() {
        val malformed = TimetableCardStyles.Default.scroll.copy(
            fieldOrder = listOf(CourseCardField.NOTE, CourseCardField.NOTE),
            fieldSpacingDp = 100f,
            cornerRadiusDp = -10f,
            heightDp = 900f,
            fieldStyles = TimetableCardStyles.Default.scroll.fieldStyles + (
                CourseCardField.COURSE_NAME to CourseCardFieldStyle(
                    true,
                    40f,
                    -4f,
                    maxLines = 99,
                    widthFraction = 0.1f,
                    horizontalAlignment = CourseCardHorizontalAlignment.CENTER,
                )
            ) + (CourseCardField.TEACHER to CourseCardFieldStyle(true, 40f)),
        ).normalized(CourseCardMode.SCROLL)

        assertEquals(CourseCardField.values().size, malformed.fieldOrder.size)
        assertEquals(CourseCardField.values().toSet(), malformed.fieldOrder.toSet())
        assertEquals(16f, malformed.fieldSpacingDp)
        assertEquals(0f, malformed.cornerRadiusDp)
        assertEquals(320f, malformed.heightDp)
        assertEquals(28f, malformed.fieldStyles.getValue(CourseCardField.COURSE_NAME).fontSizeSp)
        assertEquals(-0.5f, malformed.fieldStyles.getValue(CourseCardField.COURSE_NAME).letterSpacingSp)
        assertEquals(6, malformed.fieldStyles.getValue(CourseCardField.COURSE_NAME).maxLines)
        assertEquals(0.25f, malformed.fieldStyles.getValue(CourseCardField.COURSE_NAME).widthFraction)
        assertEquals(CourseCardHorizontalAlignment.CENTER,
            malformed.fieldStyles.getValue(CourseCardField.COURSE_NAME).horizontalAlignment)
        assertEquals(24f, malformed.fieldStyles.getValue(CourseCardField.TEACHER).fontSizeSp)
    }

    @Test
    fun gridTextDefaultsCanExpandButKeepExplicitUserLineLimits() {
        val style = TimetableCardStyles.Default.grid.copy(
            fieldStyles = TimetableCardStyles.Default.grid.fieldStyles + (
                CourseCardField.CLASSROOM to CourseCardFieldStyle(
                    visible = true,
                    fontSizeSp = 11f,
                    maxLines = 2,
                )
            ),
        ).normalized(CourseCardMode.GRID)

        assertEquals(2, style.fieldStyles.getValue(CourseCardField.CLASSROOM).maxLines)
    }

    @Test
    fun gridCardsRemainContentSizedWhileScrollCardsAllowCustomHeights() {
        val requestedFixedGrid = TimetableCardStyles.Default.grid.copy(
            heightMode = CourseCardHeightMode.FIXED,
            heightDp = 280f,
        ).normalized(CourseCardMode.GRID)
        val customHeightScroll = TimetableCardStyles.Default.scroll.copy(
            heightMode = CourseCardHeightMode.MAXIMUM,
            heightDp = 216f,
        ).normalized(CourseCardMode.SCROLL)

        assertEquals(CourseCardHeightMode.CONTENT, requestedFixedGrid.heightMode)
        assertEquals(CourseCardHeightMode.MAXIMUM, customHeightScroll.heightMode)
        assertEquals(216f, customHeightScroll.heightDp)
    }

    @Test
    fun unreadableStoredValueUsesModeSpecificDefaults() {
        assertEquals(
            CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
            CourseCardStyleCodec.decode("not-json", CourseCardMode.SCROLL),
        )
    }

    @Test
    fun stylesSavedBeforeFieldLineLimitsWereAddedKeepTheirModeDefaults() {
        val legacyGrid = CourseCardStyleCodec.encode(
            CourseCardStyleDefaults.forMode(CourseCardMode.GRID),
            CourseCardMode.GRID,
        ).replace(Regex(",\"maxLines\":\\d+"), "")
        val legacyScroll = CourseCardStyleCodec.encode(
            CourseCardStyleDefaults.forMode(CourseCardMode.SCROLL),
            CourseCardMode.SCROLL,
        ).replace(Regex(",\"maxLines\":\\d+"), "")

        assertEquals(4, CourseCardStyleCodec.decode(legacyGrid, CourseCardMode.GRID)
            .fieldStyles.getValue(CourseCardField.COURSE_NAME).maxLines)
        assertEquals(6, CourseCardStyleCodec.decode(legacyGrid, CourseCardMode.GRID)
            .fieldStyles.getValue(CourseCardField.CLASSROOM).maxLines)
        assertEquals(3, CourseCardStyleCodec.decode(legacyScroll, CourseCardMode.SCROLL)
            .fieldStyles.getValue(CourseCardField.TEACHER).maxLines)
    }

    @Test
    fun stylesSavedBeforeFieldWidthAndAlignmentWereAddedKeepTheirDefaults() {
        val legacy = CourseCardStyleCodec.encode(
            CourseCardStyleDefaults.forMode(CourseCardMode.GRID),
            CourseCardMode.GRID,
        ).replace(Regex(",\"widthFraction\":\\d+(?:\\.\\d+)?"), "")
            .replace(Regex(",\"horizontalAlignment\":\"[A-Z]+\""), "")

        val decoded = CourseCardStyleCodec.decode(legacy, CourseCardMode.GRID)
            .fieldStyles.getValue(CourseCardField.TEACHER)

        assertEquals(1f, decoded.widthFraction)
        assertEquals(CourseCardHorizontalAlignment.START, decoded.horizontalAlignment)
    }

    @Test
    fun stylesSavedBeforeCardSpacingPaddingAndRadiusWereAddedKeepModeDefaults() {
        for (mode in CourseCardMode.values()) {
            val defaults = CourseCardStyleDefaults.forMode(mode)
            val legacy = CourseCardStyleCodec.encode(defaults, mode)
                .withoutLayoutValues("fieldSpacingDp", "horizontalPaddingDp", "verticalPaddingDp", "cornerRadiusDp")

            val decoded = CourseCardStyleCodec.decode(legacy, mode)

            assertEquals(defaults.fieldSpacingDp, decoded.fieldSpacingDp)
            assertEquals(defaults.horizontalPaddingDp, decoded.horizontalPaddingDp)
            assertEquals(defaults.verticalPaddingDp, decoded.verticalPaddingDp)
            assertEquals(defaults.cornerRadiusDp, decoded.cornerRadiusDp)
        }
    }

    @Test
    fun explicitlyZeroSpacingPaddingAndRadiusStayZero() {
        val zeroSpacing = TimetableCardStyles.Default.grid.copy(
            fieldSpacingDp = 0f,
            horizontalPaddingDp = 0f,
            verticalPaddingDp = 0f,
            cornerRadiusDp = 0f,
        )

        val decoded = CourseCardStyleCodec.decode(
            CourseCardStyleCodec.encode(zeroSpacing, CourseCardMode.GRID),
            CourseCardMode.GRID,
        )

        assertEquals(0f, decoded.fieldSpacingDp)
        assertEquals(0f, decoded.horizontalPaddingDp)
        assertEquals(0f, decoded.verticalPaddingDp)
        assertEquals(0f, decoded.cornerRadiusDp)
    }

    private fun String.withoutLayoutValues(vararg names: String): String =
        names.fold(this) { json, name ->
            json.replace(Regex(",\"$name\":-?\\d+(?:\\.\\d+)?"), "")
        }
}
