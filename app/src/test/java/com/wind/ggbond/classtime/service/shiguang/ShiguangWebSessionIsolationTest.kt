package com.wind.ggbond.classtime.service.shiguang

import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiguangWebSessionIsolationTest {
    @Test
    fun `相同学校与适配器生成确定且安全的Profile名称且不同学校或适配器互相隔离`() {
        val schoolAUndergrad = ShiguangWebSessionIsolation.profileName("CQEPC", "CQEPC_UG")
        val schoolAUndergradAgain = ShiguangWebSessionIsolation.profileName(" CQEPC ", "CQEPC_UG ")
        val schoolAGrad = ShiguangWebSessionIsolation.profileName("CQEPC", "CQEPC_PG")
        val schoolB = ShiguangWebSessionIsolation.profileName("BJTU", "CQEPC_UG")

        assertEquals(schoolAUndergrad, schoolAUndergradAgain)
        assertTrue(schoolAUndergrad.matches(Regex("^shiguang_[0-9a-f]{16}$")))
        assertNotEquals("同校不同适配器必须隔离", schoolAUndergrad, schoolAGrad)
        assertNotEquals("不同学校必须隔离", schoolAUndergrad, schoolB)
    }

    @Test
    fun `不支持MultiProfile时的回退跟踪器仅在首次或切换学校适配器时要求清空会话`() {
        val store = mutableMapOf<String, String>()
        val editor = mockk<SharedPreferences.Editor>()
        val prefs = mockk<SharedPreferences>()
        every { prefs.getString(any(), any()) } answers { store[firstArg()] ?: secondArg() }
        every { prefs.edit() } returns editor
        every { editor.putString(any(), any()) } answers {
            val value = secondArg<String?>()
            if (value == null) store.remove(firstArg()) else store[firstArg()] = value
            editor
        }
        every { editor.remove(any()) } answers { store.remove(firstArg()); editor }
        every { editor.apply() } returns Unit

        val tracker = ShiguangWebSessionIsolation.FallbackIsolationTracker(prefs)
        val keyA = ShiguangWebSessionIsolation.sessionKey("SCHOOL_A", "ADAPTER_1")
        val keyA2 = ShiguangWebSessionIsolation.sessionKey("SCHOOL_A", "ADAPTER_2")
        val keyB = ShiguangWebSessionIsolation.sessionKey("SCHOOL_B", "ADAPTER_1")

        assertNull(tracker.activeKey())
        assertTrue("首次加载需要清空可能残留的历史全局 Cookie", tracker.needsReset(keyA))

        tracker.markActive(keyA)
        assertTrue(tracker.isActive(keyA))
        assertFalse("同一学校同一适配器重复打开应保留会话", tracker.needsReset(keyA))
        assertTrue("同校切换不同适配器必须触发清理", tracker.needsReset(keyA2))
        assertTrue("切换到其他学校必须触发清理", tracker.needsReset(keyB))

        tracker.markActive(keyB)
        assertTrue(tracker.isActive(keyB))
        assertFalse(tracker.needsReset(keyB))
        assertTrue("切回学校 A 也必须先清理 B 的全局 Cookie", tracker.needsReset(keyA))

        tracker.clear()
        assertNull(tracker.activeKey())
        assertTrue("清除记录后下次打开需要重新清理", tracker.needsReset(keyB))
    }
}
