package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.content.SharedPreferences
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class ShiguangAutoSyncRecoveryTest {
    private val context = mockk<Context>()
    private val storage = mockk<SharedPreferences>()
    private val editor = mockk<SharedPreferences.Editor>()
    private val sessions = mockk<ShiguangSessionStore>()
    private val binding = MutableStateFlow<ShiguangSessionBinding?>(null)
    private val values = mutableMapOf<String, Any>(
        "enabled" to true, "interval_hours" to 12, "notify_changes" to true,
        "requires_user_action" to true, "last_sync_at" to 1234L, "last_status" to "旧设备的状态"
    )

    init {
        every { context.getSharedPreferences("shiguang_auto_sync", Context.MODE_PRIVATE) } returns storage
        every { storage.getBoolean(any(), any()) } answers { values[firstArg()] as? Boolean ?: secondArg() }
        every { storage.getInt(any(), any()) } answers { values[firstArg()] as? Int ?: secondArg() }
        every { storage.getLong(any(), any()) } answers { values[firstArg()] as? Long ?: secondArg() }
        every { storage.getString(any(), any()) } answers { values[firstArg()] as? String ?: secondArg() }
        every { storage.edit() } returns editor
        every { editor.putBoolean(any(), any()) } answers { values[firstArg()] = secondArg(); editor }
        every { editor.putInt(any(), any()) } answers { values[firstArg()] = secondArg(); editor }
        every { editor.putLong(any(), any()) } answers { values[firstArg()] = secondArg(); editor }
        every { editor.putString(any(), any()) } answers { values[firstArg()] = secondArg(); editor }
        every { editor.commit() } returns true
        every { sessions.binding } returns binding
        coEvery { sessions.load() } answers { binding.value }
    }

    @Test
    fun `无绑定的历史开启状态一次写入后持续关闭并保留间隔与通知`() = runTest {
        val preferences = ShiguangAutoSyncPreferences(context)
        assertTrue(preferences.disableIfStillUnbound(sessions))
        val repaired = preferences.settings.value
        assertFalse(repaired.enabled)
        assertFalse(repaired.requiresUserAction)
        assertEquals(0L, repaired.lastSyncAt)
        assertTrue(repaired.lastStatus.contains("已关闭自动同步"))
        assertEquals(12, repaired.intervalHours)
        assertTrue(repaired.notifyChanges)
        val restarted = ShiguangAutoSyncPreferences(context)
        assertEquals(repaired, restarted.current())
        assertFalse(restarted.disableIfStillUnbound(sessions))
        verify(exactly = 1) { editor.commit() }
        coVerify(exactly = 1) { sessions.load() }
    }

    @Test
    fun `复查已绑定或复查返回后刚完成绑定都保留有效用户设置`() = runTest {
        val preferences = ShiguangAutoSyncPreferences(context)
        val before = preferences.current()
        binding.value = mockk<ShiguangSessionBinding>()
        assertFalse(preferences.disableIfStillUnbound(sessions))
        coEvery { sessions.load() } returns null
        assertFalse(preferences.disableIfStillUnbound(sessions))
        assertEquals(before, preferences.current())
        verify(exactly = 0) { storage.edit() }
    }

    @Test
    fun `复查期间用户主动关闭时不覆盖状态`() = runTest {
        val preferences = ShiguangAutoSyncPreferences(context)
        val before = preferences.current()
        coEvery { sessions.load() } coAnswers {
            preferences.setEnabled(false)
            null
        }
        assertFalse(preferences.disableIfStillUnbound(sessions))
        assertEquals(before.copy(enabled = false), preferences.current())
        verify(exactly = 1) { editor.commit() }
    }

    @Test
    fun `复查失败向上传递且不把空的缓存状态当成解绑`() = runTest {
        val preferences = ShiguangAutoSyncPreferences(context)
        val before = preferences.current()
        coEvery { sessions.load() } throws IOException("绑定暂时不可读")
        val error = runCatching { preferences.disableIfStillUnbound(sessions) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(before, preferences.current())
        verify(exactly = 0) { storage.edit() }
    }

    @Test
    fun `写入失败时不向界面发布虚假的关闭状态`() = runTest {
        val preferences = ShiguangAutoSyncPreferences(context)
        val before = preferences.current()
        every { editor.commit() } returns false
        val error = runCatching { preferences.disableIfStillUnbound(sessions) }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals(before, preferences.settings.value)
    }

    @Test
    fun `新用户默认每天同步并兼容历史间隔和新增多天间隔`() = runTest {
        values.clear()
        val preferences = ShiguangAutoSyncPreferences(context)
        assertEquals(24, preferences.current().intervalHours)

        preferences.setIntervalHours(48)
        assertEquals(48, preferences.current().intervalHours)
        preferences.setIntervalHours(72)
        assertEquals(72, preferences.current().intervalHours)
        preferences.setIntervalHours(1)
        assertEquals(1, preferences.current().intervalHours)
    }

    @Test
    fun `冷启动自动同步遵守开关暂停态及15分钟防抖冷却`() = runTest {
        values.clear()
        values["enabled"] = true
        values["requires_user_action"] = false
        values["last_sync_at"] = 0L
        val preferences = ShiguangAutoSyncPreferences(context)
        val t0 = 1_700_000_000_000L

        assertTrue("首次冷启动应允许同步", preferences.recordStartupAttempt(t0))
        assertEquals(t0, preferences.current().lastAttemptAt)
        assertFalse("15 分钟冷却期内不得重复触发", preferences.recordStartupAttempt(t0 + 14 * 60 * 1000L))
        assertTrue("超过 15 分钟冷却期后允许再次触发", preferences.recordStartupAttempt(t0 + 15 * 60 * 1000L))

        val t1 = t0 + 15 * 60 * 1000L
        preferences.recordSync("课表已是最新", at = t1 + 60_000L, requiresUserAction = false)
        assertFalse("刚同步完成后 15 分钟内不得再触发冷启动同步", preferences.current().shouldTriggerStartupSync(t1 + 10 * 60 * 1000L))
        assertTrue("同步完成满 15 分钟后再次冷启动应触发", preferences.current().shouldTriggerStartupSync(t1 + 16 * 60 * 1000L))

        preferences.setRequiresUserAction(true)
        assertFalse("等待人工登录时不得触发冷启动同步", preferences.current().shouldTriggerStartupSync(t1 + 60 * 60 * 1000L))

        preferences.setRequiresUserAction(false)
        preferences.setEnabled(false)
        assertFalse("关闭自动同步时不得触发冷启动同步", preferences.current().shouldTriggerStartupSync(t1 + 60 * 60 * 1000L))
    }
}
