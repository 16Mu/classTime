package com.wind.ggbond.classtime.service

import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.service.shiguang.ShiguangWebSession
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangLoginCredentials
import com.wind.ggbond.classtime.service.shiguang.ShiguangPromptAnswer
import com.wind.ggbond.classtime.service.shiguang.ShiguangWarehouse
import com.wind.ggbond.classtime.service.shiguang.WarehouseIndex
import com.google.protobuf.CodedOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

class ShiguangSessionTest {
    @Test
    fun 教务绑定元数据用本机密钥加密并可解除() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ShiguangSessionStore(context)
        val before = runCatching { store.load() }.getOrNull()
        val sample = ShiguangSessionBinding(
            schoolId = "test-school",
            schoolName = "模拟学校",
            adapterId = "test-adapter",
            adapterName = "测试适配",
            scriptPath = "resources/test.js",
            loginUrl = "https://portal.example.edu/login",
            pageUrl = "https://portal.example.edu/timetable",
            scheduleId = 77,
            sourceCourseIds = mapOf("code:test-101" to 77L),
            credentials = ShiguangLoginCredentials("test-student", "test-password-2026"),
            promptAnswers = listOf(ShiguangPromptAnswer(ShiguangWebSession.Kind.Select, "选择学期", "", "秋季"))
        )
        try {
            store.save(sample)
            val encryptedFile = File(context.noBackupFilesDir, "shiguang-session.enc").readBytes()
            assertFalse(encryptedFile.decodeToString().contains("test-school"))
            assertFalse(encryptedFile.decodeToString().contains("test-password-2026"))
            assertEquals(sample, store.load())
            store.update(sample) { it.copy(credentials = ShiguangLoginCredentials("test-student", "new-password")) }
            store.update(sample) { it.copy(pageUrl = "https://portal.example.edu/timetable?updated=1") }
            assertEquals("new-password", store.load()?.credentials?.password)
            assertTrue(store.load()?.pageUrl.orEmpty().endsWith("updated=1"))
            store.clear()
            assertNull(store.load())
            assertTrue("解除绑定后的同步不能恢复旧绑定", runCatching { store.update(sample) { sample } }.isFailure)
        } finally {
            if (before != null) store.save(before) else store.clear()
        }
    }

    @Test
    fun 内置适配目录可离线加载() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catalog = ShiguangWarehouse(context).load()
        assertTrue("学校目录不能为空", catalog.index.schools.isNotEmpty())
        assertTrue("学校应有可用适配", catalog.index.schools.all { it.adapters.isNotEmpty() })
        val callback = catalog.index.schools.single { it.id == "CQEPC" }.adapters.single().loginUrl
        assertTrue("CQEPC 应使用已登记的认证入口", callback.startsWith("https://auth.cqepc.edu.cn/cas/login?service="))
        assertTrue("回调应包含课表菜单参数", callback.endsWith("%3Fgnmkdm%3DN2151%26layout%3Ddefault"))
    }

    @Test
    fun 升级使用更新的随包目录且不覆盖比随包更新的已下载目录() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.filesDir, "shiguang-catalog.bin")
        val previous = file.takeIf { it.exists() }?.readBytes()
        val bundledBytes = context.assets.open("shiguang/school_index.pb").use { it.readBytes() }
        val bundled = WarehouseIndex.decode(bundledBytes)
        fun cached(version: String): ByteArray {
            val output = ByteArrayOutputStream()
            val stream = CodedOutputStream.newInstance(output)
            val input = com.google.protobuf.CodedInputStream.newInstance(bundledBytes)
            while (!input.isAtEnd) {
                val tag = input.readTag()
                if (tag == 18) {
                    input.readStringRequireUtf8()
                    stream.writeString(2, version)
                } else input.skipField(tag, stream)
            }
            stream.flush()
            return output.toByteArray()
        }
        fun writeCache(version: String) {
            DataOutputStream(file.outputStream()).use {
                it.writeUTF("1".repeat(40)); it.writeUTF("2".repeat(40)); it.writeUTF("测试缓存")
                it.write(cached(version))
            }
        }
        try {
            writeCache("TIME_20200101000000_001")
            val upgraded = ShiguangWarehouse(context).load()
            assertEquals(bundled.version, upgraded.index.version)
            assertEquals("随应用提供", upgraded.source)
            assertTrue(upgraded.index.schools.any { it.id == "CQEPC" })

            writeCache("TIME_20990101000000_001")
            val newer = ShiguangWarehouse(context).load()
            assertEquals("TIME_20990101000000_001", newer.index.version)
            assertEquals("测试缓存", newer.source)
        } finally {
            if (previous != null) file.writeBytes(previous) else file.delete()
        }
    }

    @Test
    fun 真实网页桥接交互保留课程和作息元数据() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = CountDownLatch(1)
        val complete = CountDownLatch(1)
        val draft = AtomicReference<TimetableTransfer>()
        val message = AtomicReference("")
        lateinit var view: WebView
        lateinit var session: ShiguangWebSession
        instrumentation.runOnMainSync {
            view = WebView(instrumentation.targetContext)
            view.settings.javaScriptEnabled = true
            view.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                    WebResourceResponse("text/html", "UTF-8", "<html><body>本地测试页面</body></html>".byteInputStream())

                override fun onPageFinished(view: WebView, url: String) {
                    if (url == "https://example.invalid/") ready.countDown()
                }
            }
            session = ShiguangWebSession(
                "测试学校",
                onPrompt = { prompt -> if (prompt != null) session.answer("测试学期") },
                onPreview = { draft.set(it); complete.countDown() },
                onMessage = { message.set(it) },
                onRunning = {}
            )
            view.loadUrl("https://example.invalid/")
        }
        try {
            assertTrue("本地网页应加载完成", ready.await(15, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                session.run(view, """
                    (async () => {
                        const bridge = window.shiguangBridgePromise;
                        const name = await bridge.showPrompt('课表名称', '输入名称', '');
                        await bridge.saveCourseConfig({name, semesterStartDate:'2026-12-07', semesterTotalWeeks:18});
                        await bridge.savePresetTimeSlots([{number:1,startTime:'09:00',endTime:'09:45'}]);
                        await bridge.saveComboSchedule({publicSchedules:[{startDate:'2026-12-07',endDate:'2026-12-13',
                            timeSlots:[{number:1,startTime:'10:00',endTime:'10:45'}]}]});
                        await bridge.saveImportedCourses([{name:'测试课程',weeks:[1,3,5],
                            slot:{day:2,startSection:1,endSection:1}}]);
                        window.shiguangBridge.notifyTaskCompletion();
                    })().catch(error => window.shiguangBridge.showToast(String(error)));
                """.trimIndent())
            }
            assertTrue("适配应完成，最近消息：${message.get()}", complete.await(20, TimeUnit.SECONDS))
            val result = draft.get()
            val schedule = requireNotNull(result.schedule)
            assertEquals("测试学期", schedule.name)
            assertEquals("测试学校", schedule.schoolName)
            assertEquals("2026-12-07", schedule.startDate)
            assertEquals(18, schedule.totalWeeks)
            assertEquals(listOf(1, 3, 5), result.courses.single().weeks)
            assertEquals("09:00", result.classTimes.single().startTime)
            assertEquals("10:00", result.datedTimeSlots.single().timeSlots.single().startTime)
        } finally {
            instrumentation.runOnMainSync { session.clear(); view.destroy() }
        }
    }
}
