package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFieldStyle
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.CourseCardStyle
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCard
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCardFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class CourseCardStyleRenderingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun letterSpacingLineHeightAndFieldSpacingChangeRenderedCourseText() {
        var style by mutableStateOf(textOnlyStyle())
        compose.setContent {
            MaterialTheme {
                Surface(color = Color.White) {
                    Box(Modifier.size(width = 300.dp, height = 180.dp).background(Color.White)) {
                        CourseCardFields(
                            course = sampleCourse,
                            style = style,
                            mode = CourseCardMode.SCROLL,
                            color = Color.Black,
                            background = Color.White,
                            modifier = Modifier.fillMaxSize().testTag("course-fields-renderer"),
                            gridPresentation = false,
                        )
                    }
                }
            }
        }

        compose.waitForIdle()
        val initialInk = inkBounds("course-card-field-course_name")
            ?: throw AssertionError("Course name did not render any dark glyph pixels")
        val initialNameHeight = fieldBounds(CourseCardField.COURSE_NAME).height
        val initialTeacherInk = inkBounds("course-card-field-teacher")
            ?: throw AssertionError("Teacher did not render any dark glyph pixels")

        compose.runOnIdle {
            val name = style.fieldStyles.getValue(CourseCardField.COURSE_NAME)
            style = style.copy(fieldStyles = style.fieldStyles + (
                CourseCardField.COURSE_NAME to name.copy(letterSpacingSp = 1.5f)
            ))
        }
        compose.waitForIdle()
        val spacedInk = inkBounds("course-card-field-course_name")
            ?: throw AssertionError("Spaced course name did not render any dark glyph pixels")
        assertTrue(
            "Changing letter spacing should spread the rendered glyphs",
            spacedInk.width > initialInk.width + 4,
        )

        compose.runOnIdle {
            val teacher = style.fieldStyles.getValue(CourseCardField.TEACHER)
            style = style.copy(fieldStyles = style.fieldStyles + (
                CourseCardField.TEACHER to teacher.copy(fontSizeSp = 24f)
            ))
        }
        compose.waitForIdle()
        val largerTeacherInk = inkBounds("course-card-field-teacher")
            ?: throw AssertionError("Larger teacher text did not render any dark glyph pixels")
        assertTrue(
            "Changing font size should enlarge the rendered teacher text",
            largerTeacherInk.width > initialTeacherInk.width && largerTeacherInk.height > initialTeacherInk.height,
        )

        compose.runOnIdle { style = style.copy(lineHeightScale = 1.4f) }
        compose.waitForIdle()
        val tallerNameHeight = fieldBounds(CourseCardField.COURSE_NAME).height
        assertTrue("Line-height scale should change the rendered text bounds", tallerNameHeight > initialNameHeight + 6f)
        val lineHeightFieldGap = fieldBounds(CourseCardField.TEACHER).top -
            fieldBounds(CourseCardField.COURSE_NAME).top

        compose.runOnIdle { style = style.copy(fieldSpacingDp = 12f) }
        compose.waitForIdle()
        val spacedFieldGap = fieldBounds(CourseCardField.TEACHER).top -
            fieldBounds(CourseCardField.COURSE_NAME).top
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        assertTrue(
            "Field spacing should increase the rendered distance by 12dp",
            kotlin.math.abs((spacedFieldGap - lineHeightFieldGap) - 12f * density) < 2f,
        )
    }

    @Test
    fun scrollCardPaddingMovesRenderedTextAndCornerRadiusChangesPixels() {
        var style by mutableStateOf(scrollCardStyle())
        compose.setContent {
            MaterialTheme {
                Surface(color = Color.White) {
                    Box(Modifier.size(width = 360.dp, height = 220.dp).background(Color.White)) {
                        CourseCard(
                            weekNumber = 1,
                            course = sampleCourse,
                            onClick = {},
                            semesterStartDate = LocalDate.of(2026, 12, 7),
                            todayMode = true,
                            cardStyle = style,
                            modifier = Modifier.fillMaxWidth().testTag("scroll-style-card"),
                        )
                    }
                }
            }
        }

        compose.waitForIdle()
        val initialCardBounds = compose.onNodeWithTag("scroll-style-card").fetchSemanticsNode().boundsInRoot
        val initialFieldBounds = fieldBounds(CourseCardField.COURSE_NAME)
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val initialHorizontalInset = (initialFieldBounds.left - initialCardBounds.left) / density
        val initialVerticalInset = (initialFieldBounds.top - initialCardBounds.top) / density

        compose.runOnIdle {
            style = style.copy(horizontalPaddingDp = 20f, verticalPaddingDp = 18f)
        }
        compose.waitForIdle()
        val paddedCardBounds = compose.onNodeWithTag("scroll-style-card").fetchSemanticsNode().boundsInRoot
        val paddedFieldBounds = fieldBounds(CourseCardField.COURSE_NAME)
        val paddedHorizontalInset = (paddedFieldBounds.left - paddedCardBounds.left) / density
        val paddedVerticalInset = (paddedFieldBounds.top - paddedCardBounds.top) / density
        assertEquals(12f, paddedHorizontalInset - initialHorizontalInset, 1f)
        assertEquals(10f, paddedVerticalInset - initialVerticalInset, 1f)
        val squareCorners = captureCardPixels()

        compose.runOnIdle { style = style.copy(cornerRadiusDp = 28f) }
        compose.waitForIdle()
        val roundedCorners = captureCardPixels()
        assertTrue(
            "Card corner radius should change rendered card pixels",
            changedPixelCount(squareCorners, roundedCorners) > 100,
        )
    }

    private fun fieldBounds(field: CourseCardField) =
        compose.onNodeWithTag("course-card-field-${field.name.lowercase()}", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

    private fun inkBounds(tag: String): InkBounds? {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var left = bitmap.width
        var right = -1
        var top = bitmap.height
        var bottom = -1
        pixels.forEachIndexed { index, pixel ->
            if (android.graphics.Color.red(pixel) < 160 &&
                android.graphics.Color.green(pixel) < 160 &&
                android.graphics.Color.blue(pixel) < 160
            ) {
                val x = index % bitmap.width
                val y = index / bitmap.width
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
        return if (right < left || bottom < top) null else InkBounds(left, top, right, bottom)
    }

    private fun captureCardPixels(): IntArray {
        val bitmap = compose.onNodeWithTag("scroll-style-card").captureToImage().asAndroidBitmap()
        return IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }
    }

    private fun changedPixelCount(first: IntArray, second: IntArray): Int {
        assertEquals(first.size, second.size)
        return first.indices.count { index -> first[index] != second[index] }
    }

    private fun textOnlyStyle(): CourseCardStyle {
        val defaults = TimetableCardStyles.Default.scroll
        return defaults.copy(
            fieldOrder = listOf(CourseCardField.COURSE_NAME, CourseCardField.TEACHER),
            fieldStyles = defaults.fieldStyles.mapValues { (_, value) -> value.copy(visible = false) } + mapOf(
                CourseCardField.COURSE_NAME to CourseCardFieldStyle(
                    visible = true,
                    fontSizeSp = 20f,
                    letterSpacingSp = 0f,
                    maxLines = 1,
                ),
                CourseCardField.TEACHER to CourseCardFieldStyle(
                    visible = true,
                    fontSizeSp = 16f,
                    letterSpacingSp = 0f,
                    maxLines = 1,
                ),
            ),
            lineHeightScale = 1f,
            fieldSpacingDp = 0f,
            horizontalPaddingDp = 0f,
            verticalPaddingDp = 0f,
            cornerRadiusDp = 0f,
        )
    }

    private fun scrollCardStyle(): CourseCardStyle {
        val defaults = TimetableCardStyles.Default.scroll
        return defaults.copy(
            fieldOrder = listOf(CourseCardField.COURSE_NAME),
            fieldStyles = defaults.fieldStyles.mapValues { (_, value) -> value.copy(visible = false) } + mapOf(
                CourseCardField.COURSE_NAME to CourseCardFieldStyle(
                    visible = true,
                    fontSizeSp = 18f,
                    letterSpacingSp = 0f,
                    maxLines = 1,
                ),
            ),
            lineHeightScale = 1f,
            fieldSpacingDp = 0f,
            horizontalPaddingDp = 8f,
            verticalPaddingDp = 8f,
            cornerRadiusDp = 0f,
        )
    }

    private data class InkBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left + 1
        val height: Int get() = bottom - top + 1
    }

    private companion object {
        val sampleCourse = Course(
            courseName = "WXYZ",
            teacher = "Teacher",
            classroom = "A301",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 1,
            weeks = listOf(1),
            color = "#3366CC",
            reminderEnabled = false,
        )
    }
}
