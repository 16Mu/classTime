package com.wind.ggbond.classtime.service

import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.ui.screen.reminder.ReminderDebugTools
import org.junit.Assert.assertFalse
import org.junit.Test

class ReleaseReminderTestExclusionTest {
    @Test
    fun `release构建不启用提醒测试UI与测试广播入口`() {
        assertFalse(ReminderDebugTools.isEnabled)
        assertFalse(ReminderTestBridge.isTestAction(BuildConfig.APPLICATION_ID + ".REMINDER_TEST"))
    }
}
