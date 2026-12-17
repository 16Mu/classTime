package com.wind.ggbond.classtime.service.shiguang

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.platform.app.InstrumentationRegistry
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class ShiguangPromptReplayTest {
    @Test
    fun 保存的输入不再满足当前校验时重新交给用户确认() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = CountDownLatch(1)
        val completed = CountDownLatch(1)
        val result = AtomicReference<TimetableTransfer>()
        val message = AtomicReference("")
        var confirmations = 0
        lateinit var view: WebView
        lateinit var session: ShiguangWebSession
        instrumentation.runOnMainSync {
            view = WebView(instrumentation.targetContext).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                        WebResourceResponse("text/html", "UTF-8", "<html>测试课表</html>".byteInputStream())
                    override fun onPageFinished(view: WebView, url: String?) { ready.countDown() }
                }
                loadUrl("https://schedule.example.invalid/")
            }
        }
        try {
            assertTrue(ready.await(15, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                session = ShiguangWebSession("模拟学校", onPrompt = { prompt ->
                    if (prompt != null) {
                        confirmations++
                        session.answer("新学期")
                    }
                }, onPreview = { result.set(it); completed.countDown() }, onMessage = message::set,
                    onRunning = {}, replayAnswers = listOf(
                        ShiguangPromptAnswer(ShiguangWebSession.Kind.Input, "课表名称", "请输入名称", "旧学期")))
                session.run(view, """
                    (async () => {
                        window.validTermName = value => value === '新学期' ? false : '名称已失效';
                        const bridge = window.shiguangBridgePromise;
                        const name = await bridge.showPrompt('课表名称', '请输入名称', '', 'validTermName');
                        await bridge.saveCourseConfig({name});
                        await bridge.saveImportedCourses([{name:'测试课程',weeks:[1],
                            slot:{day:1,startSection:1,endSection:2}}]);
                        window.shiguangBridge.notifyTaskCompletion();
                    })().catch(error => window.shiguangBridge.showToast(String(error)));
                """.trimIndent())
            }
            assertTrue("重新确认后应完成读取：${message.get()}", completed.await(15, TimeUnit.SECONDS))
            assertEquals(1, confirmations)
            assertEquals("新学期", result.get().schedule?.name)
        } finally {
            instrumentation.runOnMainSync { runCatching { session.clear() }; view.destroy() }
        }
    }

    @Test
    fun 首次导入记录的确认和输入在后台复用且仍执行输入校验() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ready = CountDownLatch(1)
        val firstDone = CountDownLatch(1)
        val replayDone = CountDownLatch(1)
        val recorded = AtomicReference<List<ShiguangPromptAnswer>>()
        val result = AtomicReference<TimetableTransfer>()
        val error = AtomicReference("")
        lateinit var view: WebView
        lateinit var session: ShiguangWebSession
        val script = """
            (async () => {
                const bridge = window.shiguangBridgePromise;
                if (!await bridge.showAlert('导入提示', '请确认读取当前课表', '继续')) return;
                const term = await bridge.showSingleSelection('选择学期', OPTIONS, 0);
                window.validTermName = value => value === '测试学期' ? false : '名称不符';
                const name = await bridge.showPrompt('课表名称', '请输入名称', '', 'validTermName');
                await bridge.saveCourseConfig({name});
                await bridge.saveImportedCourses([{name:'自动导入课程',weeks:[1],
                    slot:{day:term === EXPECTED ? 2 : 7,startSection:1,endSection:2}}]);
                window.shiguangBridge.notifyTaskCompletion();
            })().catch(error => window.shiguangBridge.showToast(String(error)));
        """.trimIndent()
        instrumentation.runOnMainSync {
            view = WebView(instrumentation.targetContext).apply {
                settings.javaScriptEnabled = true
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                        WebResourceResponse("text/html", "UTF-8", "<html>测试课表</html>".byteInputStream())
                    override fun onPageFinished(view: WebView, url: String?) { ready.countDown() }
                }
                loadUrl("https://schedule.example.invalid/")
            }
        }
        try {
            assertTrue(ready.await(15, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                session = ShiguangWebSession("模拟学校", onPrompt = { prompt ->
                    if (prompt != null) session.answer(when (prompt.kind) {
                        ShiguangWebSession.Kind.Alert -> true
                        ShiguangWebSession.Kind.Select -> 0
                        ShiguangWebSession.Kind.Input -> "测试学期"
                    })
                }, onPreview = { firstDone.countDown() }, onMessage = error::set, onRunning = {}, onAnswers = recorded::set)
                session.run(view, script.replace("OPTIONS", "['秋季','春季']").replace("EXPECTED", "0"))
            }
            assertTrue("首次导入应完成：${error.get()}", firstDone.await(15, TimeUnit.SECONDS))
            assertEquals(3, recorded.get().size)
            instrumentation.runOnMainSync {
                session = ShiguangWebSession("模拟学校", onPrompt = { prompt ->
                    if (prompt != null) { error.set("重复要求确认：${prompt.title}"); replayDone.countDown() }
                }, onPreview = { result.set(it); replayDone.countDown() }, onMessage = error::set,
                    onRunning = {}, replayAnswers = recorded.get())
                session.run(view, script.replace("OPTIONS", "['春季','秋季']").replace("EXPECTED", "1"))
            }
            assertTrue(replayDone.await(15, TimeUnit.SECONDS))
            assertNotNull("复用答案后应完成课表读取：${error.get()}", result.get())
            assertEquals("测试学期", result.get().schedule?.name)
            assertEquals(2, result.get().courses.single().slot.day)
        } finally {
            instrumentation.runOnMainSync { runCatching { session.clear() }; view.destroy() }
        }
    }
}
