package com.wind.ggbond.classtime.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.repository.AppearanceRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalTime

class AppAppearanceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val store get() = DataStoreManager.getSettingsDataStore(context)
    private val repository get() = AppearanceRepository(context)
    private lateinit var before: Preferences
    private var systemMode = UiModeManager.MODE_NIGHT_NO
    private var wallpaper: File? = null

    @Before fun 准备独立外观状态() = runBlocking<Unit> {
        before = store.data.first()
        systemMode = (context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).nightMode
        store.edit {
            it[Keys.DISCLAIMER_ACCEPTED_KEY] = true
            it[Keys.ONBOARDING_COMPLETED_KEY] = true
            it[Keys.THEME_MODE_KEY] = ThemeMode.MANUAL.name
            it[Keys.MANUAL_DARK_THEME_KEY] = false
            it[Keys.USE_DYNAMIC_THEME_KEY] = false
            it.remove(Keys.DARK_THEME_START_KEY)
            it.remove(Keys.DARK_THEME_END_KEY)
        }
        compose.runOnUiThread {
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.wind.ggbond.classtime.ui.viewmodel.MainViewModel::class.java]
                .markOnboardingComplete()
        }
        compose.activityRule.scenario.recreate()
        awaitText("我的")
        compose.onNodeWithText("我的").performClick()
        compose.onNodeWithText("背景与主题").performClick()
        awaitText("跟随系统")
        compose.waitForIdle()
        awaitDark(false)
    }

    @After fun 恢复原设置() = runBlocking<Unit> {
        shell("cmd uimode night ${when (systemMode) {
            UiModeManager.MODE_NIGHT_YES -> "yes"
            UiModeManager.MODE_NIGHT_NO -> "no"
            UiModeManager.MODE_NIGHT_CUSTOM -> "custom"
            else -> "auto"
        }}")
        val owned = setOf(Keys.DISCLAIMER_ACCEPTED_KEY.name, Keys.ONBOARDING_COMPLETED_KEY.name,
            Keys.THEME_MODE_KEY.name, Keys.MANUAL_DARK_THEME_KEY.name, Keys.DARK_THEME_START_KEY.name,
            Keys.DARK_THEME_END_KEY.name, Keys.USE_DYNAMIC_THEME_KEY.name, Keys.BACKGROUNDS_JSON_KEY.name,
            Keys.ACTIVE_BACKGROUND_INDEX_KEY.name, "active_background_id")
        store.edit { prefs ->
            prefs.asMap().keys.filter { it.name in owned }.forEach { prefs.remove(it) }
            before.asMap().filterKeys { it.name in owned }.forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                prefs[key as Preferences.Key<Any>] = value
            }
        }
        wallpaper?.delete()
    }

    @Test fun 手动与系统切换并在重建后保留() = runBlocking<Unit> {
        compose.onNodeWithText("浅色").assertIsSelected()
        save("manual-light.png")
        compose.onNodeWithText("深色").performClick()
        awaitDark(true)
        awaitPreferences { it.mode == ThemeMode.MANUAL && it.manualDark }
        save("manual-dark.png")
        compose.activityRule.scenario.recreate()
        awaitText("深色")
        compose.onNodeWithText("深色").assertIsSelected()
        awaitDark(true)

        shell("cmd uimode night no")
        awaitText("跟随系统")
        awaitDark(true)
        compose.onNodeWithText("跟随系统").performClick()
        awaitPreferences { it.mode == ThemeMode.SYSTEM }
        awaitDark(false)
        shell("cmd uimode night yes")
        awaitDark(true)
        shell("cmd uimode night no")
        awaitDark(false)
        compose.onNodeWithText("深色").performClick()
        awaitDark(true)
        compose.onNodeWithText("深色").assertIsSelected()
    }

    @Test fun 自定义时段保存取消校验及前台恢复() = runBlocking<Unit> {
        compose.onNodeWithText("定时").performClick()
        awaitText("深色时段")
        compose.onNodeWithText("22:00 – 次日 07:00").assertIsDisplayed()
        compose.onNodeWithTag("dark-period").performClick()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("0700")
        compose.onNodeWithText("开始和结束时间不能相同").assertIsDisplayed()
        compose.onNodeWithText("保存").assertIsNotEnabled()
        fields[0].performTextReplacement("2030")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        save("time-input.png")
        compose.onNodeWithText("保存").performClick()
        awaitPreferences { it.darkStart == LocalTime.of(20, 30) }
        compose.onNodeWithTag("dark-period").performClick()
        compose.onAllNodes(hasSetTextAction())[1].performTextReplacement("0800")
        compose.onNodeWithText("取消").performClick()
        assertEquals(LocalTime.of(7, 0), repository.preferences.first().darkEnd)
        compose.activityRule.scenario.recreate()
        awaitText("20:30 – 次日 07:00")
        compose.onNodeWithText("20:30 – 次日 07:00").assertIsDisplayed()
        save("scheduled.png")

        val now = LocalTime.now().withSecond(0).withNano(0)
        repository.setDarkPeriod(now.minusMinutes(1), now.plusMinutes(2))
        awaitDark(true)
        // 后台不保留计时监听；返回时立即按最新设置与设备时间计算。
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        repository.setDarkPeriod(now.plusMinutes(2), now.plusMinutes(3))
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        awaitDark(false)
    }

    @Test fun 壁纸不再强制深色且两种范围都遵守用户设置() = runBlocking<Unit> {
        val file = File(context.cacheDir, "appearance-check.png").also { wallpaper = it }
        val bitmap = Bitmap.createBitmap(400, 700, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 400f, 700f,
                android.graphics.Color.WHITE, android.graphics.Color.BLACK, android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 400f, 700f, paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val scheme = BackgroundScheme(uri = Uri.fromFile(file).toString(), seedColor = 0xFF228FC0.toInt(), name = "明暗验收壁纸")
        val themes = compose.activity.backgroundThemeManager
        assertTrue(themes.addWallpaper(scheme))
        compose.waitUntil(5000) { compose.onAllNodesWithTag("bg-tab-wallpaper").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("bg-tab-wallpaper").performClick()
        awaitText("使用壁纸")
        awaitDark(false)
        save("wallpaper-light.png")
        compose.onNodeWithTag("bg-tab-appearance").performClick()
        awaitText("深色")
        compose.onNodeWithText("深色").performClick()
        awaitDark(true)
        save("wallpaper-dark.png")
        themes.updateWallpaper(scheme.id) { it.copy(timetableOnly = true) }
        compose.onNodeWithText("浅色").performClick()
        awaitDark(false)
        compose.onNodeWithContentDescription("返回").performClick()
        compose.onNodeWithText("课表").performClick()
        awaitDark(false)
        save("wallpaper-timetable-light.png")
    }

    @Test fun 壁纸模糊度只改变背景且重建后能恢复原图() = runBlocking<Unit> {
        val file = File(context.cacheDir, "appearance-edges.png").also { wallpaper = it }
        val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint()
        for (x in 0 until 600 step 14) {
            paint.color = if (x % 28 == 0) 0xFF336F99.toInt() else 0xFFF4BC71.toInt()
            canvas.drawRect(x.toFloat(), 0f, x + 14f, 800f, paint)
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val scheme = BackgroundScheme(uri = Uri.fromFile(file).toString(), timetableOnly = true)
        val themes = compose.activity.backgroundThemeManager
        assertTrue(themes.addWallpaper(scheme))
        compose.waitUntil(5000) { compose.onAllNodesWithTag("bg-tab-wallpaper").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("bg-tab-wallpaper").performClick()
        awaitText("使用壁纸")
        fun scrollToSlider() = compose.onNodeWithTag("appearance-settings")
            .performScrollToNode(hasContentDescription("壁纸模糊度"))
        fun adjust(value: Float) {
            scrollToSlider()
            compose.onNodeWithContentDescription("壁纸模糊度").performSemanticsAction(SemanticsActions.SetProgress) {
                assertTrue(it(value))
            }
            compose.waitUntil(5000) { runBlocking { BackgroundThemeManager(context).wallpapers.first().active?.blurRadius == value.toInt() } }
        }
        fun detail(): Int {
            val preview = compose.onNodeWithTag("appearance-wallpaper-preview").captureToImage().asAndroidBitmap()
            val y = preview.height * 4 / 5
            return (preview.width / 5 until preview.width * 4 / 5 step 3).sumOf { x ->
                kotlin.math.abs(android.graphics.Color.red(preview.getPixel(x, y)) - android.graphics.Color.red(preview.getPixel(x - 3, y)))
            }
        }
        compose.onAllNodesWithTag("timetable-live-preview").assertCountEquals(0)
        compose.waitUntil(8000) { detail() > 1000 }
        val sharp = detail()
        save("blur-off.png")
        adjust(100f)
        compose.waitUntil(8000) { detail() < sharp / 2 }
        assertEquals(.40f, themes.wallpapers.first().active!!.lightScrimTransparency)
        save("blur-on.png")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("bg-tab-wallpaper").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("bg-tab-wallpaper").performClick()
        awaitText("使用壁纸")
        scrollToSlider()
        compose.onNodeWithText("100%").assertIsDisplayed()
        adjust(0f)
        compose.waitUntil(8000) { detail() >= sharp * .9f }
    }

    @Test fun 前台跨过设定分钟会自动切换() = runBlocking<Unit> {
        compose.onNodeWithText("定时").performClick()
        compose.waitForIdle()
        val start = LocalTime.now().withSecond(0).withNano(0).plusMinutes(1)
        repository.setDarkPeriod(start, start.plusMinutes(1))
        awaitPreferences { it.darkStart == start && it.mode == ThemeMode.SCHEDULED }
        awaitDark(false)
        awaitDark(true, timeout = 70_000)
    }

    private fun awaitText(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (failure: Throwable) {
            save("failed-screen.png")
            android.util.Log.e("AppearanceTest", compose.onRoot(useUnmergedTree = true).printToString())
            throw failure
        }
    }

    private fun awaitPreferences(matches: (ThemePreferences) -> Boolean) = compose.waitUntil(5_000) {
        runBlocking { matches(repository.preferences.first()) }
    }

    private fun awaitDark(dark: Boolean, timeout: Long = 10_000) = compose.waitUntil(timeout) {
        var matches = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                matches = controller.isAppearanceLightStatusBars == !dark && controller.isAppearanceLightNavigationBars == !dark
            }
        }
        matches
    }

    private fun shell(command: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command).use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().readText()
        }
        compose.waitForIdle()
    }

    private fun save(name: String) {
        compose.waitForIdle()
        val directory = File(context.filesDir, "appearance-review").apply { mkdirs() }
        File(directory, name).outputStream().use {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
