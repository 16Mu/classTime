package com.wind.ggbond.classtime.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.height
import org.junit.Assert.assertTrue
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.data.datastore.DataStoreManager.SettingsKeys as Keys
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferencesRepository
import com.wind.ggbond.classtime.util.WallpaperImageStore
import com.wind.ggbond.classtime.widget.data.WidgetDatabaseProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

class GlassMaterialsFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val store get() = DataStoreManager.getSettingsDataStore(context)
    private val glassRepo get() = GlassPreferencesRepository(context)
    private lateinit var before: Preferences

    @Before
    fun setupCleanGlassState() = runBlocking<Unit> {
        before = store.data.first()
        store.edit {
            it[Keys.DISCLAIMER_ACCEPTED_KEY] = true
            it[Keys.ONBOARDING_COMPLETED_KEY] = true
            it.remove(Keys.GLASS_PREFERENCES_JSON_KEY)
        }
        compose.runOnUiThread {
            androidx.lifecycle.ViewModelProvider(compose.activity)[com.wind.ggbond.classtime.ui.viewmodel.MainViewModel::class.java]
                .markOnboardingComplete()
        }
        compose.activityRule.scenario.recreate()
        awaitText("我的")
    }

    @After
    fun restorePreferences() = runBlocking<Unit> {
        val owned = setOf(
            Keys.DISCLAIMER_ACCEPTED_KEY.name,
            Keys.ONBOARDING_COMPLETED_KEY.name,
            Keys.GLASS_PREFERENCES_JSON_KEY.name,
        )
        store.edit { prefs ->
            prefs.asMap().keys.filter { it.name in owned }.forEach { prefs.remove(it) }
            before.asMap().filterKeys { it.name in owned }.forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                prefs[key as Preferences.Key<Any>] = value
            }
        }
    }

    @Test
    fun switchAllGlassMaterialsAndNavigateWithFloatingPill() = runBlocking<Unit> {
        // 1. 进入背景与主题（外观与玻璃材质已合并在同一分页），校验默认关闭态
        compose.onNodeWithText("我的").performClick()
        awaitText("背景与主题")
        compose.onNodeWithText("背景与主题").performClick()
        awaitTag("bg-tab-appearance")
        scrollSettingsToTag("glass-material-none")
        compose.onNodeWithTag("glass-material-none").assertIsSelected()

        // 2. 切换毛玻璃 -> 校验顶部合一实时预览台与胶囊展示并持久化
        compose.onNodeWithTag("glass-material-frosted").performClick()
        awaitGlassPreferences { it.material == GlassMaterial.FROSTED }
        awaitTag("glass-live-preview")
        compose.onNodeWithTag("glass-live-preview").assertIsDisplayed()
        compose.onNodeWithTag("glass-preview-pill").assertIsDisplayed()

        // 3. 切换磨砂玻璃 -> 校验持久化
        compose.onNodeWithTag("glass-material-matte").performClick()
        awaitGlassPreferences { it.material == GlassMaterial.MATTE }
        compose.onNodeWithTag("glass-live-preview").assertIsDisplayed()

        // 4. 切换液态玻璃 -> 校验持久化并验证返回主界面悬浮玻璃胶囊底栏导航（无重复语义节点）
        compose.onNodeWithTag("glass-material-liquid").performClick()
        awaitGlassPreferences { it.material == GlassMaterial.LIQUID }

        compose.onNodeWithContentDescription("返回").performClick()
        awaitTag("bottom-nav-tab_schedule")

        // 通过悬浮玻璃胶囊底栏依次切换 课表 -> 工具 -> 我的（使用文本点击，验证门户层无重复语义冲突）
        compose.onNodeWithText("课表").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("工具").performClick()
        awaitTag("tools-list")
        compose.onNodeWithText("我的").performClick()
        awaitText("背景与主题")

        // 5. 返回设置并点击重置，恢复默认 NONE
        compose.onNodeWithText("背景与主题").performClick()
        awaitTag("bg-tab-appearance")
        scrollSettingsToTag("glass-reset-button")
        compose.onNodeWithTag("glass-reset-button").performClick()
        awaitGlassPreferences { it == GlassPreferences() }
        scrollSettingsToTag("glass-material-none")
        compose.onNodeWithTag("glass-material-none").assertIsSelected()
    }

    @Test
    fun renderAllGlassModesWithWallpaperAndDialogs() = runBlocking<Unit> {
        val database = WidgetDatabaseProvider.getDatabase(context)
        val themes = compose.activity.backgroundThemeManager
        val images = WallpaperImageStore(context)
        val prevSchedule = database.scheduleDao().getCurrentSchedule()
        val prevWallpaperKeys = setOf(
            Keys.BACKGROUNDS_JSON_KEY.name,
            Keys.ACTIVE_BACKGROUND_INDEX_KEY.name,
            "active_background_id",
            Keys.USE_DYNAMIC_THEME_KEY.name,
            Keys.THEME_MODE_KEY.name,
            Keys.MANUAL_DARK_THEME_KEY.name,
        )
        var testScheduleId = 0L
        var savedUri: String? = null
        try {
            // 创建测试课表和丰富课程以便真实观测玻璃效果
            val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY)
            testScheduleId = database.scheduleDao().insertSchedule(
                Schedule(
                    name = "玻璃材质验收课表",
                    startDate = monday,
                    endDate = monday.plusWeeks(18),
                    totalWeeks = 18,
                    isCurrent = false,
                )
            )
            database.scheduleDao().switchCurrentSchedule(testScheduleId)
            val sampleCourses = listOf(
                Course(
                    courseName = "高等数学",
                    teacher = "王教授",
                    classroom = "教A-301",
                    dayOfWeek = 1,
                    startSection = 1,
                    sectionCount = 2,
                    weeks = (1..16).toList(),
                    color = "#E87354",
                    note = (1..14).joinToString("\n") { idx -> "第${idx}条备注：用于验证玻璃课程详情弹层 50% 半展开与上拉 80% 上限。" },
                    scheduleId = testScheduleId,
                ),
                Course(courseName = "数据结构与算法", teacher = "李老师", classroom = "信科楼204", dayOfWeek = 2, startSection = 3, sectionCount = 2, weeks = (1..16).toList(), color = "#2E9BBA", scheduleId = testScheduleId),
                Course(courseName = "计算机图形学", teacher = "陈教授", classroom = "实验楼502", dayOfWeek = 3, startSection = 1, sectionCount = 3, weeks = (1..16).toList(), color = "#6C63D6", scheduleId = testScheduleId),
                Course(courseName = "操作系统原理", teacher = "张老师", classroom = "教B-108", dayOfWeek = 4, startSection = 5, sectionCount = 2, weeks = (1..16).toList(), color = "#3FA87B", scheduleId = testScheduleId),
                Course(courseName = "现代物理实验", teacher = "周老师", classroom = "理学馆401", dayOfWeek = 5, startSection = 7, sectionCount = 2, weeks = (1..16).toList(), color = "#D98A36", scheduleId = testScheduleId),
                Course(courseName = "人机交互设计", teacher = "林老师", classroom = "艺术楼202", dayOfWeek = 1, startSection = 9, sectionCount = 2, weeks = (1..16).toList(), color = "#C85A8A", scheduleId = testScheduleId),
                // 让本周按钮横跨两张不同颜色的卡片，避免只对着空白背景验收。
                Course(courseName = "素描", dayOfWeek = 3, startSection = 11, sectionCount = 2, weeks = listOf(2), color = "#DA593B", scheduleId = testScheduleId),
                Course(courseName = "听力", dayOfWeek = 4, startSection = 11, sectionCount = 2, weeks = listOf(2), color = "#235AC3", scheduleId = testScheduleId),
            )
            database.courseDao().insertCourses(sampleCourses)

            // 创建缤纷渐变壁纸，清晰呈现模糊、磨砂颗粒与液态折射边缘
            val srcFile = File.createTempFile("glass-wp-", ".png", context.cacheDir)
            val bmp = Bitmap.createBitmap(720, 1440, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 720f, 1440f,
                    intArrayOf(0xFF4A90E2.toInt(), 0xFF7B61FF.toInt(), 0xFFFF7A59.toInt(), 0xFF2EC4B6.toInt()),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, 720f, 1440f, paint)
            paint.shader = null
            paint.color = 0x55FFFFFF
            canvas.drawCircle(180f, 320f, 160f, paint)
            canvas.drawCircle(560f, 960f, 200f, paint)
            canvas.drawCircle(360f, 1280f, 150f, paint)
            srcFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()

            savedUri = images.save(Uri.fromFile(srcFile)).toString()
            srcFile.delete()
            val scheme = BackgroundScheme(
                name = "玻璃预览壁纸",
                uri = savedUri,
                seedColor = 0xFF5A6EE0.toInt(),
                timetableOnly = false,
                lightScrimTransparency = 0.58f,
                darkScrimTransparency = 0.25f,
                blurRadius = 0,
            )
            themes.addWallpaper(scheme)
            themes.selectWallpaper(scheme.id)
            themes.setWallpaperEnabled(true)

            // 分别在浅色和深色两种模式下，检验三种玻璃材质：课表+顶底栏、同窗弹窗、工具页、背景主题页
            for ((modeLabel, darkMode) in listOf("light" to false, "dark" to true)) {
                store.edit {
                    it[Keys.THEME_MODE_KEY] = ThemeMode.MANUAL.name
                    it[Keys.MANUAL_DARK_THEME_KEY] = darkMode
                }
                compose.waitForIdle()
                Thread.sleep(350)

                for (mat in listOf(GlassMaterial.FROSTED, GlassMaterial.MATTE, GlassMaterial.LIQUID)) {
                    glassRepo.save(GlassPreferences(material = mat, intensity = 0.72f, applyToCourseCards = true, applyToDialogs = true))
                    compose.waitForIdle()
                    Thread.sleep(500)
                    saveScreenshot("timetable_${modeLabel}_${mat.name.lowercase()}.png")

                    if (mat == GlassMaterial.LIQUID) {
                        // 打开同窗真玻璃周次选择弹窗截图
                        compose.onNodeWithContentDescription("选择周次").performClick()
                        awaitText("选择周次")
                        compose.waitForIdle()
                        Thread.sleep(350)
                        saveScreenshot("weekpicker_${modeLabel}_liquid.png")
                        selectWeek(1)
                        compose.waitForIdle()

                        if (darkMode) {
                            // 打开同窗真玻璃视图下拉菜单截图
                            compose.onNodeWithContentDescription("课表视图").performClick()
                            compose.waitForIdle()
                            Thread.sleep(300)
                            saveScreenshot("view_menu_dark_liquid.png")
                            compose.onNodeWithText("周课表").performClick()
                            compose.waitForIdle()

                            // 切到第 2 周验证「回到第1周」玻璃胶囊透色展示
                            compose.onNodeWithContentDescription("选择周次").performClick()
                            compose.waitForIdle()
                            selectWeek(2)
                            awaitText("回到第1周")
                            Thread.sleep(350)
                            saveScreenshot("return_to_week_dark_liquid.png")
                            compose.onNodeWithText("回到第1周").performClick()
                            compose.waitUntil(5_000) { compose.onAllNodesWithText("回到第1周").fetchSemanticsNodes().isEmpty() }
                            compose.waitForIdle()
                            Thread.sleep(300)

                            // 点击课程卡片打开同窗真玻璃 CourseDetailBottomSheet：先 50% 高度，上拉最高 80%
                            val rootHeightDp = compose.onRoot().getUnclippedBoundsInRoot().height.value
                            compose.onAllNodesWithText("高等数学", substring = true)[0].performClick()
                            compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
                            compose.waitForIdle()
                            Thread.sleep(450)
                            // 悬浮面板的导航栏留白不在语义节点内，按面板顶端到屏幕底边的距离验收。
                            fun visibleFraction() = 1f - compose.onNode(isDialog()).getUnclippedBoundsInRoot().top.value / rootHeightDp
                            val initialRatio = visibleFraction()
                            saveScreenshot("course_detail_sheet_50_dark_liquid.png")
                            assertTrue(
                                "课程详情应从半屏打开，实际占比 $initialRatio",
                                initialRatio in 0.48f..0.51f,
                            )

                            // 向上拖动弹层展开至最多 80%
                            compose.onNode(isDialog()).performTouchInput {
                                swipeUp(
                                    startY = 36f,
                                    endY = -height * 0.75f,
                                    durationMillis = 320,
                                )
                            }
                            compose.waitForIdle()
                            Thread.sleep(450)
                            val expandedRatio = visibleFraction()
                            saveScreenshot("course_detail_sheet_80_dark_liquid.png")
                            assertTrue(
                                "上拉到顶应占屏幕 80%，实际占比 $expandedRatio",
                                expandedRatio in 0.78f..0.801f,
                            )

                            // 向下拖动先回到半展开（不直接关闭）
                            compose.onNode(isDialog()).performTouchInput {
                                swipeDown(
                                    startY = 36f,
                                    endY = height * 0.45f,
                                    durationMillis = 320,
                                )
                            }
                            compose.waitForIdle()
                            Thread.sleep(450)
                            val collapsedRatio = visibleFraction()
                            assertTrue(
                                "从 80% 下拉应先回到半展开，实际 collapsedRatio=$collapsedRatio",
                                collapsedRatio in 0.48f..0.51f,
                            )
                            File(context.filesDir, "glass-review/sheet-fractions.txt").writeText(
                                "初始=$initialRatio，展开=$expandedRatio，回落=$collapsedRatio"
                            )

                            androidx.test.espresso.Espresso.pressBack()
                            compose.waitForIdle()
                            Thread.sleep(300)
                        }

                        // 切换到工具页查看分组卡片与悬浮玻璃胶囊底栏
                        compose.onNodeWithText("工具").performClick()
                        awaitTag("tools-list")
                        Thread.sleep(350)
                        saveScreenshot("tools_${modeLabel}_liquid.png")

                        // 进入重构后的背景与主题页截顶部合一预览台 + Tab
                        compose.onNodeWithText("我的").performClick()
                        awaitText("背景与主题")
                        if (darkMode) {
                            // 顺带验收二级设置页（课表设置）顶栏与底部 insets 无断层/黑条
                            compose.onNodeWithText("课表设置").performClick()
                            awaitText("课程表显示模式")
                            Thread.sleep(350)
                            saveScreenshot("secondary_settings_dark_liquid.png")
                            compose.onNodeWithContentDescription("返回").performClick()
                            awaitText("背景与主题")
                        }
                        compose.onNodeWithText("背景与主题").performClick()
                        awaitTag("bg-tab-appearance")
                        if (darkMode) {
                            Thread.sleep(350)
                            saveScreenshot("settings_appearance_dark_liquid.png")
                            compose.onNodeWithTag("bg-tab-wallpaper").performClick()
                            awaitText("使用壁纸")
                            Thread.sleep(350)
                            saveScreenshot("settings_wallpaper_dark_liquid.png")
                        }
                        compose.onNodeWithTag("bg-tab-appearance").performClick()
                        scrollSettingsToTag("glass-material-liquid")
                        awaitTag("glass-live-preview")
                        Thread.sleep(400)
                        saveScreenshot("settings_preview_${modeLabel}_liquid.png")
                        val pill = compose.onNodeWithTag("glass-preview-pill")
                        val beforeDrag = pill.getUnclippedBoundsInRoot().left
                        pill.performTouchInput { swipe(center, center - Offset(width * 0.6f, height * 0.8f), 400) }
                        compose.waitForIdle()
                        assertTrue("拖动胶囊应改变采样位置", pill.getUnclippedBoundsInRoot().left < beforeDrag)
                        saveScreenshot("settings_drag_${modeLabel}_liquid.png")
                        compose.onNodeWithContentDescription("返回").performClick()
                        awaitTag("bottom-nav-tab_schedule")
                        compose.onNodeWithText("课表").performClick()
                        compose.waitForIdle()
                    }
                }
            }
        } finally {
            if (testScheduleId != 0L) {
                database.courseDao().deleteAllCoursesBySchedule(testScheduleId)
                database.scheduleDao().getScheduleById(testScheduleId)?.let { database.scheduleDao().deleteSchedule(it) }
            }
            prevSchedule?.let { database.scheduleDao().switchCurrentSchedule(it.id) }
            store.edit { prefs ->
                prefs.asMap().keys.filter { it.name in prevWallpaperKeys }.forEach { prefs.remove(it) }
                before.asMap().filterKeys { it.name in prevWallpaperKeys }.forEach { (k, v) ->
                    @Suppress("UNCHECKED_CAST")
                    prefs[k as Preferences.Key<Any>] = v
                }
            }
            savedUri?.let { images.delete(it) }
        }
    }

    private fun selectWeek(week: Int) {
        // 课表节次和周次都显示数字；只有弹窗内的周次是按钮。
        compose.onNode(hasText(week.toString()) and hasClickAction()).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
    }

    private fun saveScreenshot(name: String) {
        compose.waitForIdle()
        val dir = File(context.filesDir, "glass-review").apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { out ->
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .takeScreenshot()
                .compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun scrollSettingsToTag(tag: String) {
        compose.onNodeWithTag("appearance-settings").performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
    }

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitTag(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitGlassPreferences(predicate: (GlassPreferences) -> Boolean) {
        compose.waitUntil(10_000) {
            runBlocking { predicate(glassRepo.preferences.first()) }
        }
    }
}
