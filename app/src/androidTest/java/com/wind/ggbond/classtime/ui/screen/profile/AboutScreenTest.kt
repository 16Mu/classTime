package com.wind.ggbond.classtime.ui.screen.profile

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AboutScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsPackagedTimestampToTheSecondInsteadOfDuration() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val buildTime = context.assets.open("build-time.txt").bufferedReader().use { it.readText().trim() }
        assertTrue("打包时间应包含日期和精确到秒的时刻", buildTime.matches(Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        assertEquals(buildTime, LocalDateTime.parse(buildTime, formatter).format(formatter))

        var darkTheme by mutableStateOf(false)
        compose.setContent {
            CourseScheduleTheme(darkTheme = darkTheme) {
                AboutScreen(rememberNavController())
            }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(buildTime)).fetchSemanticsNodes().isNotEmpty()
        }
        for (dark in listOf(false, true)) {
            compose.runOnIdle { darkTheme = dark }
            compose.onNodeWithText("打包时间").assertIsDisplayed()
            compose.onNodeWithText(buildTime).assertIsDisplayed()
            compose.onNodeWithText("构建耗时（打包前）").assertDoesNotExist()
            compose.onNodeWithText("读取中").assertDoesNotExist()

            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val name = if (dark) "build-time-dark.png" else "build-time-light.png"
            File(context.getExternalFilesDir("about-review"), name).outputStream().use {
                image.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }
}
