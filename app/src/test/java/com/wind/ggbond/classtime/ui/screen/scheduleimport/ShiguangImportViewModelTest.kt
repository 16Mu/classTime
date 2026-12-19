package com.wind.ggbond.classtime.ui.screen.scheduleimport

import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.service.shiguang.SchoolAdapter
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncRunCoordinator
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncSettings
import com.wind.ggbond.classtime.service.shiguang.ShiguangLoginCredentials
import com.wind.ggbond.classtime.service.shiguang.ShiguangPromptAnswer
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangWarehouse
import com.wind.ggbond.classtime.service.shiguang.ShiguangWebSession
import com.wind.ggbond.classtime.service.shiguang.WarehouseSchool
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShiguangImportViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val catalog = mockk<ShiguangWarehouse.Catalog>()
    private val warehouse = mockk<ShiguangWarehouse>()
    private val store = mockk<TimetableTransferStore>()
    private val sessions = mockk<ShiguangSessionStore>()
    private val preferences = mockk<ShiguangAutoSyncPreferences>()
    private val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
    private val runCoordinator = ShiguangAutoSyncRunCoordinator()
    private val school = mockk<WarehouseSchool> {
        every { id } returns "test-school"
        every { name } returns "模拟学校"
    }
    private val adapter = SchoolAdapter("test-adapter", "测试适配", 2, "test.js",
        "https://portal.example.edu/login", "", "")
    private val binding = ShiguangSessionBinding("test-school", "模拟学校", "test-adapter", "测试适配",
        "test.js", "https://portal.example.edu/login", "https://portal.example.edu/timetable", 77,
        sourceCourseIds = mapOf("code:math-101" to 9L))
    private var currentBinding = binding
    private val result = TimetableJson.decode("""{"courses":[{"name":"高等数学","weeks":[1,2],"slot":{"day":3,"startSection":5,"endSection":6}}]}""")
    private val answers = listOf(ShiguangPromptAnswer(ShiguangWebSession.Kind.Select, "选择学期", "", "秋季"))
    private val changes = TimetableTransferStore.AutoSyncResult(0, 1, 0, 0, binding.sourceCourseIds)

    @Before
    fun setup() {
        Dispatchers.setMain(dispatcher)
        every { warehouse.catalog } returns MutableStateFlow<ShiguangWarehouse.Catalog?>(catalog)
        coEvery { warehouse.load() } returns catalog
        coEvery { warehouse.script(catalog, adapter) } returns "测试适配脚本"
        coEvery { sessions.load() } answers { currentBinding }
        coEvery { sessions.update(any(), any()) } answers {
            secondArg<(ShiguangSessionBinding) -> ShiguangSessionBinding>()(currentBinding).also { currentBinding = it }
        }
        every { preferences.current() } returns ShiguangAutoSyncSettings(requiresUserAction = true)
        coEvery { preferences.recordSync(any(), any(), any()) } returns Unit
    }

    @After
    fun cleanup() { Dispatchers.resetMain() }

    @Test
    fun `已绑定学校读取后直接更新原课表并恢复暂停同步`() = runTest(dispatcher) {
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()
        vm.rememberAnswers(answers)
        currentBinding = binding.copy(credentials = ShiguangLoginCredentials("新账号", "新密码"))
        coEvery { store.applyAutoSync(77, result, binding.sourceCourseIds) } returns changes

        vm.syncBoundSchedule(result, "https://portal.example.edu/timetable?term=autumn")
        advanceUntilIdle()

        assertNull(vm.selection.value)
        assertNull(vm.preview.value)
        assertEquals("新增 0 门，更新 1 门", vm.status.value)
        assertEquals(77L, currentBinding.scheduleId)
        assertEquals(answers, currentBinding.promptAnswers)
        assertEquals("新密码", currentBinding.credentials?.password)
        assertEquals("https://portal.example.edu/timetable?term=autumn", currentBinding.pageUrl)
        coVerify(exactly = 1) { store.applyAutoSync(77, result, binding.sourceCourseIds) }
        coVerify(exactly = 0) { store.save(any(), any<TimetableTransferStore.ImportOptions>()) }
        coVerify(exactly = 1) { preferences.recordSync("新增 0 门，更新 1 门", any(), false) }
        verify(exactly = 1) { scheduler.refresh() }
    }

    @Test
    fun `手动读取仍停在预览等待用户选择保存方式`() = runTest(dispatcher) {
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()
        coEvery { store.target() } returns TimetableTransferStore.ImportTarget(true, null, emptyList())

        vm.showPreview(result, binding.pageUrl)
        advanceUntilIdle()

        assertEquals(result, vm.preview.value)
        assertEquals(binding, vm.selection.value?.binding)
        coVerify(exactly = 0) { store.applyAutoSync(any(), any(), any()) }
        coVerify(exactly = 0) { store.save(any(), any<TimetableTransferStore.ImportOptions>()) }
        coVerify(exactly = 0) { sessions.update(any(), any()) }
    }

    @Test
    fun `覆盖导入使用预览目标和事务返回的课程映射`() = runTest(dispatcher) {
        val target = TimetableTransferStore.ImportTarget(true, Schedule(id = 89L, name = "秋季课表"), emptyList())
        val options = TimetableTransferStore.ImportOptions(false)
        val ids = mapOf("name:高等数学" to 123L)
        coEvery { store.target() } returns target
        coEvery { store.saveAcademic(result, options, target) } answers {
            assertTrue(runCoordinator.mutex.isLocked)
            TimetableTransferStore.ImportResult(89L, 1, ids)
        }
        coEvery { sessions.save(any()) } answers {
            assertTrue(runCoordinator.mutex.isLocked)
            currentBinding = firstArg()
        }
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()
        vm.showPreview(result, binding.pageUrl)
        advanceUntilIdle()
        vm.save(options)
        advanceUntilIdle()
        assertEquals(89L, currentBinding.scheduleId)
        assertEquals(ids, currentBinding.sourceCourseIds)
        assertTrue(vm.status.value.contains("已覆盖「秋季课表」，共 1 条课程"))
        coVerify(exactly = 1) { store.target() }
    }

    @Test
    fun `自动更新落库失败保留页面且允许再次读取恢复`() = runTest(dispatcher) {
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()
        coEvery { store.applyAutoSync(any(), any(), any()) } throws IllegalStateException("课程保存失败")

        vm.syncBoundSchedule(result, binding.pageUrl)
        advanceUntilIdle()

        assertEquals("课程保存失败", vm.status.value)
        assertEquals(binding, vm.selection.value?.binding)
        assertFalse(vm.busy.value)
        coVerify(exactly = 0) { sessions.update(any(), any()) }
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }

        coEvery { store.applyAutoSync(any(), any(), any()) } returns changes
        vm.syncBoundSchedule(result, binding.pageUrl)
        advanceUntilIdle()
        assertNull(vm.selection.value)
        coVerify(exactly = 1) { preferences.recordSync("新增 0 门，更新 1 门", any(), false) }
    }

    @Test
    fun `已有绑定使用当前学校的完整回调入口并在成功后保存`() = runTest(dispatcher) {
        val callback = "https://portal.example.edu/login?service=https%3A%2F%2Fportal.example.edu%2Ftimetable%3Fterm%3Dautumn"
        val updatedAdapter = adapter.copy(loginUrl = callback)
        coEvery { warehouse.script(catalog, updatedAdapter) } returns "测试适配脚本"
        coEvery { store.applyAutoSync(77, result, binding.sourceCourseIds) } returns changes
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, updatedAdapter)
        advanceUntilIdle()
        assertEquals(callback, vm.selection.value?.binding?.loginUrl)

        vm.syncBoundSchedule(result, binding.pageUrl)
        advanceUntilIdle()
        assertEquals(callback, currentBinding.loginUrl)
        assertEquals(77L, currentBinding.scheduleId)
    }

    @Test
    fun `已绑定学校手动预览保存后更新绑定保留凭证并恢复自动同步`() = runTest(dispatcher) {
        val target = TimetableTransferStore.ImportTarget(true, Schedule(id = 77L, name = "秋季课表"), emptyList())
        val options = TimetableTransferStore.ImportOptions(false)
        val ids = mapOf("code:math-101" to 99L)
        currentBinding = binding.copy(credentials = ShiguangLoginCredentials("2025001", "secret"))
        coEvery { store.target() } returns target
        coEvery { store.saveAcademic(result, options, target) } returns TimetableTransferStore.ImportResult(77L, 1, ids)
        coEvery { sessions.save(any()) } answers { currentBinding = firstArg() }

        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()
        vm.rememberAnswers(answers)
        vm.showPreview(result, "https://portal.example.edu/timetable?term=spring")
        advanceUntilIdle()
        vm.save(options)
        advanceUntilIdle()

        assertNull(vm.selection.value)
        assertNull(vm.preview.value)
        assertEquals("https://portal.example.edu/timetable?term=spring", currentBinding.pageUrl)
        assertEquals(adapter.loginUrl, currentBinding.loginUrl)
        assertEquals(answers, currentBinding.promptAnswers)
        assertEquals("secret", currentBinding.credentials?.password)
        assertEquals(ids, currentBinding.sourceCourseIds)
        coVerify(exactly = 1) { preferences.recordSync("已重新登录，自动同步已恢复", any(), false) }
        verify(exactly = 1) { scheduler.refresh() }
    }

    @Test
    fun `选校时脚本预加载失败后手动准备脚本可恢复`() = runTest(dispatcher) {
        coEvery { warehouse.script(catalog, adapter) } throws IllegalStateException("网络超时")
        val vm = ShiguangImportViewModel(warehouse, store, sessions, preferences, scheduler, runCoordinator)
        advanceUntilIdle()
        vm.select(school, adapter)
        advanceUntilIdle()

        assertNotNull(vm.selection.value)
        assertNull(vm.script.value)
        assertEquals("网络超时", vm.status.value)

        coEvery { warehouse.script(catalog, adapter) } returns "恢复后的适配脚本"
        vm.prepare()
        advanceUntilIdle()

        assertEquals("恢复后的适配脚本", vm.script.value)
    }
}
