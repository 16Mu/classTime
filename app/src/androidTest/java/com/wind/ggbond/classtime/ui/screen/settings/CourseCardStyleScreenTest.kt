package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardHorizontalAlignment
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.ui.screen.main.components.CourseCardFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class CourseCardStyleScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun gridPreviewShowsScheduleAndIndependentFieldVisibility() {
        var styles by mutableStateOf(TimetableCardStyles.Default)
        var mode by mutableStateOf(CourseCardMode.GRID)
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = mode,
                        style = styles.forMode(mode),
                        modifier = Modifier,
                        onStyleChange = { style, _ -> styles = styles.withStyle(mode, style) },
                        onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }

        compose.onNodeWithTag("card-style-preview-grid").assertIsDisplayed()
        compose.onNodeWithTag("timetable-live-preview").assertIsDisplayed()
        compose.onNodeWithText("大学英语").assertIsDisplayed()
        compose.onNodeWithText("体育").assertIsDisplayed()
        compose.onNodeWithText("大学英语").assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("代码：MATH101").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("field-visible-course_code"))
        compose.onNodeWithTag("field-visible-course_code").performClick()
        compose.onNodeWithText("代码：MATH101").assertIsDisplayed()
        savePreview("card-style-grid.png")
        compose.runOnIdle {
            assertTrue(styles.grid.fieldStyles.getValue(CourseCardField.COURSE_CODE).visible)
            assertEquals(false, styles.scroll.fieldStyles.getValue(CourseCardField.COURSE_CODE).visible)
        }
    }

    @Test
    fun scrollPreviewUsesCustomHeightWithoutOverwritingGridFields() {
        var styles by mutableStateOf(
            TimetableCardStyles.Default.withStyle(
                CourseCardMode.GRID,
                TimetableCardStyles.Default.grid.copy(
                    fieldStyles = TimetableCardStyles.Default.grid.fieldStyles + (
                        CourseCardField.COURSE_CODE to TimetableCardStyles.Default.grid.fieldStyles
                            .getValue(CourseCardField.COURSE_CODE).copy(visible = true)
                    ),
                ),
            ),
        )
        var mode by mutableStateOf(CourseCardMode.GRID)
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = mode,
                        style = styles.forMode(mode),
                        modifier = Modifier,
                        onStyleChange = { style, _ -> styles = styles.withStyle(mode, style) },
                        onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }

        compose.runOnIdle { mode = CourseCardMode.SCROLL }
        compose.onNodeWithTag("card-style-preview-scroll").assertIsDisplayed()
        compose.onNodeWithText("高等数学").assertIsDisplayed()
        compose.onNodeWithText("王老师").assertIsDisplayed()
        compose.onNodeWithText("正在上课").assertIsDisplayed()
        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("card-height-mode-fixed"))
        compose.onNodeWithTag("card-height-mode-fixed").performClick()
        compose.runOnIdle {
            assertEquals(CourseCardHeightMode.FIXED, styles.scroll.heightMode)
            assertEquals(false, styles.scroll.fieldStyles.getValue(
                com.wind.ggbond.classtime.data.model.CourseCardField.COURSE_CODE
            ).visible)
            assertEquals(true, styles.grid.fieldStyles.getValue(
                com.wind.ggbond.classtime.data.model.CourseCardField.COURSE_CODE
            ).visible)
        }
        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasTestTag("card-style-height"))
        compose.onNodeWithTag("card-style-height").assertIsDisplayed()
        compose.onNodeWithTag("card-style-height").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(216f))
        }
        compose.runOnIdle { assertEquals(216f, styles.scroll.heightDp) }
        compose.onNodeWithTag("card-style-preview-scroll").assertIsDisplayed()
        compose.onNodeWithTag("timetable-live-preview").assertIsDisplayed()
        savePreview("card-style-scroll.png")
    }

    @Test
    fun fieldTypographyAndFontFamilyUpdateTheLivePreview() {
        var style by mutableStateOf(TimetableCardStyles.Default.grid)
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = CourseCardMode.GRID,
                        style = style,
                        modifier = Modifier,
                        onStyleChange = { updated, _ -> style = updated },
                        onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }

        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("card-field-row-course_name"))
        compose.onNodeWithTag("card-field-row-course_name").performClick()
        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("field-font-size-course_name"))
        compose.onNodeWithTag("field-font-size-course_name").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(24f))
        }
        compose.runOnIdle {
            assertTrue(style.fieldStyles.getValue(CourseCardField.COURSE_NAME).fontSizeSp > 12f)
        }
        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("field-max-lines-course_name"))
        compose.onNodeWithTag("field-max-lines-course_name").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(6f))
        }
        compose.runOnIdle {
            assertTrue(style.fieldStyles.getValue(CourseCardField.COURSE_NAME).maxLines > 4)
        }
        compose.onNodeWithTag("card-style-settings-list").performScrollToNode(hasTestTag("field-letter-spacing-course_name"))
        compose.onNodeWithTag("field-letter-spacing-course_name")
            .performSemanticsAction(SemanticsActions.SetProgress) {
                assertTrue(it(0.8f))
            }
        compose.runOnIdle {
            assertEquals(0.8f, style.fieldStyles.getValue(CourseCardField.COURSE_NAME).letterSpacingSp, 0.05f)
        }

        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasTestTag("field-width-course_name"))
        compose.onNodeWithTag("field-width-course_name").performSemanticsAction(SemanticsActions.SetProgress) {
            assertTrue(it(0.5f))
        }
        compose.runOnIdle {
            assertEquals(0.5f, style.fieldStyles.getValue(CourseCardField.COURSE_NAME).widthFraction)
        }
        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasTestTag("field-align-end-course_name"))
        compose.onNodeWithTag("field-align-end-course_name").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(
                CourseCardHorizontalAlignment.END,
                style.fieldStyles.getValue(CourseCardField.COURSE_NAME).horizontalAlignment,
            )
        }

        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasTestTag("card-font-serif"))
        compose.onNodeWithTag("card-font-serif").performClick()
        compose.runOnIdle {
            assertEquals(CourseCardFontFamily.SERIF, style.fontFamily)
        }
        compose.onNodeWithTag("card-style-preview-grid").assertIsDisplayed()
    }

    @Test
    fun cardSpacingLineHeightPaddingAndCornerRadiusControlsUpdateTheStyle() {
        var style by mutableStateOf(TimetableCardStyles.Default.grid)
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = CourseCardMode.GRID,
                        style = style,
                        modifier = Modifier,
                        onStyleChange = { updated, _ -> style = updated },
                        onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }

        val controls = listOf(
            "card-style-line-height" to 1.4f,
            "card-style-field-spacing" to 12f,
            "card-style-horizontal-padding" to 20f,
            "card-style-vertical-padding" to 18f,
            "card-style-corner-radius" to 24f,
        )
        controls.forEach { (tag, value) ->
            compose.onNodeWithTag("card-style-settings-list")
                .performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.SetProgress) {
                assertTrue("Expected $tag to accept $value", it(value))
            }
        }

        compose.runOnIdle {
            assertEquals(1.4f, style.lineHeightScale, 0.05f)
            assertEquals(12f, style.fieldSpacingDp)
            assertEquals(20f, style.horizontalPaddingDp)
            assertEquals(18f, style.verticalPaddingDp)
            assertEquals(24f, style.cornerRadiusDp)
        }
    }

    @Test
    fun fieldWidthAndAlignmentChangeTheRenderedFieldBounds() {
        val baseStyle = TimetableCardStyles.Default.grid
        val style = baseStyle.copy(
            fieldOrder = listOf(CourseCardField.COURSE_NAME),
            fieldStyles = baseStyle.fieldStyles.mapValues { (_, fieldStyle) -> fieldStyle.copy(visible = false) } + (
                CourseCardField.COURSE_NAME to baseStyle.fieldStyles.getValue(CourseCardField.COURSE_NAME).copy(
                    visible = true,
                    widthFraction = 0.5f,
                    horizontalAlignment = CourseCardHorizontalAlignment.END,
                )
            ),
        )
        val sample = Course(
            id = 12,
            courseName = "高等数学",
            teacher = "张老师",
            classroom = "教学楼 204",
            dayOfWeek = 1,
            startSection = 1,
            sectionCount = 2,
            weeks = (1..16).toList(),
        )
        compose.setContent {
            MaterialTheme {
                Surface {
                    Box(Modifier.width(240.dp).height(100.dp).testTag("field-width-host")) {
                        CourseCardFields(
                            course = sample,
                            style = style,
                            mode = CourseCardMode.GRID,
                            color = Color.Black,
                            background = Color.White,
                            modifier = Modifier.fillMaxSize(),
                            gridPresentation = false,
                        )
                    }
                }
            }
        }

        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val hostBounds = compose.onNodeWithTag("field-width-host").fetchSemanticsNode().boundsInRoot
        val fieldBounds = compose.onNodeWithTag("course-card-field-course_name").fetchSemanticsNode().boundsInRoot
        assertTrue("Field width should be half the card width", kotlin.math.abs(fieldBounds.width / density - 120f) < 2f)
        assertTrue("End-aligned field should finish at the card edge", kotlin.math.abs(fieldBounds.right - hostBounds.right) < 2f)
    }

    @Test
    fun movingTeacherUpChangesTheRenderedFieldOrder() {
        var style by mutableStateOf(TimetableCardStyles.Default.scroll)
        compose.setContent {
            MaterialTheme {
                Surface {
                    CourseCardStyleEditor(
                        mode = CourseCardMode.SCROLL,
                        style = style,
                        modifier = Modifier,
                        onStyleChange = { updated, _ -> style = updated },
                        onCommit = {},
                        previewContent = { previewMode, previewStyle, previewModifier ->
                            TestTimetablePreview(previewMode, previewStyle, previewModifier)
                        },
                    )
                }
            }
        }

        fun fieldTop(field: CourseCardField): Float = compose.onNodeWithText(when (field) {
            CourseCardField.CLASSROOM -> "教学楼 204"
            CourseCardField.TEACHER -> "王老师"
            else -> error("测试只比较教室和教师")
        }, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top

        compose.waitForIdle()
        assertTrue("Classroom should initially appear before teacher",
            fieldTop(CourseCardField.CLASSROOM) < fieldTop(CourseCardField.TEACHER))

        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasContentDescription("教师上移"))
        compose.onNodeWithContentDescription("教师上移").performClick()
        compose.waitForIdle()

        compose.runOnIdle {
            assertEquals(
                listOf(CourseCardField.COURSE_NAME, CourseCardField.TEACHER, CourseCardField.CLASSROOM),
                style.fieldOrder.take(3),
            )
        }
        compose.onNodeWithTag("card-style-preview-scroll").assertIsDisplayed()
        assertTrue("Teacher should move above classroom in the live preview",
            fieldTop(CourseCardField.TEACHER) < fieldTop(CourseCardField.CLASSROOM))
    }

    private fun savePreview(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "course-card-style-preview")
        assertTrue("Could not create the preview output directory", directory.isDirectory || directory.mkdirs())
        val output = File(directory, name)
        val bitmap = compose.onNodeWithTag("card-style-preview-${if (name.contains("scroll")) "scroll" else "grid"}")
            .captureToImage().asAndroidBitmap()
        output.outputStream().use { stream ->
            assertTrue("Could not encode preview as PNG", bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        val pngSignature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val actualSignature = output.inputStream().buffered().use { input ->
            ByteArray(pngSignature.size).also { signature ->
                for (index in signature.indices) signature[index] = input.read().toByte()
            }
        }
        assertTrue("Preview file is not a complete PNG: ${output.absolutePath}",
            output.length() > pngSignature.size && actualSignature.contentEquals(pngSignature))
    }
}
