package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.isDialog
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

class ShiguangAutoSyncScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val sampleBinding = ShiguangSessionBinding(
        schoolId = "test-school",
        schoolName = "模拟学校",
        adapterId = "test-adapter",
        adapterName = "测试适配",
        scriptPath = "resources/test.js",
        loginUrl = "https://portal.example.edu/login",
        pageUrl = "https://portal.example.edu/timetable",
        scheduleId = 77
    )

    private fun emptySessionStore(context: android.content.Context): ShiguangSessionStore {
        val files = context.noBackupFilesDir.listFiles()
        assumeTrue("仅在没有既有教务绑定的测试环境中运行", files != null &&
            files.none { it.name.startsWith("shiguang-session.enc") })
        return ShiguangSessionStore(context)
    }

    @Test
    fun periodicSyncPausesForLoginAndResumesAfterTheBindingIsRestored() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sessions = emptySessionStore(context)
        val preferences = ShiguangAutoSyncPreferences(context)
        val scheduler = ShiguangAutoSyncScheduler(context, preferences, sessions)
        val before = preferences.current()
        val workManager = WorkManager.getInstance(context)

        fun awaitPeriodicWork(predicate: (List<WorkInfo>) -> Boolean) {
            val deadline = System.currentTimeMillis() + 10_000
            do {
                val infos = workManager.getWorkInfosForUniqueWork("shiguang-course-auto-sync")
                    .get(5, TimeUnit.SECONDS)
                if (predicate(infos)) return
                Thread.sleep(100)
            } while (System.currentTimeMillis() < deadline)
            throw AssertionError("教务周期同步状态未按预期变化")
        }

        try {
            sessions.save(sampleBinding)
            preferences.setRequiresUserAction(false)
            preferences.setEnabled(true)
            scheduler.refresh()
            awaitPeriodicWork { infos -> infos.any { it.state == WorkInfo.State.ENQUEUED } }

            preferences.setRequiresUserAction(true)
            scheduler.refresh()
            awaitPeriodicWork { infos -> infos.none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING } }

            preferences.setRequiresUserAction(false)
            scheduler.refresh()
            awaitPeriodicWork { infos -> infos.any { it.state == WorkInfo.State.ENQUEUED } }

            sessions.clear()
            scheduler.refresh()
            awaitPeriodicWork { infos -> !preferences.current().enabled &&
                infos.none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING } }
        } finally {
            if (sessions.binding.value != null) sessions.clear()
            preferences.recordSync(before.lastStatus, before.lastSyncAt, before.requiresUserAction)
            preferences.setEnabled(before.enabled)
            scheduler.refresh()
        }
    }

    @Test
    fun startupSyncEnqueuesOnceAndRespectsCooldown() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sessions = emptySessionStore(context)
        val preferences = ShiguangAutoSyncPreferences(context)
        val scheduler = ShiguangAutoSyncScheduler(context, preferences, sessions)
        val before = preferences.current()
        val workManager = WorkManager.getInstance(context)

        try {
            scheduler.cancelAll()
            sessions.save(sampleBinding)
            preferences.setEnabled(true)
            preferences.recordSync("尚未同步", at = 0L, requiresUserAction = false)

            val launchTime = System.currentTimeMillis()
            scheduler.triggerStartupSyncIfNeeded(launchTime)

            val deadline = System.currentTimeMillis() + 10_000
            var enqueued = false
            while (System.currentTimeMillis() < deadline) {
                val infos = workManager.getWorkInfosForUniqueWork("shiguang-course-startup-sync")
                    .get(5, TimeUnit.SECONDS)
                if (infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }) {
                    enqueued = true
                    break
                }
                Thread.sleep(100)
            }
            assertTrue("冷启动应入队一次性教务同步任务", enqueued)
            assertTrue("应记录本次冷启动尝试时间", preferences.current().lastAttemptAt == launchTime)
            assertTrue(
                "15 分钟冷却期内不得再次触发冷启动同步",
                !preferences.current().shouldTriggerStartupSync(launchTime + 5 * 60 * 1000L)
            )
            assertTrue(
                "超过 15 分钟冷却期后应允许再次冷启动同步",
                preferences.current().shouldTriggerStartupSync(launchTime + 15 * 60 * 1000L)
            )
        } finally {
            scheduler.cancelAll()
            if (sessions.binding.value != null) sessions.clear()
            preferences.recordSync(before.lastStatus, before.lastSyncAt, before.requiresUserAction)
            preferences.setEnabled(before.enabled)
            scheduler.refresh()
        }
    }

    @Test
    fun unboundStateShowsTheImportActionAndDisabledSyncControls() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = ShiguangAutoSyncPreferences(context)
        val sessions = emptySessionStore(context)
        val before = preferences.current()
        val scheduler = ShiguangAutoSyncScheduler(context, preferences, sessions)

        try {
            // 模拟从旧备份恢复的开关，由设置页自行核对本机绑定。
            preferences.setEnabled(true)
            preferences.setNotifyChanges(false)
            preferences.setIntervalHours(6)
            preferences.setRequiresUserAction(false)
            val viewModel = ShiguangAutoSyncViewModel(preferences, sessions, scheduler)
            compose.setContent {
                val navController = rememberNavController()
                CourseScheduleTheme(darkTheme = false) {
                    NavHost(navController = navController, startDestination = "sync-test") {
                        composable("sync-test") { ShiguangAutoSyncScreen(navController, viewModel) }
                        composable(Screen.SchoolSelection.route) { Text("选择教务学校") }
                    }
                }
            }

            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("尚未绑定教务系统").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("BETA").assertIsDisplayed()
            compose.onNodeWithText("导入课表并绑定").assertIsDisplayed()
            compose.onNodeWithContentDescription("自动同步").assertIsOff().assertIsNotEnabled()
            compose.onNodeWithText("每 6 小时").assertIsDisplayed()
            compose.onNodeWithText("每 6 小时").assertIsNotEnabled()

            sessions.save(sampleBinding)
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("模拟学校").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("测试适配").assertIsDisplayed()
            compose.onNodeWithContentDescription("自动同步").assertIsOff()
            compose.onNodeWithText("设置").performClick()
            compose.onNodeWithText("保存").assertIsNotEnabled()
            compose.onNodeWithText("账号").performTextInput("student001")
            compose.onNodeWithText("密码").performTextInput("test-password")
            compose.onNodeWithContentDescription("显示密码").performClick()
            compose.onNodeWithContentDescription("隐藏密码").performClick()
            compose.waitForIdle()
            val screenshotDirectory = requireNotNull(context.getExternalFilesDir("screenshots"))
            File(screenshotDirectory, "shiguang-login-credentials.png").outputStream().use {
                assertTrue(compose.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            compose.onNodeWithText("保存").performClick()
            compose.waitUntil(5_000) { sessions.binding.value?.credentials?.username == "student001" }
            compose.onNodeWithText("已加密保存").assertIsDisplayed()
            compose.onNodeWithText("编辑").performClick()
            compose.onNodeWithText("清除登录信息").performClick()
            compose.waitUntil(5_000) { sessions.binding.value?.credentials == null }
            compose.onNodeWithText("教务登录信息").assertDoesNotExist()
            compose.onNodeWithText("每 6 小时").performClick()
            compose.onNodeWithText("每 12 小时").performClick()
            compose.onNodeWithText("每 12 小时").assertIsDisplayed()
            compose.onNodeWithContentDescription("课程变化通知").performClick()
            compose.waitUntil(5_000) { preferences.current().notifyChanges }
            assertTrue(preferences.current().notifyChanges)
            preferences.setRequiresUserAction(true)
            compose.onNodeWithText("登录需要处理，自动同步已暂停").assertIsDisplayed()
            compose.onNodeWithText("更换或重新绑定教务系统").assertIsDisplayed()
            compose.waitForIdle()

            val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
            File(screenshotDirectory, "shiguang-auto-sync-screen.png").outputStream().use {
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }

            compose.onNodeWithText("更换或重新绑定教务系统").performClick()
            compose.onNodeWithText("选择教务学校").assertIsDisplayed()
            Unit
        } finally {
            if (sessions.binding.value != null) sessions.clear()
            preferences.setNotifyChanges(before.notifyChanges)
            preferences.setIntervalHours(before.intervalHours)
            preferences.recordSync(before.lastStatus, before.lastSyncAt, before.requiresUserAction)
            preferences.setEnabled(before.enabled)
            scheduler.refresh()
        }
    }
}
