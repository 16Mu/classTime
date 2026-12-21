package com.wind.ggbond.classtime.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.wind.ggbond.classtime.domain.notification.CourseNotificationSources
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.domain.notification.NotificationLifecycle
import com.wind.ggbond.classtime.receiver.BootReceiver
import io.mockk.Called
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderReliabilityPolicyTest {
    @Test
    fun `BootReceiver 只接受 Manifest 声明的合法重排事件`() {
        val declaredActions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )

        declaredActions.forEach { assertTrue("应接受 $it", BootReceiver.handlesAction(it)) }
        assertFalse(BootReceiver.handlesAction(null))
        assertFalse(BootReceiver.handlesAction(""))
        assertFalse(BootReceiver.handlesAction(Intent.ACTION_PACKAGE_REPLACED))
        assertFalse(BootReceiver.handlesAction("com.example.UNRELATED"))
    }

    @Test
    fun `无精确闹钟权限时使用允许待机的非精确闹钟`() {
        val calls = mutableListOf<String>()

        ReminderAlarmSchedulingPolicy.schedule(
            canScheduleExact = { calls += "permission"; false },
            exact = { calls += "exact" },
            inexactAllowWhileIdle = { calls += "idle" },
            inexact = { calls += "fallback" }
        )

        assertEquals(listOf("permission", "idle"), calls)
    }

    @Test
    fun `精确闹钟成功时不重复安排回退闹钟`() {
        val calls = mutableListOf<String>()

        ReminderAlarmSchedulingPolicy.schedule(
            canScheduleExact = { calls += "permission"; true },
            exact = { calls += "exact" },
            inexactAllowWhileIdle = { calls += "idle" },
            inexact = { calls += "fallback" }
        )

        assertEquals(listOf("permission", "exact"), calls)
    }

    @Test
    fun `检查许可或设精确闹钟被系统拒绝时回退`() {
        val permissionCalls = mutableListOf<String>()
        ReminderAlarmSchedulingPolicy.schedule(
            canScheduleExact = { throw SecurityException("permission changed") },
            exact = { permissionCalls += "exact" },
            inexactAllowWhileIdle = { permissionCalls += "idle" },
            inexact = { permissionCalls += "fallback" }
        )
        assertEquals(listOf("idle"), permissionCalls)

        val schedulingCalls = mutableListOf<String>()
        ReminderAlarmSchedulingPolicy.schedule(
            canScheduleExact = { true },
            exact = { schedulingCalls += "exact"; throw SecurityException("permission revoked") },
            inexactAllowWhileIdle = { schedulingCalls += "idle" },
            inexact = { schedulingCalls += "fallback" }
        )
        assertEquals(listOf("exact", "idle"), schedulingCalls)
    }

    @Test
    fun `系统拒绝允许待机回退时仍尝试普通非精确闹钟`() {
        val calls = mutableListOf<String>()

        ReminderAlarmSchedulingPolicy.schedule(
            canScheduleExact = { false },
            exact = { calls += "exact" },
            inexactAllowWhileIdle = { calls += "idle"; throw SecurityException("denied") },
            inexact = { calls += "fallback" }
        )

        assertEquals(listOf("idle", "fallback"), calls)
    }

    @Test
    fun `Android 12 之前无需精确闹钟特殊许可`() {
        val alarmManager = mockk<AlarmManager>()

        assertTrue(ReminderAlarmSchedulingPolicy.canScheduleExact(alarmManager, sdkInt = 30))
        verify { alarmManager wasNot Called }
    }

    @Test
    fun `普通和弹窗通知渠道使用当前规则且不覆盖已有渠道`() {
        val headsUp = reminderChannelSpec(headsUp = true, alreadyExists = false)!!
        assertEquals("course_reminder", headsUp.id)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, headsUp.importance)

        val quiet = reminderChannelSpec(headsUp = false, alreadyExists = false)!!
        assertEquals("course_reminder_quiet", quiet.id)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, quiet.importance)
        assertEquals(null, reminderChannelSpec(headsUp = true, alreadyExists = true))
        assertEquals(null, reminderChannelSpec(headsUp = false, alreadyExists = true))
    }

    @Test
    fun `notificationTag 与 parseOwnedIdentity 严格校验来源所有权且保留带冒号的 eventId`() {
        val reminderIdentity = NotificationIdentity(
            sourceId = CourseNotificationSources.REMINDER,
            eventId = "1:42:3:START",
        )
        val tag = CourseReminderNotifications.notificationTag(reminderIdentity)
        assertEquals("v1:course.reminder:1:42:3:START", tag)

        // Exact source match preserves full eventId with colons
        assertEquals(
            reminderIdentity,
            CourseReminderNotifications.parseOwnedIdentity(tag, CourseNotificationSources.REMINDER),
        )

        // Different source or broad prefix must NEVER match
        assertNull(CourseReminderNotifications.parseOwnedIdentity(tag, CourseNotificationSources.LIVE))
        assertNull(CourseReminderNotifications.parseOwnedIdentity(tag, "course"))
        assertNull(CourseReminderNotifications.parseOwnedIdentity("v1:course.reminder.extra:1:42:3:START", CourseNotificationSources.REMINDER))

        // Invalid or malformed tags and sourceIds are rejected
        assertNull(CourseReminderNotifications.parseOwnedIdentity(null, CourseNotificationSources.REMINDER))
        assertNull(CourseReminderNotifications.parseOwnedIdentity("", CourseNotificationSources.REMINDER))
        assertNull(CourseReminderNotifications.parseOwnedIdentity("legacy:course.reminder:1", CourseNotificationSources.REMINDER))
        assertNull(CourseReminderNotifications.parseOwnedIdentity("v1:course.reminder:", CourseNotificationSources.REMINDER))
        assertNull(CourseReminderNotifications.parseOwnedIdentity(tag, ""))
        assertNull(CourseReminderNotifications.parseOwnedIdentity(tag, "bad:source"))
    }

    @Test
    fun `notificationIdFor 与 stableRequestCode 区分普通通知与实时通知且生成稳定非负码`() {
        assertEquals(
            CourseReminderNotifications.ONE_SHOT_NOTIFICATION_ID,
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONE_SHOT),
        )
        assertEquals(
            CourseReminderNotifications.LIVE_NOTIFICATION_ID,
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONGOING_LIVE),
        )
        assertNotEquals(
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONE_SHOT),
            CourseReminderNotifications.notificationIdFor(NotificationLifecycle.ONGOING_LIVE),
        )

        val code1 = CourseReminderNotifications.stableRequestCode("content", CourseNotificationSources.REMINDER, "1:10:1:START")
        val code2 = CourseReminderNotifications.stableRequestCode("content", CourseNotificationSources.REMINDER, "1:10:1:START")
        val dismissCode = CourseReminderNotifications.stableRequestCode("dismiss", CourseNotificationSources.LIVE, "1:10:1:LIVE")
        assertEquals(code1, code2)
        assertTrue(code1 >= 0)
        assertTrue(dismissCode >= 0)
        assertNotEquals(code1, dismissCode)
    }
}
