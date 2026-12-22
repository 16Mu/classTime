package com.wind.ggbond.classtime.ui.theme

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.local.entity.Course
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WallpaperStateTest {
    @get:Rule val directory = TemporaryFolder()
    private lateinit var scope: CoroutineScope
    private lateinit var themes: BackgroundThemeManager
    private val context = mockk<Context>(relaxed = true)
    private val course = Course(scheduleId = 7, courseName = "算法", dayOfWeek = 1, startSection = 1, importedColor = "#808080")
    private val first = BackgroundScheme(id = "first", uri = "file:///first.png", seedColor = 0xFF009688.toInt())
    private val second = BackgroundScheme(id = "second", uri = "file:///second.png", seedColor = 0xFF9C27B0.toInt(), courseColors = mapOf("7:算法" to "#EFAD88"))

    @Before fun setup() {
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { directory.root.resolve("wallpaper.preferences_pb") })
        mockkObject(DataStoreManager)
        mockkObject(com.wind.ggbond.classtime.widget.WidgetRefreshHelper)
        every { com.wind.ggbond.classtime.widget.WidgetRefreshHelper.notifyDataChanged(any()) } returns Unit
        every { DataStoreManager.getSettingsDataStore(context) } returns store
        themes = BackgroundThemeManager(context)
    }
    @After fun cleanup() { scope.cancel(); unmockkObject(DataStoreManager); unmockkObject(com.wind.ggbond.classtime.widget.WidgetRefreshHelper) }

    @Test fun `透明度预览不写入直到松手保存且按壁纸分别保留`() = runTest {
        themes.addWallpaper(first)
        themes.previewTransparency(first.id, false, 0.8f)
        assertEquals(0.8f, themes.wallpapers.first().active!!.lightScrimTransparency)
        assertEquals(0.4f, BackgroundThemeManager(context).wallpapers.first().active!!.lightScrimTransparency)
        themes.savePreview()
        assertEquals(0.8f, BackgroundThemeManager(context).wallpapers.first().active!!.lightScrimTransparency)
        themes.addWallpaper(second)
        assertEquals(0.4f, themes.wallpapers.first().active!!.lightScrimTransparency)
        themes.selectWallpaper(first.id)
        assertEquals(0.8f, themes.wallpapers.first().active!!.lightScrimTransparency)
    }

    @Test fun `模糊度按壁纸预览和保存且不改变可见度`() = runTest {
        themes.addWallpaper(first)
        themes.previewBlur(first.id, 126)
        assertEquals(100, themes.wallpapers.first().active!!.blurRadius)
        assertEquals(0, BackgroundThemeManager(context).wallpapers.first().active!!.blurRadius)
        themes.previewBlur(first.id, 64)
        themes.savePreview()
        themes.addWallpaper(second)
        assertEquals(0, themes.wallpapers.first().active!!.blurRadius)
        themes.selectWallpaper(first.id)
        assertEquals(first.copy(blurRadius = 64), BackgroundThemeManager(context).wallpapers.first().active)
        themes.previewBlur(first.id, 0)
        themes.savePreview()
        assertEquals(first, BackgroundThemeManager(context).wallpapers.first().active)
    }

    @Test fun `旧模糊度只迁移到原始选中项且每张图片的独立值优先`() {
        val json = """[{"type":"video","uri":"old"},{"uri":"a"},{"uri":"b","blurRadius":23}]"""
        val state = WallpaperLibrary.read(json, null, 1, true, legacyBlur = 75)
        assertEquals(listOf(75, 23), state.images.map { it.blurRadius })
        assertEquals(23, WallpaperLibrary.read(json, null, 2, true, legacyBlur = 75).active!!.blurRadius)
        assertEquals(state, WallpaperLibrary.read(BackgroundScheme.toJsonArray(state.images), "a", 0, true))
    }

    @Test fun `壁纸切换的主题与课程覆盖来自同一快照`() = runTest {
        themes.addWallpaper(first)
        themes.addWallpaper(second)
        themes.selectWallpaper(first.id)
        val a = themes.wallpapers.first()
        assertEquals(first.seedColor, a.seedColor)
        assertTrue(a.courseTheme(7).manualColors.isEmpty())
        val firstPalette = WallpaperCoursePalette.colors(listOf(course), a.courseTheme(7))
        themes.selectWallpaper(second.id)
        val b = themes.wallpapers.first()
        assertEquals(second.seedColor, b.seedColor)
        assertEquals("#EFAD88", b.courseTheme(7).manualColors["算法"])
        assertNotEquals(firstPalette, WallpaperCoursePalette.colors(listOf(course), b.courseTheme(7)))
        val recreated = BackgroundThemeManager(context).wallpapers.first()
        assertEquals(b, recreated)
    }

    @Test fun `作用范围与课程配色按壁纸保存`() = runTest {
        themes.addWallpaper(first)
        themes.setManualCourseColors(7, mapOf("算法" to "#99E8D2"))
        themes.updateWallpaper(first.id) { it.copy(timetableOnly = true) }
        themes.addWallpaper(second)
        themes.selectWallpaper(first.id)
        val state = themes.wallpapers.first()
        assertTrue(state.active!!.timetableOnly)
        assertEquals("#99E8D2", state.courseTheme(7).manualColors["算法"])
        assertTrue(state.courseTheme(8).manualColors.isEmpty())
    }

    @Test fun `关闭壁纸恢复默认颜色且重新开启恢复原选择`() = runTest {
        themes.setManualCourseColors(7, mapOf("算法" to "#BBCCDD"))
        themes.addWallpaper(second)
        themes.setWallpaperEnabled(false)
        val disabled = themes.wallpapers.first()
        assertNull(disabled.active)
        assertEquals(second.id, disabled.selectedId)
        assertEquals(BackgroundScheme.DEFAULT_SEED_COLOR, disabled.seedColor)
        assertEquals("#BBCCDD", disabled.courseTheme(7).manualColors["算法"])
        themes.setWallpaperEnabled(true)
        assertEquals("#EFAD88", themes.observeCourseTheme(7).first().manualColors["算法"])
    }

    @Test fun `删除前序壁纸不改变选中项且删除最后一张恢复默认`() = runTest {
        themes.addWallpaper(first); themes.addWallpaper(second)
        themes.removeWallpaper(first.id)
        assertEquals(second.id, themes.wallpapers.first().selectedId)
        themes.removeWallpaper(second.id)
        assertNull(themes.wallpapers.first().active)
        assertFalse(themes.wallpapers.first().enabled)
    }

    @Test fun `旧格式按过滤前下标迁移选择且保留手动颜色`() {
        val raw = """[{"id":"retired","uri":"file:///old.bin","type":"retired"},
            {"id":"image","uri":"file:///image.png","type":"image","seedColor":1234,"courseColors":{"7:算法":"#123456"}}]"""
        val state = WallpaperLibrary.read(raw, null, 1, true)
        assertEquals("image", state.selectedId)
        assertEquals(1234, state.seedColor)
        assertEquals("#123456", state.courseTheme(7).manualColors["算法"])
        assertEquals(state, WallpaperLibrary.read(BackgroundScheme.toJsonArray(state.images), state.selectedId, 0, true))
        assertFalse(WallpaperLibrary.read(raw, null, 0, true).enabled)
    }

    @Test fun `换色立即重新派生并保留课程手动覆盖`() = runTest {
        themes.addWallpaper(first)
        val courses = listOf(course, course.copy(courseName = "英语"))
        themes.setManualCourseColors(7, mapOf("英语" to "#AA7733"))
        val before = WallpaperCoursePalette.colors(courses, themes.observeCourseTheme(7).first())
        themes.updateWallpaper(first.id) { it.copy(seedColor = second.seedColor) }
        val after = WallpaperCoursePalette.colors(courses, themes.observeCourseTheme(7).first())
        assertNotEquals(before["算法"], after["算法"])
        assertEquals(before["英语"], after["英语"])
        assertEquals(after, WallpaperCoursePalette.colors(courses.reversed(), themes.observeCourseTheme(7).first()))
    }

    @Test fun `连续更新以最终保存内容为准且不会覆盖其他壁纸`() = runTest {
        themes.addWallpaper(first); themes.addWallpaper(second)
        themes.updateWallpaper(first.id) { it.copy(seedColor = 0xFF123456.toInt()) }
        themes.updateWallpaper(second.id) { it.copy(timetableOnly = true) }
        val state = themes.wallpapers.first()
        assertEquals(second.seedColor, state.seedColor)
        assertEquals(0xFF123456.toInt(), state.images.first().seedColor)
        assertTrue(state.active!!.timetableOnly)
    }

    @Test fun `存储满时失败不会改变当前壁纸`() = runTest {
        repeat(10) { assertTrue(themes.addWallpaper(first.copy(id = "id$it", uri = "file:///$it.png"))) }
        val before = themes.wallpapers.first()
        assertFalse(themes.addWallpaper(second))
        assertEquals(before, themes.wallpapers.first())
    }
}
