package com.wind.ggbond.classtime.ui.screen.welcome

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class AcademicOnboardingTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun 功能介绍展示现有能力且可以前进返回和完成() {
        var completed = false
        compose.setContent {
            CourseScheduleTheme {
                FeatureIntroductionScreen(onComplete = { completed = true }, onSkip = {})
            }
        }
        save("onboarding-academic.png")
        compose.onNodeWithText("教务导入").assertIsDisplayed()
        listOf("临时调课", "课表传输", "本地课表").forEach { title ->
            compose.onNodeWithText("下一步").performClick()
            compose.onNodeWithText(title).assertIsDisplayed()
        }
        save("onboarding-local.png")
        compose.onNodeWithText("上一步").performClick()
        compose.onNodeWithText("课表传输").assertIsDisplayed()
        compose.onNodeWithText("下一步").performClick()
        compose.onNode(hasText("开始使用") and hasClickAction()).performClick()
        compose.runOnIdle { assertTrue("完成按钮应触发下一步", completed) }
    }

    @Test
    fun 首次启动引导正确显示教务导入和课表传输() {
        var completed = false
        compose.setContent {
            CourseScheduleTheme {
                UnifiedOnboardingScreen(onComplete = { completed = true }, disclaimerAccepted = true)
            }
        }
        waitForText("教务导入")
        save("onboarding-welcome.png")
        compose.onNodeWithText("教务导入").assertIsDisplayed()
        compose.onNodeWithText("继续").performClick()
        waitForText("课表传输")
        compose.onNodeWithText("课表传输").assertIsDisplayed()
        compose.onNodeWithText("自动更新").assertDoesNotExist()
        save("onboarding-current.png")
        compose.onNodeWithText("继续").performClick()
        waitForText("核对学期与作息")
        compose.onNodeWithText("核对学期与作息").assertIsDisplayed()
        save("onboarding-start.png")
        compose.onNode(hasText("进入时课") and hasClickAction()).performClick()
        compose.runOnIdle { assertTrue("首次启动引导应可完成", completed) }
    }

    @Test
    fun 勾选同意不会跳过最终确认进入主界面() {
        var completed = false
        compose.setContent {
            CourseScheduleTheme {
                UnifiedOnboardingScreen(onComplete = { completed = true }, disclaimerAccepted = false)
            }
        }

        waitForText("教务导入")
        compose.onNodeWithText("跳过").performClick()
        waitForText("阅读免责声明与用户协议")
        compose.onNodeWithText("同意并开始").assertIsNotEnabled()

        compose.onNodeWithText("阅读免责声明与用户协议").performClick()
        waitForText("免责声明与用户协议")
        compose.onNodeWithText("返回引导").performClick()

        val consentLabel = "我已阅读并同意《免责声明与用户协议》"
        compose.onNodeWithText(consentLabel).performClick()
        compose.runOnIdle { assertFalse("勾选条款不能直接完成引导", completed) }
        compose.onNodeWithText("同意并开始").assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue("最终确认后应完成引导", completed) }
    }

    @Test
    fun 功能介绍可以跳过() {
        var skipped = false
        compose.setContent {
            CourseScheduleTheme { FeatureIntroductionScreen(onComplete = {}, onSkip = { skipped = true }) }
        }
        compose.onNodeWithText("跳过").performClick()
        compose.runOnIdle { assertTrue("跳过按钮应触发下一步", skipped) }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 5_000) {
            runCatching { compose.onNodeWithText(text).assertIsDisplayed() }.isSuccess
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "legacy-review").apply { mkdirs() }
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory, name).outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
