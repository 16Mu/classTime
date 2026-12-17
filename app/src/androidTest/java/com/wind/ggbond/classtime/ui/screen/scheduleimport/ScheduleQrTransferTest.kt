package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.domain.transfer.*
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ScheduleQrTransferTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun 自动轮播实际图像接收并确认新建与合并课表() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        val database = Room.inMemoryDatabaseBuilder(context, CourseDatabase::class.java).build()
        val store = TimetableTransferStore(context, database, QuietReminders(), BackgroundThemeManager(context))
        val initialBrightness = compose.activity.window.attributes.screenBrightness
        val random = Random(18)
        val transfer = TimetableJson.decode(TimetableJson.encode(TimetableTransfer(
            schedule = TransferSchedule("面对面验收课表", "示例大学", "2026-09-01", 20),
            classTimes = listOf(TransferTimeSlot(1, "08:00", "08:45"), TransferTimeSlot(2, "08:55", "09:40")),
            courses = List(18) { index ->
                TransferCourse("课程 ${index + 1}", (1..16).toList(), TransferSlot(index % 7 + 1, 1, 2),
                    TransferDetails(location = "教学楼 ${index + 101}"), color = "#225599",
                    extras = TransferExtras(note = buildString { repeat(80) { append(('a'.code + random.nextInt(26)).toChar()) } },
                        reminderEnabled = false,
                        adjustments = if (index == 0) listOf(TransferAdjustment(1, 2, TransferSlot(4, 1, 2))) else emptyList(),
                        exams = if (index == 0) listOf(TransferExam(18, location = "实验楼")) else emptyList()))
            }
        )))
        lateinit var sender: ScheduleQrViewModel
        lateinit var receiver: TransferImportViewModel
        val pageLifecycle = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        val dark = mutableStateOf(false)
        try {
            store.save(transfer, true)
            compose.runOnUiThread {
                pageLifecycle.lifecycle.currentState = Lifecycle.State.RESUMED
                sender = ScheduleQrViewModel(store)
                receiver = TransferImportViewModel(context, store)
            }
            compose.setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides pageLifecycle) {
                    CourseScheduleTheme(darkTheme = dark.value) {
                        val nav = rememberNavController()
                        NavHost(nav, startDestination = Screen.ScheduleQr.route) {
                            composable(Screen.ScheduleQr.route) { ScheduleQrScreen(nav, sender) }
                            composable(Screen.ScheduleQrScan.route) { ScheduleQrScanScreen(nav, receiver) }
                        }
                    }
                }
            }
            compose.waitUntil(10000) { compose.onAllNodesWithTag("transfer-frame-number").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("下一张").assertDoesNotExist()
            compose.onNodeWithText("暂停播放").assertDoesNotExist()
            compose.onNodeWithText("帧/秒", substring = true).assertDoesNotExist()
            val initialFrame = frameText()
            compose.waitUntil(3000) { frameText() != initialFrame }
            save("sender-light.png")
            compose.runOnIdle { dark.value = true }
            save("sender-dark.png")
            val first = decodeVisibleQr()
            assertTrue(first.startsWith("CT1:"))

            // 页面生命周期降到 STARTED，同时保持测试宿主可见以读取实际帧。
            compose.runOnUiThread { pageLifecycle.lifecycle.currentState = Lifecycle.State.STARTED }
            compose.waitForIdle()
            val background = frameText()
            assertEquals(initialBrightness, compose.activity.window.attributes.screenBrightness)
            Thread.sleep(700)
            assertEquals("切到后台应停止轮播", background, frameText())
            compose.runOnUiThread { pageLifecycle.lifecycle.currentState = Lifecycle.State.RESUMED }
            compose.waitUntil(3000) { frameText() != background }
            assertEquals(1f, compose.activity.window.attributes.screenBrightness)

            val seen = mutableSetOf<String>()
            val deadline = System.currentTimeMillis() + 15000
            while (receiver.preview.value == null && System.currentTimeMillis() < deadline) {
                val text = decodeVisibleQr()
                seen += text
                compose.runOnUiThread { receiver.receiveQr(text) }
                compose.waitUntil(3000) { !receiver.busy.value }
                if (receiver.preview.value == null) {
                    val current = frameText()
                    compose.waitUntil(3000) { frameText() != current }
                }
            }
            assertNotNull("实际绘制的循环二维码应可以完整解码", receiver.preview.value)
            assertTrue(seen.size > 1)
            assertEquals(18, receiver.preview.value!!.timetable.courses.size)
            assertEquals(1, database.scheduleDao().getAllSchedulesList().size)
            compose.onNodeWithText("扫一扫").performClick()
            compose.onNodeWithText("导入为新课表").assertIsDisplayed()
            save("receiver-preview-dark.png")
            compose.onNodeWithText("导入", useUnmergedTree = true).performClick()
            compose.waitUntil(10000) { receiver.importedCount.value != null }
            compose.onNodeWithText("已导入 18 条课程").assertIsDisplayed()
            save("receiver-complete-dark.png")
            assertEquals(initialBrightness, compose.activity.window.attributes.screenBrightness)
            val newSchedule = database.scheduleDao().getCurrentSchedule()!!
            assertEquals(2, database.scheduleDao().getAllSchedulesList().size)
            assertEquals(18, database.courseDao().getAllCoursesBySchedule(newSchedule.id).first().size)
            assertEquals(1, database.courseAdjustmentDao().getAdjustmentsByScheduleSync(newSchedule.id).size)
            assertEquals(2, database.examDao().getAllExams().first().size)
            assertEquals(2, database.classTimeDao().getClassTimesByConfigSync(newSchedule.classTimeConfigName).size)
            compose.runOnUiThread { seen.forEach(receiver::receiveQr) }
            assertNull(receiver.preview.value)

            compose.onNodeWithText("继续接收").performClick()
            compose.runOnIdle { dark.value = false }
            compose.waitUntil(8000) { compose.onAllNodesWithText("将对方的二维码放入框内").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("将对方的二维码放入框内").assertIsDisplayed()
            save("receiver-camera-light.png")
            for (text in seen) {
                compose.runOnUiThread { receiver.receiveQr(text) }
                compose.waitUntil(3000) { !receiver.busy.value }
            }
            compose.onNodeWithText("导入为新课表").performClick()
            compose.onNodeWithText("导入", useUnmergedTree = true).performClick()
            compose.waitUntil(10000) { receiver.importedCount.value != null }
            compose.onNodeWithText("课表已合并，没有新增课程").assertIsDisplayed()
            assertEquals(2, database.scheduleDao().getAllSchedulesList().size)
            assertEquals(18, database.courseDao().getAllCoursesBySchedule(newSchedule.id).first().size)
            assertEquals(2, database.examDao().getAllExams().first().size)
            save("receiver-merged-light.png")
        } finally {
            compose.runOnUiThread { compose.activity.viewModelStore.clear() }
            database.close()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun 横屏和小屏大字体均完整显示二维码() {
        val viewport = mutableStateOf(DpSize(720.dp, 320.dp))
        val fontScale = mutableStateOf(1f)
        val random = Random(41)
        val transfer = TimetableTransfer(courses = List(12) { index ->
            TransferCourse("课程 $index", listOf(1, 2), TransferSlot(1, 1, 2), extras = TransferExtras(
                note = buildString { repeat(100) { append(('a'.code + random.nextInt(26)).toChar()) } }))
        })
        val frames = TimetableQr.frames(transfer)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(viewport.value)) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale.value)) {
                    CourseScheduleTheme { ScheduleQrPlayer(frames) }
                }
            }
        }
        compose.waitUntil(5000) { frameText() != "1 / ${frames.size}" }
        compose.onNodeWithTag("transfer-qr").assertIsDisplayed()
        compose.onNodeWithText("让对方打开「面对面扫一扫」").assertIsDisplayed()
        assertTrue(decodeVisibleQr() in frames)
        save("sender-landscape.png")
        compose.runOnIdle { viewport.value = DpSize(360.dp, 640.dp); fontScale.value = 2f }
        compose.onNodeWithText("让对方打开「面对面扫一扫」").assertIsDisplayed()
        compose.onNodeWithTag("transfer-qr").assertIsDisplayed()
        save("sender-small-large-text-qr.png")
        assertTrue(decodeVisibleQr() in frames)
    }

    private fun frameText(): String = compose.onNodeWithTag("transfer-frame-number").fetchSemanticsNode()
        .config[androidx.compose.ui.semantics.SemanticsProperties.Text].first().text

    private fun decodeVisibleQr(): String {
        val bitmap = compose.onNodeWithTag("transfer-qr").captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
        } catch (error: com.google.zxing.NotFoundException) {
            val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "qr-review").apply { mkdirs() }
            File(directory, "decode-failed.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            throw AssertionError("实际二维码截图无法识别：${bitmap.width} × ${bitmap.height}", error)
        }
    }

    private fun save(name: String) {
        compose.waitForIdle()
        // 等原生对话框窗口的淡入结束后再抓取，避免把过渡帧当成最终样式。
        Thread.sleep(350)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val directory = File(instrumentation.targetContext.filesDir, "qr-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private class QuietReminders : IAlarmScheduler {
        override suspend fun scheduleCourseReminders(course: Course) = Unit
        override suspend fun scheduleAllCourseReminders(scheduleId: Long) = Unit
        override suspend fun cancelCourseReminders(courseId: Long) = Unit
        override suspend fun cancelAllReminders() = Unit
        override suspend fun cancelAllCourseReminders(scheduleId: Long) = Unit
        override suspend fun rescheduleAllReminders() = Unit
        override suspend fun cleanExpiredReminders() = Unit
        override suspend fun getReminderStats() = IAlarmScheduler.ReminderStats(0, 0, 0, 0)
        override suspend fun updateReminderTime(courseId: Long, newReminderMinutes: Int) = Unit
        override suspend fun rescheduleRemindersForAdjustment(adjustment: CourseAdjustment) = Unit
        override suspend fun toggleCourseReminder(courseId: Long, enabled: Boolean) = Unit
        override suspend fun toggleSingleReminder(reminder: Reminder, enabled: Boolean) = Unit
        override suspend fun deleteSingleReminder(reminder: Reminder) = Unit
        override suspend fun getTodayReminders() = emptyList<Reminder>()
        override suspend fun getUpcomingReminders() = emptyList<Reminder>()
        override fun scheduleTestAlarm(courseId: Long, weekNumber: Int, triggerTime: Long, isNextCourse: Boolean,
            currentCourseName: String, isSameCourseClassroom: Boolean, isClassEnd: Boolean) = false
    }
}
