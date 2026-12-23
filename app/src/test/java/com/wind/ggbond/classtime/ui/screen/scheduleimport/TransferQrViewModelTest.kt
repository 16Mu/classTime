package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableQr
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore.ImportOptions
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TransferQrViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = mockk<TimetableTransferStore>()
    private val context = mockk<Context>()
    private val timetable = TimetableJson.decode("""{"schedule":{"name":"接收测试"},"courses":[{"name":"算法","weeks":[1,2],"slot":{"day":1,"startSection":1}}]}""")
    private val frames = TimetableQr.frames(timetable)
    @Before fun setup() {
        Dispatchers.setMain(dispatcher)
        coEvery { store.currentSchedule() } returns Schedule(id = 1, name = "当前学期")
    }
    @After fun cleanup() { Dispatchers.resetMain() }

    @Test fun `收齐仅预览确认后才保存且重复扫码不重复导入`() = runTest(dispatcher) {
        val vm = TransferImportViewModel(context, store)
        frames.forEach { vm.receiveQr(it); vm.busy.first { busy -> !busy } }
        assertEquals(timetable, vm.preview.value?.timetable)
        assertEquals(true, vm.preview.value?.newSchedule)
        coVerify(exactly = 0) { store.save(any(), any<ImportOptions>()) }
        coEvery { store.save(timetable, ImportOptions(false)) } returns 1
        vm.save(false)
        vm.busy.first { !it }
        assertNull(vm.preview.value)
        assertEquals(1, vm.importedCount.value)
        frames.forEach(vm::receiveQr)
        assertNull(vm.preview.value)
        coVerify(exactly = 1) { store.save(timetable, ImportOptions(false)) }
    }

    @Test fun `取消预览暂停接收直到用户重新扫描`() = runTest(dispatcher) {
        val vm = TransferImportViewModel(context, store)
        frames.forEach { vm.receiveQr(it); vm.busy.first { busy -> !busy } }
        vm.pauseQr()
        frames.forEach(vm::receiveQr)
        assertTrue(vm.qrPaused.value)
        assertNull(vm.preview.value)
        vm.resetQr()
        frames.forEach { vm.receiveQr(it); vm.busy.first { busy -> !busy } }
        assertEquals(timetable, vm.preview.value?.timetable)
        coVerify(exactly = 0) { store.save(any(), any<ImportOptions>()) }
    }

    @Test fun `保存失败保留预览可再次确认`() = runTest(dispatcher) {
        val vm = TransferImportViewModel(context, store)
        frames.forEach { vm.receiveQr(it); vm.busy.first { busy -> !busy } }
        coEvery { store.save(timetable, ImportOptions(true)) } throws IllegalStateException("保存失败测试")
        vm.save(true)
        vm.busy.first { !it }
        assertEquals(timetable, vm.preview.value?.timetable)
        assertNull(vm.importedCount.value)
        assertEquals("保存失败测试", vm.message.value)
        coEvery { store.save(timetable, ImportOptions(true)) } returns 1
        vm.save(true)
        vm.busy.first { !it }
        assertEquals(1, vm.importedCount.value)
    }

    @Test fun `粘贴导入沿用原路径且不依赖扫码权限`() = runTest(dispatcher) {
        val vm = TransferImportViewModel(context, store)
        vm.paste(TimetableJson.encode(timetable))
        vm.busy.first { !it }
        assertEquals(timetable, vm.preview.value?.timetable)
        assertEquals(TimetableQr.Progress(), vm.qrProgress.value)
    }

    @Test fun `无学期信息时仅有效课表默认合并且新建保存预览选择的日期`() = runTest(dispatcher) {
        val raw = TimetableJson.encode(timetable.copy(schedule = null))
        val vm = TransferImportViewModel(context, store)
        val today = LocalDate.now()
        vm.paste(raw)
        vm.busy.first { !it }
        assertEquals(false, vm.preview.value?.newSchedule)
        for (current in listOf(null, Schedule(name = "旧学期", startDate = today.minusWeeks(25)))) {
            coEvery { store.currentSchedule() } returns current
            vm.paste(raw)
            vm.busy.first { !it }
            assertEquals(true, vm.preview.value?.newSchedule)
        }
        val options = ImportOptions(true, newScheduleStart = today.minusWeeks(8))
        coEvery { store.save(timetable.copy(schedule = null), options) } returns 1
        vm.save(options)
        vm.busy.first { !it }
        assertEquals(1, vm.importedCount.value)
    }
}
