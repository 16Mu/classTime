package com.wind.ggbond.classtime.service

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.navigation.compose.rememberNavController
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.google.gson.Gson
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.data.repository.SettingsRepositoryImpl
import com.wind.ggbond.classtime.di.DebugReminderAccess
import com.wind.ggbond.classtime.domain.notification.CourseNotificationPolicy
import com.wind.ggbond.classtime.domain.notification.CourseNotificationSources
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.ui.screen.reminder.ReminderSettingsScreen
import com.wind.ggbond.classtime.ui.screen.reminder.ReminderSettingsViewModel
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.io.FileInputStream
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@SdkSuppress(minSdkVersion = 36)
class CourseLiveReminderTest {
    @get:Rule val compose = createComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val db get() = WidgetDatabaseProvider.getDatabase(context)
    private val scheduler: UnifiedReminderScheduler
        get() = EntryPointAccessors.fromApplication(context, DebugReminderAccess::class.java).reminderScheduler()
    private val settings get() = SettingsRepositoryImpl(context)
    private val runtimeStore get() = SharedPreferencesNotificationRuntimeStore(context, Gson())
    private var previousSchedule: Schedule? = null
    private var fixture: Schedule? = null
    private var previousReminder = false
    private var previousLeadMinutes = CourseNotificationPolicy.DEFAULT_LEAD_MINUTES
    private var previousHeadsUp = false
    private var previousLiveEnabled = true

    @Before fun 准备独立验收课表() = runBlocking {
        previousSchedule = db.scheduleDao().getCurrentSchedule()
        previousReminder = settings.isReminderEnabled()
        previousLeadMinutes = settings.getDefaultReminderMinutes()
        previousHeadsUp = settings.isHeadsUpNotificationEnabled()
        previousLiveEnabled = settings.isLiveNotificationEnabled()
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        assertTrue("设备必须允许实时通知以验证实际发送", CourseReminderNotifications.canPromote(context))
        settings.setReminderEnabled(false)
        scheduler.cancelAllReminders()
        settings.setDefaultReminderMinutes(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES)
        settings.setHeadsUpNotificationEnabled(true)
        settings.setLiveNotificationEnabled(true)
        settings.setReminderEnabled(true)
        scheduler.clearDismissedLive()
        clearCourseNotifications()
    }

    @After fun 还原验收环境() = runBlocking {
        shell("cmd statusbar collapse")
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        settings.setReminderEnabled(false)
        scheduler.cancelAllReminders()
        fixture?.let { db.scheduleDao().deleteSchedule(it) }
        fixture = null
        previousSchedule?.let { db.scheduleDao().switchCurrentSchedule(it.id) }
        settings.setHeadsUpNotificationEnabled(previousHeadsUp)
        settings.setLiveNotificationEnabled(previousLiveEnabled)
        settings.setDefaultReminderMinutes(previousLeadMinutes)
        settings.setReminderEnabled(previousReminder)
        clearCourseNotifications()
        scheduler.rescheduleAllReminders()
    }

    @Test fun 实时模式替换普通通知且更新时只保留课程地点和倒计时() = runBlocking {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now().withNano(0)
        val start = now.plusMinutes(3)
        val end = now.plusMinutes(40)
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS ignore")
        assertFalse(CourseReminderNotifications.canPromote(context))
        val course = seedCourse(start, end)
        val startMillis = start.atZone(zone).toInstant().toEpochMilli()
        val endMillis = end.atZone(zone).toInstant().toEpochMilli()

        scheduler.rescheduleAllReminders()
        await("普通提醒先正常发送") { reminderNotifications().size == 1 && liveNotifications().isEmpty() }
        val initialReminder = reminderNotifications().single()
        assertEquals(CourseReminderNotifications.CHANNEL_ID, initialReminder.notification.channelId)
        assertTrue((initialReminder.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals(0, initialReminder.notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNull(initialReminder.notification.fullScreenIntent)

        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        assertTrue(CourseReminderNotifications.canPromote(context))
        scheduler.rescheduleAllReminders()
        await("普通通知被单条实时通知替换") { liveNotifications().size == 1 && reminderNotifications().isEmpty() }
        await("系统实际提升为实时通知") {
            (liveNotifications().singleOrNull()?.notification?.flags?.and(Notification.FLAG_PROMOTED_ONGOING) ?: 0) != 0
        }
        var notification = liveNotifications().single().notification
        assertEquals(course.courseName, notification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains(course.classroom))
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("距上课"))
        assertTrue(notification.hasPromotableCharacteristics())
        assertTrue(notification.extras.getBoolean(CourseReminderNotifications.PROMOTED_EXTRA))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue((notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertNull("实时通知不应设置全屏意图", notification.fullScreenIntent)
        assertEquals(startMillis, notification.`when`)
        assertNull("没有额外大图标", notification.getLargeIcon())
        assertNull("使用标准系统通知布局", notification.contentView)

        val originalKey = liveNotifications().single().key
        db.courseDao().updateCourse(
            course.copy(customStartTime = now.minusMinutes(1).toLocalTime())
        )
        scheduler.rescheduleAllReminders()
        await("更新后倒计时指向下课时间") {
            liveNotifications().singleOrNull()?.notification?.`when` == endMillis &&
                liveNotifications().singleOrNull()?.notification?.extras?.getString(Notification.EXTRA_TEXT)?.contains("上课中") == true
        }
        assertEquals(originalKey, liveNotifications().single().key)
        notification = liveNotifications().single().notification
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("上课中"))
        assertEquals(1, liveNotifications().size)

        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS ignore")
        assertFalse(CourseReminderNotifications.canPromote(context))
        db.courseDao().updateCourse(
            course.copy(customStartTime = start.toLocalTime())
        )
        settings.setHeadsUpNotificationEnabled(true)
        scheduler.cancelAllReminders()
        scheduler.rescheduleAllReminders()
        await("切回普通模式仍可发送") {
            reminderNotifications().singleOrNull()?.notification?.channelId == CourseReminderNotifications.CHANNEL_ID &&
                liveNotifications().isEmpty()
        }
    }

    @Test fun 真实闹钟跨上课和下课边界自动更新同一条通知() = runBlocking {
        val now = LocalDateTime.now().withNano(0)
        val start = now.plusSeconds(12)
        val end = now.plusSeconds(30)
        seedCourse(start, end)
        scheduler.rescheduleAllReminders()
        await("开启后立即显示课前提醒") {
            liveNotifications().singleOrNull()?.notification?.extras?.getString(Notification.EXTRA_TEXT)?.contains("距上课") == true
        }
        val originalKey = liveNotifications().single().key
        assertEquals(
            start.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            runtimeStore.read().armedTriggerAtMillis,
        )
        await("广播接收器在上课边界切换状态", 22_000) {
            liveNotifications().singleOrNull()?.notification?.extras?.getString(Notification.EXTRA_TEXT)?.contains("上课中") == true
        }
        assertEquals(originalKey, liveNotifications().single().key)
        await("下课后自动移除", 25_000) { courseNotifications().isEmpty() }
    }

    @Test fun 总开关控制实时通知且普通横幅设置不改变课次提醒模式() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        val viewModel = showSettings()
        await("课程总开关开启时自动显示正在上的课程") { liveNotifications().size == 1 }
        compose.onNodeWithContentDescription("普通横幅通知").performClick()
        compose.waitUntil(10_000) { !viewModel.headsUpNotificationEnabled.value }
        assertEquals(1, liveNotifications().size)
        compose.onNodeWithContentDescription("普通横幅通知").performClick()
        compose.waitUntil(10_000) { viewModel.headsUpNotificationEnabled.value }
        assertEquals("横幅呈现偏好不应成为第二个实时模式开关", 1, liveNotifications().size)
        compose.onNodeWithContentDescription("课程提醒总开关").performClick()
        await("关闭总开关立即移除实时通知") { !viewModel.reminderEnabled.value && courseNotifications().isEmpty() }
        compose.onNodeWithContentDescription("课程提醒总开关").performClick()
        await("重新开启总开关自动恢复当前课程") { viewModel.reminderEnabled.value && liveNotifications().size == 1 }

        // 验证 Android 16 支持设备上「实时通知」开关可见且可独立切换
        compose.onNodeWithText("实时通知").assertIsDisplayed()
        compose.onNodeWithContentDescription("实时通知").performClick()
        await("关闭实时通知开关后回落至普通通知") {
            !viewModel.liveNotificationEnabled.value && liveNotifications().isEmpty()
        }
        compose.onNodeWithContentDescription("实时通知").performClick()
        await("重新开启实时通知开关后恢复实时通知") {
            viewModel.liveNotificationEnabled.value && liveNotifications().size == 1
        }
        screenshot("live-switch-visible.png")
    }

    @Test fun 仅数字滚动且分钟固定在右侧并可取消或保存两端值() = runBlocking {
        val viewModel = showSettings()
        compose.onNodeWithText("提前提醒时间").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("确定").assertIsDisplayed()
        val unit = compose.onNodeWithText("分钟", useUnmergedTree = true)
        val fixedBounds = unit.assertIsDisplayed().getUnclippedBoundsInRoot()
        fun assertFixedUnit(value: Int) {
            val digits = compose.onNodeWithText(value.toString()).assertIsSelected().getUnclippedBoundsInRoot()
            val text = compose.onNodeWithText(value.toString(), useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue("数字与单位不应重叠", text.right < fixedBounds.left)
            assertTrue("单位应位于选中行", fixedBounds.top >= digits.top && fixedBounds.bottom <= digits.bottom)
            assertEquals(fixedBounds, unit.getUnclippedBoundsInRoot())
        }
        assertFixedUnit(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES)
        compose.onNodeWithContentDescription("减少 1 分钟").assertDoesNotExist()
        compose.onNodeWithContentDescription("增加 1 分钟").assertDoesNotExist()
        screenshot("lead-minutes-wheel.png")
        val wheel = compose.onNodeWithTag("reminder-minutes-wheel")
        wheel.performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onNode(hasText(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES.toString()) and isSelected()).assertDoesNotExist()
        wheel.performScrollToIndex(0)
        assertFixedUnit(5)
        compose.onNodeWithText("取消").performClick()
        assertEquals(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES, settings.getDefaultReminderMinutes())
        compose.onNodeWithText("提前提醒时间").performClick()
        repeat(3) { step ->
            val target = CourseNotificationPolicy.DEFAULT_LEAD_MINUTES + step + 1
            compose.onNodeWithText(target.toString()).performClick()
            assertFixedUnit(target)
        }
        screenshot("lead-minutes-wheel-tapped.png")
        compose.onNodeWithText("确定").performClick()
        compose.waitUntil(10_000) { viewModel.defaultReminderMinutes.value == CourseNotificationPolicy.DEFAULT_LEAD_MINUTES + 3 }
        assertEquals(CourseNotificationPolicy.DEFAULT_LEAD_MINUTES + 3, settings.getDefaultReminderMinutes())
        for ((index, minutes) in listOf(55 to 60, 0 to 5)) {
            compose.onNodeWithText("提前提醒时间").performClick()
            wheel.performScrollToIndex(index)
            assertFixedUnit(minutes)
            screenshot("lead-minutes-wheel-$minutes.png")
            compose.onNodeWithText("确定").performClick()
            compose.waitUntil(10_000) { viewModel.defaultReminderMinutes.value == minutes }
            assertEquals(minutes, settings.getDefaultReminderMinutes())
        }
    }

    @Test fun 通知栏实际显示课程名称地点和剩余时间() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        settings.setHeadsUpNotificationEnabled(false)
        scheduler.rescheduleAllReminders()
        await("当前课程实时通知已发送") { liveNotifications().size == 1 }
        compose.waitForIdle()
        val automation = instrumentation.uiAutomation
        try {
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
            assertTrue("系统必须成功展开通知栏", automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS))
            await("截图前确认系统通知栏展示课程和地点", 10_000) {
                val root = automation.rootInActiveWindow
                if (root?.packageName != "com.android.systemui") return@await false
                val texts = collectNodeTexts(root)
                texts.any { it.contains("高等数学") } &&
                    texts.any { it.contains("教学楼 A101") } &&
                    texts.any { it.contains("上课中") }
            }
            // 通知栏属于 SystemUI；此时不等待 Compose，防止测试框架切回应用窗口。
            saveScreenshot("course-live-notification.png")
        } finally {
            shell("cmd statusbar collapse")
            automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
    }

    @Test fun 缺少专项权限时保留普通通知并在授权返回后自动提升为实时通知() = runBlocking {
        val now = LocalDateTime.now()
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS ignore")
        assertFalse(CourseReminderNotifications.canPromote(context))
        seedCourse(now.plusMinutes(3), now.plusMinutes(40))
        val viewModel = showSettings()
        compose.onNodeWithText("实时通知权限").performScrollTo().assertIsDisplayed()
        await("缺少专项权限时普通提醒承接课程开始提醒") {
            reminderNotifications().size == 1 && liveNotifications().isEmpty()
        }
        screenshot("permission-required.png")
        assertTrue("缺少权限时不能发送实时通知", liveNotifications().isEmpty())
        assertEquals(
            context.packageName,
            CourseReminderNotifications.promotionSettings(context)
                .getStringExtra(android.provider.Settings.EXTRA_APP_PACKAGE)
        )
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        compose.runOnIdle { viewModel.onResume() }
        await("从系统设置返回后立即刷新") { liveNotifications().size == 1 }
    }

    @Test fun 深色大字体下可查看实时通知专项权限() = runBlocking {
        val now = LocalDateTime.now()
        seedCourse(now.minusMinutes(1), now.plusMinutes(40))
        showSettings(darkTheme = true, fontScale = 1.5f)
        await("总开关开启后自动发送实时通知") { liveNotifications().size == 1 }
        compose.onNodeWithText("实时通知横幅权限").performScrollTo().assertIsDisplayed()
        screenshot("permissions-dark-large.png")
    }

    @Test fun 划除实时通知在课程结束前保持抑制且清除抑制后可恢复() = runBlocking {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now().withNano(0)
        val start = now.plusMinutes(2)
        val end = now.plusMinutes(40)
        val course = seedCourse(start, end)
        val scheduleId = requireNotNull(fixture).id
        val endMillis = end.atZone(zone).toInstant().toEpochMilli()
        val startDedupKey = "$scheduleId:${course.id}:1:${CourseReminderKind.START.name}"

        scheduler.rescheduleAllReminders()
        await("当前课次实时通知已显示") { liveNotifications().size == 1 && reminderNotifications().isEmpty() }
        val liveIdentity = requireNotNull(
            CourseReminderNotifications.parseOwnedIdentity(
                liveNotifications().single().tag,
                CourseNotificationSources.LIVE,
            )
        )

        scheduler.dismissLive(
            identity = liveIdentity,
            expiresAtMillis = endMillis,
            dedupKey = startDedupKey,
        )
        await("划除实时通知后立即移除") { courseNotifications().isEmpty() }

        scheduler.rescheduleAllReminders()
        assertTrue("课程结束前重排不应再次弹出已划除的实时通知或重复开始提醒", courseNotifications().isEmpty())

        scheduler.clearDismissedLive()
        scheduler.rescheduleAllReminders()
        await("清除划除抑制并重排后恢复实时通知") { liveNotifications().size == 1 && reminderNotifications().isEmpty() }
        assertEquals(
            liveIdentity,
            CourseReminderNotifications.parseOwnedIdentity(
                liveNotifications().single().tag,
                CourseNotificationSources.LIVE,
            )
        )
    }

    @Test fun 实时通知抑制开始普通提醒但不影响下课下节课和权限降级普通通知() = runBlocking {
        val now = LocalDateTime.now().withNano(0)
        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS ignore")
        assertFalse(CourseReminderNotifications.canPromote(context))
        settings.setHeadsUpNotificationEnabled(false)
        scheduler.cancelAllReminders()

        val upcoming = seedCourse(now.plusMinutes(3), now.plusMinutes(40))
        val firstScheduleId = requireNotNull(fixture).id
        scheduler.rescheduleAllReminders()

        await("缺少实时权限时普通开始通知承接提醒") {
            reminderNotifications().size == 1 && liveNotifications().isEmpty()
        }
        val fallback = reminderNotifications().single()
        assertEquals(
            NotificationIdentity(
                sourceId = CourseNotificationSources.REMINDER,
                eventId = "$firstScheduleId:${upcoming.id}:1:${CourseReminderKind.START.name}",
            ),
            CourseReminderNotifications.parseOwnedIdentity(fallback.tag, CourseNotificationSources.REMINDER),
        )
        assertEquals(CourseReminderNotifications.SILENT_CHANNEL_ID, fallback.notification.channelId)
        assertTrue((fallback.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals(0, fallback.notification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNull(fallback.notification.fullScreenIntent)

        shell("appops set ${context.packageName} POST_PROMOTED_NOTIFICATIONS allow")
        scheduler.rescheduleAllReminders()
        await("恢复实时权限后由实时通知替换开始普通提醒") {
            liveNotifications().size == 1 && reminderNotifications().isEmpty()
        }

        scheduler.cancelAllReminders()
        val seeded = seedCourses(
            anchor = now,
            courses = listOf(
                Course(
                    courseName = "高等数学",
                    classroom = "教学楼 A101",
                    dayOfWeek = now.dayOfWeek.value,
                    startSection = 1,
                    sectionCount = 2,
                    weeks = listOf(1),
                    customStartTime = now.minusMinutes(2).toLocalTime(),
                    customEndTime = now.plusSeconds(35).toLocalTime(),
                ),
                Course(
                    courseName = "大学物理",
                    classroom = "实验楼 B202",
                    dayOfWeek = now.dayOfWeek.value,
                    startSection = 3,
                    sectionCount = 2,
                    weeks = listOf(1),
                    customStartTime = now.plusMinutes(15).toLocalTime(),
                    customEndTime = now.plusMinutes(50).toLocalTime(),
                ),
            ),
        )
        val secondScheduleId = requireNotNull(fixture).id
        val currentCourse = seeded[0]
        val nextCourse = seeded[1]

        scheduler.rescheduleAllReminders()
        await("实时通知活跃时下课与下节课普通通知仍正常发送") {
            liveNotifications().size == 1 && reminderNotifications().size == 2
        }
        assertEquals(
            NotificationIdentity(
                sourceId = CourseNotificationSources.LIVE,
                eventId = "$secondScheduleId:${currentCourse.id}:1:LIVE",
            ),
            CourseReminderNotifications.parseOwnedIdentity(
                liveNotifications().single().tag,
                CourseNotificationSources.LIVE,
            ),
        )
        val remindersByEventId = reminderNotifications().associateBy { sbn ->
            requireNotNull(CourseReminderNotifications.parseOwnedIdentity(sbn.tag, CourseNotificationSources.REMINDER)).eventId
        }
        val endNotification = requireNotNull(
            remindersByEventId["$secondScheduleId:${currentCourse.id}:1:${CourseReminderKind.END.name}"]
        ).notification
        val nextNotification = requireNotNull(
            remindersByEventId["$secondScheduleId:${nextCourse.id}:1:${CourseReminderKind.NEXT.name}"]
        ).notification
        assertEquals("即将下课 · 高等数学", endNotification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("下节课 · 大学物理", nextNotification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(CourseReminderNotifications.SILENT_CHANNEL_ID, endNotification.channelId)
        assertEquals(CourseReminderNotifications.SILENT_CHANNEL_ID, nextNotification.channelId)
        assertTrue((endNotification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertTrue((nextNotification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
        assertEquals(0, endNotification.flags and Notification.FLAG_ONGOING_EVENT)
        assertEquals(0, nextNotification.flags and Notification.FLAG_ONGOING_EVENT)
        assertNull(endNotification.fullScreenIntent)
        assertNull(nextNotification.fullScreenIntent)
    }

    private suspend fun seedCourse(start: LocalDateTime, end: LocalDateTime): Course =
        seedCourses(
            anchor = start,
            courses = listOf(
                Course(
                    courseName = "高等数学",
                    classroom = "教学楼 A101",
                    dayOfWeek = start.dayOfWeek.value,
                    startSection = 1,
                    sectionCount = 2,
                    weeks = listOf(1),
                    customStartTime = start.toLocalTime(),
                    customEndTime = end.toLocalTime(),
                )
            ),
        ).single()

    private suspend fun seedCourses(anchor: LocalDateTime, courses: List<Course>): List<Course> {
        fixture?.let { db.scheduleDao().deleteSchedule(it) }
        val monday = anchor.toLocalDate().minusDays(anchor.dayOfWeek.value - 1L)
        val schedule = Schedule(name = "实时通知验收", startDate = monday, endDate = monday.plusWeeks(2), totalWeeks = 2)
        val id = db.scheduleDao().insertSchedule(schedule)
        fixture = schedule.copy(id = id)
        val attached = courses.map { it.copy(scheduleId = id) }
        val ids = db.courseDao().insertCourses(attached)
        db.scheduleDao().switchCurrentSchedule(id)
        return attached.zip(ids) { course, courseId -> course.copy(id = courseId) }
    }

    private fun showSettings(darkTheme: Boolean = false, fontScale: Float = 1f): ReminderSettingsViewModel {
        lateinit var viewModel: ReminderSettingsViewModel
        compose.runOnIdle {
            viewModel = ReminderSettingsViewModel(
                context,
                settings,
                scheduler,
            )
        }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                CourseScheduleTheme(darkTheme = darkTheme) { ReminderSettingsScreen(rememberNavController(), viewModel) }
            }
        }
        compose.waitUntil(10_000) { viewModel.reminderEnabled.value }
        compose.waitForIdle()
        return viewModel
    }

    private fun isLiveNotification(sbn: StatusBarNotification): Boolean =
        CourseReminderNotifications.parseOwnedIdentity(sbn.tag, CourseNotificationSources.LIVE) != null

    private fun isReminderNotification(sbn: StatusBarNotification): Boolean =
        CourseReminderNotifications.parseOwnedIdentity(sbn.tag, CourseNotificationSources.REMINDER) != null

    private fun liveNotifications() = manager.activeNotifications.filter(::isLiveNotification)
    private fun reminderNotifications() = manager.activeNotifications.filter(::isReminderNotification)
    private fun courseNotifications() = manager.activeNotifications.filter {
        isLiveNotification(it) || isReminderNotification(it)
    }
    private fun clearCourseNotifications() { courseNotifications().forEach { manager.cancel(it.tag, it.id) } }
    private fun collectNodeTexts(root: android.view.accessibility.AccessibilityNodeInfo): List<String> {
        val result = mutableListOf<String>()
        fun visit(node: android.view.accessibility.AccessibilityNodeInfo?) {
            if (node == null) return
            node.text?.toString()?.takeIf(String::isNotBlank)?.let(result::add)
            node.contentDescription?.toString()?.takeIf(String::isNotBlank)?.let(result::add)
            for (i in 0 until node.childCount) visit(node.getChild(i))
        }
        visit(root)
        return result
    }
    private fun await(message: String, timeout: Long = 5_000, predicate: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeout
        while (!predicate() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100)
        assertTrue(message, predicate())
    }
    private fun shell(command: String): String = instrumentation.uiAutomation.executeShellCommand(command).use {
        FileInputStream(it.fileDescriptor).bufferedReader().readText()
    }
    private fun screenshot(name: String) {
        compose.waitForIdle()
        saveScreenshot(name)
    }
    private fun saveScreenshot(name: String) {
        val file = File(context.filesDir, "live-reminder-review/$name").apply { parentFile!!.mkdirs() }
        file.outputStream().use { instrumentation.uiAutomation.takeScreenshot()!!.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
