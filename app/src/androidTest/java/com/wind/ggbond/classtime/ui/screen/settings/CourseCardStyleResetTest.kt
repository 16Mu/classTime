package com.wind.ggbond.classtime.ui.screen.settings

import android.graphics.Bitmap
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.datastore.preferences.core.edit
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.data.model.CourseCardField
import com.wind.ggbond.classtime.data.model.CourseCardFontFamily
import com.wind.ggbond.classtime.data.model.CourseCardHeightMode
import com.wind.ggbond.classtime.data.model.CourseCardMode
import com.wind.ggbond.classtime.data.model.TimetableCardStyles
import com.wind.ggbond.classtime.data.repository.CourseCardStyleRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CourseCardStyleResetTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val temporaryFolder = TemporaryFolder(
        InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
    )

    private var dataStoreJob: Job? = null
    private var viewModelStore: ViewModelStore? = null
    private lateinit var preferences: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>
    private lateinit var repository: CourseCardStyleRepository
    private lateinit var viewModel: CourseCardStyleViewModel
    private lateinit var navController: NavHostController
    private var showHost by mutableStateOf(true)

    @Test
    fun restoreAllCancellationAndConfirmationPersistAndCurrentResetOnlyChangesGrid() {
        val file = File(temporaryFolder.root, "reset-styles.preferences_pb")
        val defaults = TimetableCardStyles.Default
        val custom = customStyles()

        try {
            openStorage(file)
            saveFixture(custom)
            createViewModel()
            compose.setContent {
                if (showHost) {
                    CourseScheduleTheme(darkTheme = false) {
                        Surface {
                            navController = rememberNavController()
                            // 仅导航入口是测试宿主，样式页、VM 和 Repository 均使用生产实现。
                            NavHost(navController, startDestination = RETURN_ROUTE) {
                                composable(RETURN_ROUTE) {
                                    Text("已返回课表设置", Modifier.testTag(RETURN_TAG))
                                }
                                composable(STYLE_ROUTE) {
                                    CourseCardStyleScreen(
                                        navController,
                                        viewModel = viewModel,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            awaitStyles(custom)
            openScreen()
            compose.onNodeWithTag("style-sample").assertIsDisplayed()
            compose.mainClock.advanceTimeBy(600)
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(350, 5000)
            saveWindow("editor-custom.png")
            assertCodeVisibility(CourseCardMode.GRID, visible = true)
            assertCodeVisibility(CourseCardMode.SCROLL, visible = true)

            // 打开菜单和确认框本身也不能提前重置任何一种样式。
            openRestoreAllConfirmation(capture = true)
            awaitStyles(custom)
            assertStoredStyles(custom)
            compose.onNodeWithText("取消").performClick()
            compose.onNodeWithText("恢复全部样式？").assertDoesNotExist()
            assertCodeVisibility(CourseCardMode.GRID, visible = true)
            assertCodeVisibility(CourseCardMode.SCROLL, visible = true)
            awaitStyles(custom)
            assertStoredStyles(custom)

            openRestoreAllConfirmation()
            compose.onNodeWithText("恢复全部").performClick()
            compose.onNodeWithText("恢复全部样式？").assertDoesNotExist()
            awaitStyles(defaults)
            assertCodeVisibility(CourseCardMode.GRID, visible = false)
            assertCodeVisibility(CourseCardMode.SCROLL, visible = false)

            // 由生产页面的返回操作完成 flush，不在测试中直接调用保存或重置方法。
            returnAndReopenStorage(file)
            assertStoredStyles(defaults)
            awaitStyles(defaults)

            // 新一轮预置后，从初始网格模式点击原有按钮，确认它仍只作用于当前模式。
            saveFixture(custom)
            awaitStyles(custom)
            openScreen()
            compose.onNodeWithTag("card-style-mode-grid").assertIsDisplayed()
            compose.onNodeWithContentDescription("恢复当前模式默认设置")
                .assertIsEnabled().performClick()
            val onlyGridReset = custom.copy(grid = defaults.grid)
            awaitStyles(onlyGridReset)
            compose.mainClock.advanceTimeBy(600)
            InstrumentationRegistry.getInstrumentation().uiAutomation.waitForIdle(350, 5000)
            saveWindow("editor.png")
            assertCodeVisibility(CourseCardMode.GRID, visible = false)
            assertCodeVisibility(CourseCardMode.SCROLL, visible = true)
            returnAndReopenStorage(file)
            assertStoredStyles(onlyGridReset)
            awaitStyles(onlyGridReset)
        } finally {
            try {
                compose.runOnUiThread { showHost = false }
                compose.waitForIdle()
            } finally {
                closeStorageAndViewModel()
            }
        }
    }

    private fun openStorage(file: File) {
        val job = SupervisorJob()
        dataStoreJob = job
        val store = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        preferences = store
        repository = CourseCardStyleRepository.withDataStore(store)
    }

    private fun createViewModel() {
        compose.runOnUiThread {
            val store = ViewModelStore()
            viewModelStore = store
            viewModel = ViewModelProvider(
                store,
                viewModelFactory { initializer { CourseCardStyleViewModel(repository) } },
            )[CourseCardStyleViewModel::class.java]
        }
    }

    private fun saveFixture(styles: TimetableCardStyles) = runBlocking {
        withTimeout(TIMEOUT_MS) { repository.saveAll(styles) }
    }

    private fun openScreen() {
        runBlocking { preferences.edit { it[DataStoreManager.ClassTimeKeys.VIEW_MODE_KEY] = 0 } }
        compose.runOnIdle { navController.navigate(STYLE_ROUTE) }
        compose.onNodeWithContentDescription("更多样式操作").assertIsEnabled()
        compose.onNodeWithTag("card-style-preview-grid").assertIsDisplayed()
    }

    private fun openRestoreAllConfirmation(capture: Boolean = false) {
        compose.onNodeWithTag("card-style-settings-list").performScrollToIndex(0)
        compose.onNodeWithContentDescription("更多样式操作").assertIsEnabled().performClick()
        compose.onNodeWithText("恢复全部样式").assertIsDisplayed()
        if (capture) saveWindow("reset-all-menu.png")
        compose.onNodeWithText("恢复全部样式").performClick()
        compose.onNodeWithText("恢复全部样式？").assertIsDisplayed()
        compose.onNodeWithText("总览、滚动、课程聚焦和列表／今日的自定义样式都将恢复默认。")
            .assertIsDisplayed()
        compose.onNodeWithText("恢复全部").assertIsEnabled()
        compose.onNodeWithText("取消").assertIsEnabled()
        if (capture) saveWindow("reset-all-confirmation.png")
    }

    private fun assertCodeVisibility(mode: CourseCardMode, visible: Boolean) {
        val suffix = mode.name.lowercase()
        compose.onNodeWithTag("card-style-settings-list").performScrollToIndex(0)
        runBlocking { preferences.edit { it[DataStoreManager.ClassTimeKeys.VIEW_MODE_KEY] = if (mode.isGrid) 0 else 1 } }
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodesWithTag("card-style-preview-$suffix")
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("card-style-mode-$suffix").assertIsDisplayed()
        compose.onNodeWithTag("card-style-preview-$suffix").assertIsDisplayed()
        compose.onNodeWithTag("card-style-settings-list")
            .performScrollToNode(hasTestTag("field-visible-course_code"))
        val toggle = compose.onNodeWithTag("field-visible-course_code").assertIsDisplayed()
        if (visible) toggle.assertIsOn() else toggle.assertIsOff()
    }

    private fun awaitStyles(expected: TimetableCardStyles) {
        compose.waitUntil(TIMEOUT_MS) {
            viewModel.isLoaded.value && viewModel.styles.value == expected
        }
        compose.runOnIdle {
            assertEquals("真实 VM 中的网格和列表样式应完整匹配", expected, viewModel.styles.value)
        }
    }

    private fun assertStoredStyles(expected: TimetableCardStyles) = runBlocking {
        val stored = withTimeout(TIMEOUT_MS) { repository.styles.first() }
        assertEquals("独立存储中的两种样式应完整匹配", expected, stored)
    }

    private fun returnAndReopenStorage(file: File) {
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitUntil(TIMEOUT_MS) {
            compose.onAllNodesWithTag(RETURN_TAG).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag(RETURN_TAG).assertIsDisplayed()
        // 停掉旧 DataStore 再从同一文件重开，持久化断言不复用旧实例的内存结果。
        closeStorageAndViewModel()
        openStorage(file)
        createViewModel()
    }

    private fun closeStorageAndViewModel() {
        compose.runOnUiThread {
            viewModelStore?.clear()
            viewModelStore = null
        }
        val job = dataStoreJob
        dataStoreJob = null
        runBlocking { withTimeout(TIMEOUT_MS) { job?.cancelAndJoin() } }
    }

    private fun saveWindow(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // 菜单和确认框位于独立窗口，截取整屏以保留真实弹出位置与背景。
        instrumentation.waitForIdleSync()
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot()) {
            "无法截取样式恢复菜单或确认框"
        }
        try {
            val directory = File(instrumentation.targetContext.filesDir, "course-card-style-reset-preview")
            check(directory.isDirectory || directory.mkdirs()) { "无法创建样式恢复截图目录" }
            File(directory, name).outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "无法保存样式恢复截图：$name"
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun customStyles(): TimetableCardStyles {
        val defaults = TimetableCardStyles.Default
        return TimetableCardStyles(
            grid = defaults.grid.copy(
                fieldStyles = defaults.grid.fieldStyles + mapOf(
                    CourseCardField.COURSE_CODE to defaults.grid.fieldStyles
                        .getValue(CourseCardField.COURSE_CODE).copy(visible = true),
                    CourseCardField.COURSE_NAME to defaults.grid.fieldStyles
                        .getValue(CourseCardField.COURSE_NAME).copy(fontSizeSp = 17f, maxLines = 2),
                ),
                fontFamily = CourseCardFontFamily.SERIF,
                fieldSpacingDp = 9f,
                horizontalPaddingDp = 8f,
                cornerRadiusDp = 20f,
            ),
            scroll = defaults.scroll.copy(
                fieldStyles = defaults.scroll.fieldStyles + mapOf(
                    CourseCardField.COURSE_CODE to defaults.scroll.fieldStyles
                        .getValue(CourseCardField.COURSE_CODE).copy(visible = true),
                    CourseCardField.COURSE_NAME to defaults.scroll.fieldStyles
                        .getValue(CourseCardField.COURSE_NAME).copy(fontSizeSp = 22f, maxLines = 2),
                ),
                fontFamily = CourseCardFontFamily.MONOSPACE,
                fieldSpacingDp = 12f,
                horizontalPaddingDp = 18f,
                cornerRadiusDp = 24f,
                heightMode = CourseCardHeightMode.FIXED,
                heightDp = 216f,
            ),
        )
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val RETURN_ROUTE = "course-card-style-reset-return"
        const val STYLE_ROUTE = "course-card-style-reset-screen"
        const val RETURN_TAG = "course-card-style-reset-returned"
    }
}
