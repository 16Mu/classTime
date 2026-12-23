package com.wind.ggbond.classtime.worker

import android.content.Context
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.shiguang.*
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ShiguangAutoSyncWorkerTest {
    @Test
    fun `周期同步确认绑定缺失后只刷新周期任务`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { preferences.disableIfStillUnbound(sessions) } returns true
        coEvery { sessions.load() } returns null

        val result = missingBindingWorker(false, preferences, sessions, scheduler).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { preferences.disableIfStillUnbound(sessions) }
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }
        verify(exactly = 1) { scheduler.refresh() }
        verify(exactly = 0) { scheduler.cancelAll() }
    }

    @Test
    fun `手动同步未找到绑定时仅记录导入提示`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { preferences.recordSync(any(), any(), any()) } returns Unit
        coEvery { sessions.load() } returns null

        val result = missingBindingWorker(true, preferences, sessions, scheduler).doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) { sessions.load() }
        coVerify(exactly = 1) { preferences.recordSync("尚未绑定教务系统，请先完成一次拾光课表导入", any(), null) }
        coVerify(exactly = 0) { preferences.disableIfStillUnbound(any()) }
        verify(exactly = 0) { scheduler.refresh() }
        verify(exactly = 0) { scheduler.cancelAll() }
    }

    @Test
    fun `周期同步读取异常沿用重试且不改写开关或撤销任务`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { sessions.load() } throws IOException("暂时无法读取")

        assertEquals(ListenableWorker.Result.retry(), missingBindingWorker(false, preferences, sessions, scheduler).doWork())

        coVerify(exactly = 0) { preferences.disableIfStillUnbound(any()) }
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }
        verify(exactly = 0) { scheduler.refresh() }
        verify(exactly = 0) { scheduler.cancelAll() }
    }

    @Test
    fun `周期同步复查时已重新绑定则保留新状态`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { sessions.load() } returns null
        coEvery { preferences.disableIfStillUnbound(sessions) } returns false

        assertEquals(ListenableWorker.Result.success(), missingBindingWorker(false, preferences, sessions, scheduler).doWork())

        coVerify(exactly = 1) { preferences.disableIfStillUnbound(sessions) }
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }
        verify(exactly = 0) { scheduler.refresh() }
    }

    @Test
    fun `已关闭或暂停的旧周期任务不读取会话也不改写状态`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returnsMany listOf(
            ShiguangAutoSyncSettings(enabled = false),
            ShiguangAutoSyncSettings(enabled = true, requiresUserAction = true)
        )
        repeat(2) {
            assertEquals(ListenableWorker.Result.success(), missingBindingWorker(false, preferences, sessions, scheduler).doWork())
        }

        coVerify(exactly = 0) { sessions.load() }
        coVerify(exactly = 0) { preferences.disableIfStillUnbound(any()) }
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }
        verify(exactly = 0) { scheduler.refresh() }
    }

    @Test
    fun `周期与立即同步串行完成抓取落库并使用上次更新后的来源映射`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val warehouse = mockk<ShiguangWarehouse>()
        val sessions = mockk<ShiguangSessionStore>()
        val runner = mockk<ShiguangBackgroundSessionRunner>()
        val store = mockk<TimetableTransferStore>()
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        val notifications = mockk<ShiguangSyncNotifications>(relaxed = true)
        val coordinator = ShiguangAutoSyncRunCoordinator()
        val adapter = SchoolAdapter("adapter", "测试适配", 2, "test.js",
            "https://portal.example.edu/login?service=https%3A%2F%2Fportal.example.edu%2Ftimetable%3Fterm%3Dautumn", "", "")
        val school = WarehouseSchool("school", "模拟学校", "M", listOf(adapter))
        val catalog = ShiguangWarehouse.Catalog("scripts", "index", WarehouseIndex("test", listOf(school)), "测试")
        var current = ShiguangSessionBinding("school", "模拟学校", "adapter", "测试适配", "test.js",
            "https://portal.example.edu/login", "https://portal.example.edu/timetable", 77)
        val initial = current
        val transfer = TimetableJson.decode("""{"courses":[{"name":"高等数学","weeks":[1],"slot":{"day":1,"startSection":1}}]}""")
        val sourceIds = mapOf("name:高等数学" to 9L)
        val firstSaveStarted = CompletableDeferred<Unit>()
        val finishFirstSave = CompletableDeferred<Unit>()
        var saveCount = 0

        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { preferences.recordSync(any(), any(), any()) } returns Unit
        coEvery { sessions.load() } answers { current }
        coEvery { sessions.update(any(), any()) } answers {
            secondArg<(ShiguangSessionBinding) -> ShiguangSessionBinding>()(current).also { current = it }
        }
        coEvery { warehouse.load() } returns catalog
        coEvery { warehouse.script(catalog, adapter) } returns "测试脚本"
        coEvery { runner.fetch(any(), any()) } answers { ShiguangFetchResult(transfer, current.pageUrl, emptyList()) }
        coEvery { store.applyAutoSync(77, transfer, any()) } coAnswers {
            if (++saveCount == 1) {
                firstSaveStarted.complete(Unit)
                finishFirstSave.await()
            }
            TimetableTransferStore.AutoSyncResult(0, 1, 0, 0, sourceIds)
        }

        fun worker(manual: Boolean): ShiguangAutoSyncWorker {
            val parameters = mockk<WorkerParameters>(relaxed = true)
            every { parameters.inputData } returns Data.Builder().putBoolean("manual_run", manual).build()
            return ShiguangAutoSyncWorker(context, parameters, warehouse, sessions, runner, store,
                preferences, scheduler, notifications, coordinator)
        }

        val manual = worker(true)
        val periodic = worker(false)
        val first = async { manual.doWork() }
        firstSaveStarted.await()
        val second = async { periodic.doWork() }
        runCurrent()

        try {
            coVerify(exactly = 1) { sessions.load() }
            coVerify(exactly = 1) { runner.fetch(any(), any()) }
        } finally {
            finishFirstSave.complete(Unit)
        }
        assertEquals(ListenableWorker.Result.success(), first.await())
        assertEquals(ListenableWorker.Result.success(), second.await())

        coVerify(exactly = 1) { runner.fetch(initial.copy(loginUrl = adapter.loginUrl), "测试脚本") }
        assertEquals("旧绑定应保存当前适配的完整回调链接", adapter.loginUrl, current.loginUrl)
        coVerify(exactly = 1) { store.applyAutoSync(77, transfer, emptyMap()) }
        coVerify(exactly = 1) { store.applyAutoSync(77, transfer, sourceIds) }
        coVerify(exactly = 2) { preferences.recordSync("新增 0 门，更新 1 门", any(), false) }
    }

    @Test
    fun `冷启动同步遵守开关与暂停守卫且失败最多重试一次`() = runTest {
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val sessions = mockk<ShiguangSessionStore>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = false)

        val disabledWorker = startupWorker(attempt = 0, preferences = preferences, sessions = sessions, scheduler = scheduler)
        assertEquals(ListenableWorker.Result.success(), disabledWorker.doWork())
        coVerify(exactly = 0) { sessions.load() }

        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true, requiresUserAction = false)
        coEvery { sessions.load() } throws IOException("网络暂时不可用")
        coEvery { preferences.recordSync(any(), any(), any()) } returns Unit

        val firstAttempt = startupWorker(attempt = 0, preferences = preferences, sessions = sessions, scheduler = scheduler)
        assertEquals(ListenableWorker.Result.retry(), firstAttempt.doWork())
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }

        val secondAttempt = startupWorker(attempt = 1, preferences = preferences, sessions = sessions, scheduler = scheduler)
        assertEquals(ListenableWorker.Result.failure(), secondAttempt.doWork())
        coVerify(exactly = 1) { preferences.recordSync("网络暂时不可用", any(), null) }
    }

    @Test
    fun `自动同步遇到可恢复的课表回跳异常时先重试一次再转待处理`() = runTest {
        val context = mockk<Context>(relaxed = true)
        val warehouse = mockk<ShiguangWarehouse>()
        val sessions = mockk<ShiguangSessionStore>()
        val runner = mockk<ShiguangBackgroundSessionRunner>()
        val store = mockk<TimetableTransferStore>()
        val preferences = mockk<ShiguangAutoSyncPreferences>()
        val scheduler = mockk<ShiguangAutoSyncScheduler>(relaxed = true)
        val notifications = mockk<ShiguangSyncNotifications>(relaxed = true)
        val adapter = SchoolAdapter("adapter", "测试适配", 2, "test.js", "https://portal.example.edu/login", "", "")
        val school = WarehouseSchool("school", "模拟学校", "M", listOf(adapter))
        val catalog = ShiguangWarehouse.Catalog("scripts", "index", WarehouseIndex("test", listOf(school)), "测试")
        val binding = ShiguangSessionBinding("school", "模拟学校", "adapter", "测试适配", "test.js",
            "https://portal.example.edu/login", "https://portal.example.edu/timetable", 77)

        every { preferences.current() } returns ShiguangAutoSyncSettings(enabled = true)
        coEvery { preferences.recordSync(any(), any(), any()) } returns Unit
        coEvery { sessions.load() } returns binding
        coEvery { warehouse.load() } returns catalog
        coEvery { warehouse.script(catalog, adapter) } returns "测试脚本"
        coEvery { runner.fetch(any(), any()) } throws ShiguangNeedsUserActionException(
            "登录后未能返回绑定课表，请打开课表页面继续读取",
            retryable = true
        )

        fun worker(manual: Boolean, attempt: Int): ShiguangAutoSyncWorker {
            val parameters = mockk<WorkerParameters>(relaxed = true)
            every { parameters.inputData } returns Data.Builder().putBoolean("manual_run", manual).build()
            every { parameters.runAttemptCount } returns attempt
            return ShiguangAutoSyncWorker(context, parameters, warehouse, sessions, runner, store,
                preferences, scheduler, notifications, ShiguangAutoSyncRunCoordinator())
        }

        // 自动同步首次遇到可恢复导航失败：先重试，不立即暂停自动同步
        assertEquals(ListenableWorker.Result.retry(), worker(manual = false, attempt = 0).doWork())
        coVerify(exactly = 0) { preferences.recordSync(any(), any(), any()) }
        verify(exactly = 0) { scheduler.refresh() }

        // 第二次依然失败：记录待处理并暂停自动同步
        assertEquals(ListenableWorker.Result.success(), worker(manual = false, attempt = 1).doWork())
        coVerify(exactly = 1) {
            preferences.recordSync("登录后未能返回绑定课表，请打开课表页面继续读取", any(), true)
        }
        verify(exactly = 1) { scheduler.refresh() }

        // 手动同步直接反馈，不静默延后
        assertEquals(ListenableWorker.Result.success(), worker(manual = true, attempt = 0).doWork())
        coVerify(exactly = 2) {
            preferences.recordSync("登录后未能返回绑定课表，请打开课表页面继续读取", any(), true)
        }
    }

    private fun startupWorker(
        attempt: Int,
        preferences: ShiguangAutoSyncPreferences,
        sessions: ShiguangSessionStore,
        scheduler: ShiguangAutoSyncScheduler
    ): ShiguangAutoSyncWorker {
        val context = mockk<Context>(relaxed = true)
        val parameters = mockk<WorkerParameters>(relaxed = true)
        every { parameters.inputData } returns Data.Builder().putBoolean("startup_run", true).build()
        every { parameters.runAttemptCount } returns attempt
        return ShiguangAutoSyncWorker(
            context,
            parameters,
            mockk<ShiguangWarehouse>(),
            sessions,
            mockk<ShiguangBackgroundSessionRunner>(),
            mockk<TimetableTransferStore>(),
            preferences,
            scheduler,
            mockk<ShiguangSyncNotifications>(relaxed = true),
            ShiguangAutoSyncRunCoordinator()
        )
    }

    private fun missingBindingWorker(
        manual: Boolean,
        preferences: ShiguangAutoSyncPreferences,
        sessions: ShiguangSessionStore,
        scheduler: ShiguangAutoSyncScheduler
    ): ShiguangAutoSyncWorker {
        val context = mockk<Context>(relaxed = true)
        val parameters = mockk<WorkerParameters>(relaxed = true)
        every { parameters.inputData } returns Data.Builder().putBoolean("manual_run", manual).build()
        return ShiguangAutoSyncWorker(
            context,
            parameters,
            mockk<ShiguangWarehouse>(),
            sessions,
            mockk<ShiguangBackgroundSessionRunner>(),
            mockk<TimetableTransferStore>(),
            preferences,
            scheduler,
            mockk<ShiguangSyncNotifications>(relaxed = true),
            ShiguangAutoSyncRunCoordinator()
        )
    }
}
