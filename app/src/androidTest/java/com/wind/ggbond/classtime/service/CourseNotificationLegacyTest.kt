package com.wind.ggbond.classtime.service

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Reminder
import com.wind.ggbond.classtime.domain.usecase.CourseReminderTimeline.Kind
import java.io.FileInputStream
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@SdkSuppress(maxSdkVersion = 35)
class CourseNotificationLegacyTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)
    private val course = Course(id = 999_903, courseName = "高等数学", classroom = "A101", dayOfWeek = 1,
        startSection = 1, sectionCount = 2, weeks = listOf(1))
    private val row = Reminder(courseId = course.id, weekNumber = 1, dayOfWeek = 1,
        triggerTime = 1, workRequestId = "legacy-review")
    private val tag = "course:${course.id}:${row.workRequestId}"
    private var previousLive = false

    @Before fun 保存模式() {
        previousLive = CourseReminderNotifications.prefersLive(context)
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").use {
                FileInputStream(it.fileDescriptor).bufferedReader().readText()
            }
        }
        manager.cancel(tag, 1)
    }

    @After fun 还原模式() {
        manager.cancel(tag, 1)
        CourseReminderNotifications.changeLive(context, previousLive)
    }

    @Test fun 旧系统即使存有实时偏好仍按原有横幅和静默模式发送() {
        CourseReminderNotifications.changeLive(context, true)
        assertFalse(CourseReminderNotifications.usesLive(context))
        assertFalse(CourseReminderNotifications.canPromote(context))
        CourseReminderNotifications.post(context, course, row, Kind.START, true)
        awaitChannel("course_reminder")
        var notification = manager.activeNotifications.single { it.tag == tag }.notification
        assertEquals("高等数学", notification.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(notification.extras.getString(Notification.EXTRA_TEXT)!!.contains("A101"))
        assertEquals(0, notification.flags and Notification.FLAG_ONGOING_EVENT)
        CourseReminderNotifications.post(context, course, row, Kind.END, false)
        awaitChannel("course_reminder_quiet")
        notification = manager.activeNotifications.single { it.tag == tag }.notification
        assertEquals("即将下课 · 高等数学", notification.extras.getString(Notification.EXTRA_TITLE))
    }

    private fun awaitChannel(channel: String) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (manager.activeNotifications.singleOrNull { it.tag == tag }?.notification?.channelId == channel) return
            SystemClock.sleep(100)
        }
        fail("普通课程通知未出现在预期渠道：$channel")
    }
}
