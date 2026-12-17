package com.wind.ggbond.classtime.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class ThemePreferencesTest {
    @Test fun `默认跟随系统且不受时间区间影响`() {
        val preferences = ThemePreferences()
        listOf(LocalTime.MIDNIGHT, LocalTime.NOON).forEach { now ->
            assertFalse(preferences.isDark(false, now))
            assertTrue(preferences.isDark(true, now))
        }
    }

    @Test fun `手动选择优先于设备主题和时间`() {
        listOf(false, true).forEach { dark ->
            val preferences = ThemePreferences(ThemeMode.MANUAL, manualDark = dark)
            listOf(false, true).forEach { system ->
                listOf(LocalTime.MIDNIGHT, LocalTime.NOON).forEach { now ->
                    assertEquals(dark, preferences.isDark(system, now))
                }
            }
        }
    }

    @Test fun `跨午夜时段包含开始且不包含结束`() {
        val preferences = ThemePreferences(mode = ThemeMode.SCHEDULED)
        listOf("22:00", "23:59:59", "00:00", "06:59:59").forEach {
            assertTrue(it, preferences.isDark(false, LocalTime.parse(it)))
        }
        listOf("07:00", "12:00", "21:59:59").forEach {
            assertFalse(it, preferences.isDark(true, LocalTime.parse(it)))
        }
    }

    @Test fun `同日时段及午夜结束支持精确分钟边界`() {
        val daytime = ThemePreferences(mode = ThemeMode.SCHEDULED, darkStart = LocalTime.of(9, 15), darkEnd = LocalTime.of(18, 30))
        assertFalse(daytime.isDark(true, LocalTime.of(9, 14, 59)))
        assertTrue(daytime.isDark(false, LocalTime.of(9, 15)))
        assertTrue(daytime.isDark(false, LocalTime.of(18, 29, 59)))
        assertFalse(daytime.isDark(true, LocalTime.of(18, 30)))
        val midnight = daytime.copy(darkEnd = LocalTime.MIDNIGHT)
        assertTrue(midnight.isDark(false, LocalTime.MAX))
        assertFalse(midnight.isDark(true, LocalTime.MIDNIGHT))
    }

    @Test fun `切换模式保留手动选择及自定义时段`() {
        val manual = ThemePreferences(ThemeMode.MANUAL, true, LocalTime.of(20, 30), LocalTime.of(6, 45))
        assertEquals(manual, manual.copy(mode = ThemeMode.SYSTEM).copy(mode = ThemeMode.SCHEDULED).copy(mode = ThemeMode.MANUAL))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `相同起止时间不可保存`() {
        ThemePreferences(darkStart = LocalTime.NOON, darkEnd = LocalTime.NOON)
    }

    @Test fun `蒙版精确尊重用户透明度且默认浅色更通透`() {
        assertEquals(0.60f, wallpaperScrim(Color.White, false).alpha, 0.005f)
        assertEquals(0.75f, wallpaperScrim(Color.Black, true).alpha, 0.005f)
        listOf(false, true).forEach { dark ->
            assertEquals(0f, wallpaperScrim(Color.Gray, dark, 1f).alpha, 0.005f)
            assertEquals(1f, wallpaperScrim(Color.Gray, dark, 0f).alpha, 0.005f)
            assertEquals(0.3f, wallpaperScrim(Color.Gray, dark, 0.7f).alpha, 0.005f)
        }
    }
}
