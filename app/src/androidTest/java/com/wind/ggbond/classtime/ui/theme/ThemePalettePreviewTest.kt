package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.ui.components.ThemePalettePreview
import com.wind.ggbond.classtime.ui.screen.coursecolor.CoursePalettePreview
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class ThemePalettePreviewTest {
    @get:Rule val compose = createComposeRule()

    @Test fun 明暗主题和真实课程颜色实时预览() {
        var seed by mutableIntStateOf(0xFF228FC0.toInt())
        compose.setContent {
            MaterialTheme {
                Surface {
                    Column(Modifier.width(360.dp).padding(20.dp)) {
                        ThemePalettePreview(seed)
                        CoursePalettePreview(listOf("嵌入式技术及应用" to "#A8D8BF", "高等数学" to "#D7BEE3"))
                    }
                }
            }
        }
        compose.onNodeWithText("浅色").assertIsDisplayed()
        compose.onNodeWithText("深色").assertIsDisplayed()
        compose.onNodeWithText("嵌入式技术及应用").assertIsDisplayed()
        val before = compose.onRoot().captureToImage().asAndroidBitmap()
        save("palette-cool.png", before)
        compose.runOnIdle { seed = 0xFFE58D39.toInt() }
        val after = compose.onRoot().captureToImage().asAndroidBitmap()
        assertFalse(before.sameAs(after))
        save("palette-warm.png", after)
    }

    private fun save(name: String, bitmap: Bitmap) {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,
            "wallpaper-review").apply { mkdirs() }
        File(directory, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
