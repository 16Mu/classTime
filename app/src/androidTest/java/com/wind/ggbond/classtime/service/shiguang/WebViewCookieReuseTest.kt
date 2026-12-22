package com.wind.ggbond.classtime.service.shiguang

import android.app.Activity
import android.content.Intent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceError
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wind.ggbond.classtime.service.shiguang.ShiguangBackgroundSessionRunner
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionBinding
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

class WebViewCookieReuseTest {
    @Test
    fun 已登录课表页面改写数组原型并短暂中断探针仍能自动读取() = runBlocking {
        LocalPortal(mutatePageCollections = true, interruptPageProbeOnce = true).use { portal ->
            val result = fetch(portal)
            assertEquals("页面改写内建数组和集合后仍应能执行同步脚本", "后台同步课程 0", result.transfer.courses.single().name)
            assertTrue("课表页面应先完成登录跳转再读取",
                portal.requests.indexOfFirst { it.contains("/timetable ") } >= 0)
        }
    }

    @Test
    fun interactiveLoginSessionRunsTheAdapterInAnUnattachedBackgroundWebView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val portal = LocalPortal(autoLoginOnVisit = false)
        val loginLoaded = CountDownLatch(1)
        val loginCompleted = CountDownLatch(1)
        val scheduleLoaded = CountDownLatch(1)
        val sessionName = portal.sessionName
        val loginUrl = "${portal.origin}/login"
        val timetableUrl = "${portal.origin}/timetable"
        val lastPage = AtomicReference("尚无页面回调")
        val pageStarted = AtomicReference("尚无页面启动回调")
        val webError = AtomicReference("无 WebView 错误")
        lateinit var activity: Activity
        lateinit var webView: WebView

        val launchIntent = instrumentation.targetContext.packageManager
            .getLaunchIntentForPackage(instrumentation.targetContext.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: error("无法启动测试宿主")
        activity = instrumentation.startActivitySync(launchIntent)
        instrumentation.runOnMainSync {
            webView = WebView(activity).apply {
                ShiguangWebSessionIsolation.attachAndPrepare(
                    webView = this,
                    schoolId = "test-school",
                    adapterId = "test-adapter",
                    onConfigured = {
                        ShiguangWebViewConfig.configure(this, interactive = true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = false

                            override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                pageStarted.set(url ?: "空 URL")
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                lastPage.set(url ?: "空 URL")
                                when (url) {
                                    loginUrl -> loginLoaded.countDown()
                                    "${portal.origin}/home" -> loginCompleted.countDown()
                                    timetableUrl -> scheduleLoaded.countDown()
                                }
                            }

                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                error: WebResourceError
                            ) {
                                if (request.isForMainFrame) webError.set("${request.url}: ${error.errorCode} ${error.description}")
                            }
                        }
                        activity.setContentView(this)
                    },
                    onReadyToLoad = { loadUrl(loginUrl) }
                )
            }
        }

        try {
            assertTrue(
                "模拟教务登录页应加载完成；已启动=$pageStarted；页面=$lastPage；请求=${portal.lastRequest.get()}；错误=$webError",
                loginLoaded.await(15, TimeUnit.SECONDS)
            )
            // 显式模拟用户填写并点击登录，HTTP 页面不依赖保存账号自动提交。
            instrumentation.runOnMainSync {
                webView.evaluateJavascript("""
                    document.querySelector('[name="studentAccount"]').value = 'student001';
                    document.querySelector('[name="password"]').value = 'test-password';
                    document.querySelector('button[type="submit"]').click();
                """.trimIndent(), null)
            }
            assertTrue("HTTP 人工登录后应到达主页", loginCompleted.await(15, TimeUnit.SECONDS))
            assertEquals("人工登录应提交一次表单", 1, portal.loginSubmissions.get())
            instrumentation.runOnMainSync { webView.loadUrl(timetableUrl) }
            assertTrue("登录后的 WebView 应能读取课表", scheduleLoaded.await(15, TimeUnit.SECONDS))
            assertEquals("WebView 会话 Cookie 应能读取课表", "课表读取成功", portal.timetableResult.get())

            instrumentation.runOnMainSync {
                ShiguangWebSessionIsolation.flushCookies(webView)
                webView.stopLoading()
                webView.destroy()
                activity.finish()
            }

            val binding = ShiguangSessionBinding(
                schoolId = "test-school",
                schoolName = "模拟学校",
                adapterId = "test-adapter",
                adapterName = "模拟适配",
                scriptPath = "test.js",
                loginUrl = loginUrl,
                pageUrl = timetableUrl,
                scheduleId = 1
            )
            val adapterScript = """
                (async () => {
                    const authorization = await fetch('/whoami').then(response => response.text());
                    if (authorization !== 'authorized') {
                        await window.shiguangBridgePromise.showPrompt('登录态验证失败', authorization, '');
                        return;
                    }
                    const bridge = window.shiguangBridgePromise;
                    await bridge.saveImportedCourses([{
                        name: '后台同步课程', weeks: [1, 3, 5],
                        slot: {day: 2, startSection: 1, endSection: 2},
                        details: {teacher: '测试教师', location: 'A101'},
                        extras: {courseCode: 'TEST-101'}
                    }]);
                    window.shiguangBridge.notifyTaskCompletion();
                })().catch(error => window.shiguangBridgePromise.showPrompt('适配执行失败', String(error), ''));
            """.trimIndent()
            val fetched = runBlocking {
                ShiguangBackgroundSessionRunner(instrumentation.targetContext.applicationContext)
                    .fetch(binding, adapterScript)
            }
            assertEquals("后台 WebView 应沿用用户登录态", "authorized", portal.identityResult.get())
            assertEquals("后台应通过现有适配桥解析课程", "后台同步课程", fetched.transfer.courses.single().name)
            assertEquals("测试教师", fetched.transfer.courses.single().details?.teacher)
            assertEquals("后台应复用 Cookie，不应重新提交登录表单", 1, portal.loginSubmissions.get())
        } finally {
            instrumentation.runOnMainSync {
                runCatching { webView.stopLoading(); webView.destroy() }
                ShiguangWebSessionIsolation.cookieManagerForSession(
                    instrumentation.targetContext,
                    "test-school",
                    "test-adapter"
                ).apply {
                    setCookie(portal.origin, "$sessionName=; Path=/; Max-Age=0")
                    flush()
                }
            }
            instrumentation.runOnMainSync { activity.finish() }
            portal.close()
        }
    }

    @Test
    fun HTTP登录页不自动填入保存的账号密码() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        LocalPortal(autoLoginOnVisit = false).use { portal ->
            val paused = CountDownLatch(1)
            val inspected = CountDownLatch(1)
            val message = AtomicReference("")
            val failure = AtomicReference("")
            val fields = AtomicReference("")
            val binding = ShiguangSessionBinding("test-school", "模拟学校", "test-adapter", "测试适配", "test.js",
                portal.loginUrl, portal.timetableUrl, 1,
                credentials = ShiguangLoginCredentials("student001", "test-password"))
            lateinit var view: WebView
            lateinit var navigator: ShiguangPageNavigator
            instrumentation.runOnMainSync {
                navigator = ShiguangPageNavigator(instrumentation.targetContext, binding, portal.loginUrl,
                    onReady = { failure.set("未登录时不应运行课表适配"); paused.countDown() },
                    onNeedsUserAction = { message.set(it); paused.countDown() },
                    onFailure = { failure.set(it.toString()); paused.countDown() })
                view = WebView(instrumentation.targetContext).apply {
                    settings.javaScriptEnabled = true
                    webViewClient = navigator
                    loadUrl(navigator.startUrl)
                }
            }
            try {
                assertTrue("HTTP 登录应交由用户处理：${portal.requests}", paused.await(15, TimeUnit.SECONDS))
                assertEquals("页面应正常加载并停在登录表单", "", failure.get())
                assertTrue("应说明需要 HTTPS 或人工登录：${message.get()}", message.get().contains("未使用 HTTPS"))
                instrumentation.runOnMainSync {
                    view.evaluateJavascript("""
                        [document.querySelector('[name="studentAccount"]').value,
                         document.querySelector('[name="password"]').value]
                    """.trimIndent()) { fields.set(it); inspected.countDown() }
                }
                assertTrue("应能检查 HTTP 表单的实际字段值", inspected.await(5, TimeUnit.SECONDS))
                assertEquals("保存的账号和密码均不得填入 HTTP 表单", "[\"\",\"\"]", fields.get())
                assertEquals("HTTP 登录表单不得自动提交", 0, portal.loginSubmissions.get())
            } finally {
                instrumentation.runOnMainSync { navigator.close(); view.stopLoading(); view.destroy() }
            }
        }
    }

    @Test
    fun expiredSessionRedirectToConfiguredLoginRouteRequiresUserAction() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val portal = LocalPortal(autoLoginOnVisit = false)
        try {
            val binding = ShiguangSessionBinding(
                schoolId = "test-school",
                schoolName = "模拟学校",
                adapterId = "test-adapter",
                adapterName = "模拟适配",
                scriptPath = "test.js",
                loginUrl = "${portal.origin}/login",
                pageUrl = "${portal.origin}/timetable",
                scheduleId = 1
            )
            val error = runCatching {
                ShiguangBackgroundSessionRunner(instrumentation.targetContext.applicationContext)
                    .fetch(binding, "window.shiguangBridge.notifyTaskCompletion();")
            }.exceptionOrNull()

            assertTrue("登录跳转应标记为需要用户重新登录：$error", error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("登录态已失效"))
            assertTrue("应先请求课表，再跟随重定向到登录页", portal.requests.any { it.contains("/login?next=%2Ftimetable") })
        } finally {
            portal.close()
        }
    }

    @Test
    fun 已登录的认证入口自动跳转时不提前暂停() = runBlocking {
        LocalPortal(redirectLogin = true).use { portal ->
            val result = fetch(portal)
            assertEquals("后台同步课程 0", result.transfer.courses.single().name)
            assertTrue(portal.requests.any { it.contains("/home ") })
            assertEquals("${portal.origin}/timetable", result.pageUrl)
        }
    }

    @Test
    fun 失效会话用已保存账号登录并从主页返回课表() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, secure = true).use { portal ->
            val result = fetch(portal, credentials = ShiguangLoginCredentials("student001", "test-password"))
            assertEquals("后台同步课程 0", result.transfer.courses.single().name)
            assertEquals("${portal.origin}/timetable", result.pageUrl)
            assertEquals(1, portal.loginSubmissions.get())
            val home = portal.requests.indexOfFirst { it.contains("/home ") }
            val timetable = portal.requests.indexOfLast { it.contains("/timetable ") }
            assertTrue("登录落在主页后应重新打开课表", home >= 0 && timetable > home)
        }
    }

    @Test
    fun 验证码交给用户且不反复提交账号() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, challenge = true, secure = true).use { portal ->
            val error = runCatching { fetch(portal, ShiguangLoginCredentials("student001", "test-password")) }.exceptionOrNull()
            assertTrue("应提示完成验证码：$error", error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("验证码"))
            assertEquals(0, portal.loginSubmissions.get())
        }
    }

    @Test
    fun 密码错误只尝试一次并给出可恢复提示() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, secure = true).use { portal ->
            val error = runCatching { fetch(portal, ShiguangLoginCredentials("student001", "wrong-password")) }.exceptionOrNull()
            assertTrue("密码错误应转人工处理：$error", error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("账号密码"))
            assertEquals(1, portal.loginSubmissions.get())
        }
    }

    @Test
    fun 登录表单跨域时不发送保存的密码() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, externalSubmit = true, secure = true).use { portal ->
            val error = runCatching { fetch(portal, ShiguangLoginCredentials("student001", "test-password")) }.exceptionOrNull()
            assertTrue(error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("其他认证网址"))
            assertEquals(0, portal.loginSubmissions.get())
        }
    }

    @Test
    fun 登录按钮覆盖提交地址为其他域名时不填写密码() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, externalSubmitButton = true, secure = true).use { portal ->
            val error = runCatching { fetch(portal, ShiguangLoginCredentials("student001", "test-password")) }.exceptionOrNull()
            assertTrue(error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("其他认证网址"))
            assertEquals(0, portal.loginSubmissions.get())
        }
    }

    @Test
    fun 后台立即同步复用成功导入的普通提示而不暂停() = runBlocking {
        LocalPortal().use { portal ->
            val binding = ShiguangSessionBinding("test-school", "模拟学校", "test-adapter", "测试适配", "test.js",
                "${portal.origin}/login", "${portal.origin}/timetable", 1, promptAnswers = listOf(
                    ShiguangPromptAnswer(ShiguangWebSession.Kind.Alert, "导入提示", "读取当前课表", "true"),
                    ShiguangPromptAnswer(ShiguangWebSession.Kind.Select, "选择学期", "", "秋季"),
                    ShiguangPromptAnswer(ShiguangWebSession.Kind.Input, "课表名称", "请输入名称", "秋季课表")))
            val result = ShiguangBackgroundSessionRunner(InstrumentationRegistry.getInstrumentation().targetContext)
                .fetch(binding, """
                    (async () => {
                        const bridge = window.shiguangBridgePromise;
                        if (!await bridge.showAlert('导入提示', '读取当前课表', '继续')) return;
                        const term = await bridge.showSingleSelection('选择学期', ['春季','秋季'], 0);
                        window.validTermName = value => value === '秋季课表' ? false : '名称不符';
                        const name = await bridge.showPrompt('课表名称', '请输入名称', '', 'validTermName');
                        await bridge.saveCourseConfig({name});
                        await bridge.saveImportedCourses([{name:'最新教务课程',weeks:[1,3,5],
                            slot:{day:term === 1 ? 3 : 7,startSection:1,endSection:2}}]);
                        window.shiguangBridge.notifyTaskCompletion();
                    })();
                """.trimIndent())
            assertEquals("最新教务课程", result.transfer.courses.single().name)
            assertEquals(3, result.transfer.courses.single().slot.day)
            assertEquals("秋季课表", result.transfer.schedule?.name)
            assertEquals(binding.promptAnswers, result.promptAnswers)
        }
    }

    @Test
    fun 连续十次更新中会话反复失效仍能自动登录并取得新课表() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, secure = true).use { portal ->
            repeat(10) { iteration ->
                portal.revision.set(iteration)
                if (iteration == 3 || iteration == 6) portal.expireSession()
                val result = fetch(portal, ShiguangLoginCredentials("student001", "test-password"))
                assertEquals("第 ${iteration + 1} 次应读取本次最新课程", "后台同步课程 $iteration", result.transfer.courses.single().name)
            }
            assertEquals("首次登录及两次过期恢复各提交一次", 3, portal.loginSubmissions.get())
        }
    }

    @Test
    fun 已有认证会话先访问完整回调链接且不提交密码() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, callbackLogin = true).use { portal ->
            seedAuthentication(portal)
            val result = fetch(portal)
            assertEquals(portal.timetableUrl, result.pageUrl)
            assertEquals(0, portal.loginSubmissions.get())
            assertCallbackSequence(portal)
        }
    }

    @Test
    fun 失效登录保留嵌套service参数并返回带片段的课表() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, callbackLogin = true, secure = true).use { portal ->
            val result = fetch(portal, ShiguangLoginCredentials("student001", "test-password"))
            assertEquals(portal.timetableUrl, result.pageUrl)
            assertEquals(1, portal.loginSubmissions.get())
            assertEquals(listOf(portal.callbackUrl), portal.submittedServices.toList())
            assertCallbackSequence(portal)
        }
    }

    @Test
    fun 前台绑定入口沿用相同的完整回调导航规则() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        LocalPortal(autoLoginOnVisit = false, callbackLogin = true).use { portal ->
            seedAuthentication(portal)
            val ready = CountDownLatch(1)
            val actualUrl = AtomicReference("")
            val error = AtomicReference("")
            val binding = ShiguangSessionBinding("test-school", "模拟学校", "test-adapter", "测试适配", "test.js",
                portal.loginUrl, portal.timetableUrl, 1)
            lateinit var view: WebView
            lateinit var navigator: ShiguangPageNavigator
            instrumentation.runOnMainSync {
                navigator = ShiguangPageNavigator(instrumentation.targetContext, binding, portal.loginUrl,
                    onReady = { actualUrl.set(it.url); ready.countDown() },
                    onNeedsUserAction = { error.set(it); ready.countDown() },
                    onFailure = { error.set(it.message); ready.countDown() })
                view = WebView(instrumentation.targetContext).apply {
                    ShiguangWebSessionIsolation.attachAndPrepare(
                        webView = this,
                        schoolId = binding.schoolId,
                        adapterId = binding.adapterId,
                        onConfigured = {
                            ShiguangWebViewConfig.configure(this, interactive = true)
                            webViewClient = navigator
                        },
                        onReadyToLoad = { loadUrl(navigator.startUrl) }
                    )
                }
            }
            try {
                assertTrue("前台回调应完成：${portal.requests}", ready.await(20, TimeUnit.SECONDS))
                assertEquals("前台不应要求人工操作", "", error.get())
                assertEquals(portal.timetableUrl, actualUrl.get())
                assertCallbackSequence(portal)
            } finally {
                instrumentation.runOnMainSync { navigator.close(); view.stopLoading(); view.destroy() }
            }
        }
    }

    @Test
    fun 回调落在主页后使用完整绑定课表定位() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, callbackLogin = true, callbackToHome = true).use { portal ->
            seedAuthentication(portal)
            val result = fetch(portal)
            assertEquals(portal.timetableUrl, result.pageUrl)
            assertCallbackSequence(portal)
            assertTrue(portal.requests.any { it.contains("/home ") })
        }
    }

    @Test
    fun 回调和绑定课表均失效时不在其他页面执行适配() = runBlocking {
        LocalPortal(autoLoginOnVisit = false, callbackLogin = true, brokenCallback = true).use { portal ->
            seedAuthentication(portal)
            val error = runCatching { fetch(portal) }.exceptionOrNull()
            assertTrue("错误页面应交由用户恢复：$error", error is ShiguangNeedsUserActionException)
            assertTrue(error?.message.orEmpty().contains("未能返回绑定课表"))
            assertTrue("其他页面不得运行课程适配", portal.requests.none { it.contains("/revision ") })
            assertEquals(1, portal.requests.count { it.contains("/timetable?") })
        }
    }

    @Test
    fun 切换学校后Cookie完全隔离且不串用登录态() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext.applicationContext
        val schoolA = "isolation-school-a-${UUID.randomUUID().toString().take(8)}"
        val schoolB = "isolation-school-b-${UUID.randomUUID().toString().take(8)}"
        LocalPortal(autoLoginOnVisit = true).use { portal ->
            try {
                fun loadPageText(schoolId: String, adapterId: String, targetUrl: String): String {
                    val done = CountDownLatch(1)
                    val bodyRef = AtomicReference("")
                    lateinit var view: WebView
                    instrumentation.runOnMainSync {
                        view = WebView(context)
                        ShiguangWebSessionIsolation.attachAndPrepare(
                            webView = view,
                            schoolId = schoolId,
                            adapterId = adapterId,
                            onConfigured = {
                                ShiguangWebViewConfig.configure(view, interactive = false)
                                view.webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(v: WebView, url: String?) {
                                        if (url == targetUrl) {
                                            ShiguangWebSessionIsolation.flushCookies(v)
                                            v.evaluateJavascript("document.body.innerText.trim()") { raw ->
                                                bodyRef.set(raw?.removeSurrounding("\"").orEmpty())
                                                done.countDown()
                                            }
                                        }
                                    }
                                }
                            },
                            onReadyToLoad = { view.loadUrl(targetUrl) }
                        )
                    }
                    try {
                        assertTrue("页面 $targetUrl 应在超时前完成加载", done.await(15, TimeUnit.SECONDS))
                        return bodyRef.get()
                    } finally {
                        instrumentation.runOnMainSync {
                            runCatching { view.stopLoading(); view.destroy() }
                        }
                    }
                }

                // 学校 A 访问登录入口后写入认证 Cookie
                loadPageText(schoolA, "adapter-a", "${portal.origin}/login")
                assertEquals("学校 A 应持有自身登录 Cookie", "authorized", loadPageText(schoolA, "adapter-a", "${portal.origin}/whoami"))
                assertEquals("切换到学校 B 时绝对不得携带学校 A 的 Cookie", "unauthorized", loadPageText(schoolB, "adapter-b", "${portal.origin}/whoami"))
                if (ShiguangWebSessionIsolation.isMultiProfileSupported()) {
                    assertEquals(
                        "支持 Multi-Profile 时切回学校 A 仍应保留独立登录态",
                        "authorized",
                        loadPageText(schoolA, "adapter-a", "${portal.origin}/whoami")
                    )
                }
            } finally {
                ShiguangWebSessionIsolation.clearSession(context, schoolA, "adapter-a")
                ShiguangWebSessionIsolation.clearSession(context, schoolB, "adapter-b")
            }
        }
    }

    @Test
    fun 教务导入WebView启用宽视口自适应缩放多窗口和全屏布局() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val popupRedirected = CountDownLatch(1)
        val loadedUrl = AtomicReference("")
        lateinit var view: WebView
        lateinit var chromeClient: ShiguangWebViewConfig.InteractiveChromeClient

        LocalPortal(autoLoginOnVisit = false).use { portal ->
            instrumentation.runOnMainSync {
                chromeClient = ShiguangWebViewConfig.InteractiveChromeClient()
                view = WebView(context).apply {
                    ShiguangWebViewConfig.configure(this, interactive = true)
                    webChromeClient = chromeClient
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(v: WebView, url: String?) {
                            if (url == "${portal.origin}/home") {
                                loadedUrl.set(url)
                                popupRedirected.countDown()
                            } else if (url == "${portal.origin}/login") {
                                v.evaluateJavascript("window.open('${portal.origin}/home', '_blank');", null)
                            }
                        }
                    }
                }
                assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, view.layoutParams.width)
                assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, view.layoutParams.height)
                assertTrue(view.settings.useWideViewPort)
                assertTrue(view.settings.loadWithOverviewMode)
                assertTrue(view.settings.supportZoom())
                assertTrue(view.settings.builtInZoomControls)
                assertFalse(view.settings.displayZoomControls)
                assertTrue(view.settings.supportMultipleWindows())
                assertEquals(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE, view.settings.mixedContentMode)
                assertFalse(view.settings.allowFileAccess)
                assertFalse(view.settings.allowContentAccess)

                ShiguangWebViewConfig.applyUserAgent(view, desktopMode = true)
                assertTrue(view.settings.userAgentString.contains("Windows NT"))
                ShiguangWebViewConfig.applyUserAgent(view, desktopMode = false)
                assertFalse(view.settings.userAgentString.contains("Windows NT"))

                view.loadUrl("${portal.origin}/login")
            }
            try {
                assertTrue("window.open 弹窗链接应转发回当前 WebView 打开", popupRedirected.await(15, TimeUnit.SECONDS))
                assertEquals("${portal.origin}/home", loadedUrl.get())
            } finally {
                instrumentation.runOnMainSync {
                    chromeClient.close()
                    view.stopLoading()
                    view.destroy()
                }
            }
        }
    }

    private fun seedAuthentication(
        portal: LocalPortal,
        schoolId: String = "test-school",
        adapterId: String = "test-adapter"
    ) {
        val ready = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val cookieManager = ShiguangWebSessionIsolation.cookieManagerForSession(
                InstrumentationRegistry.getInstrumentation().targetContext,
                schoolId,
                adapterId
            )
            cookieManager.setAcceptCookie(true)
            cookieManager.setCookie(
                portal.authenticationOrigin,
                "${portal.sessionName}=${portal.sessionValue}; Path=/; HttpOnly; SameSite=Lax"
            ) {
                cookieManager.flush()
                ready.countDown()
            }
        }
        assertTrue("模拟认证会话应保存成功", ready.await(5, TimeUnit.SECONDS))
    }

    private fun assertCallbackSequence(portal: LocalPortal) {
        val requests = portal.requests
        assertEquals("必须先打开带返回目标的认证链接", "GET /login?service=${portal.encode(portal.callbackUrl)} HTTP/1.1", requests.first())
        val callback = requests.indexOfFirst { it.contains("/sso/callback?") }
        val complete = requests.indexOfFirst { it.contains("/sso/complete?") }
        val timetable = requests.indexOfFirst { it.contains("/timetable?") }
        assertTrue("不得打断延迟的 SSO 回调：$requests", callback >= 0 && complete > callback && timetable > complete)
    }

    private suspend fun fetch(portal: LocalPortal, credentials: ShiguangLoginCredentials? = null): ShiguangFetchResult {
        val binding = ShiguangSessionBinding("test-school", "模拟学校", "test-adapter", "模拟适配", "test.js",
            portal.loginUrl, portal.timetableUrl, 1, credentials = credentials)
        return ShiguangBackgroundSessionRunner(InstrumentationRegistry.getInstrumentation().targetContext)
            .fetch(binding, """
                (async () => {
                    const version = await fetch('/revision').then(response => response.text());
                    await window.shiguangBridgePromise.saveImportedCourses([{
                        name:'后台同步课程 ' + version, weeks:[1,3,5],
                        slot:{day:2,startSection:1,endSection:2}
                    }]);
                    window.shiguangBridge.notifyTaskCompletion();
                })();
            """.trimIndent())
    }

    private class LocalPortal(
        private val autoLoginOnVisit: Boolean = true,
        private val redirectLogin: Boolean = false,
        private val challenge: Boolean = false,
        private val externalSubmit: Boolean = false,
        private val externalSubmitButton: Boolean = false,
        private val callbackLogin: Boolean = false,
        private val callbackToHome: Boolean = false,
        private val brokenCallback: Boolean = false,
        private val mutatePageCollections: Boolean = false,
        private val interruptPageProbeOnce: Boolean = false,
        private val secure: Boolean = false
    ) : Closeable {
        val sessionName = "ct_session_${UUID.randomUUID().toString().replace("-", "")}"
        @Volatile var sessionValue = UUID.randomUUID().toString()
            private set
        val timetableResult = AtomicReference("尚未读取")
        val identityResult = AtomicReference("尚未检查")
        val lastRequest = AtomicReference("尚无请求")
        val requests = CopyOnWriteArrayList<String>()
        val loginSubmissions = AtomicInteger(0)
        val submittedServices = CopyOnWriteArrayList<String>()
        val revision = AtomicInteger(0)
        private val running = AtomicBoolean(true)
        private val server = createServer()
        val origin = "${if (secure) "https" else "http"}://127.0.0.1:${server.localPort}"
        val authenticationOrigin = if (callbackLogin) origin.replace("127.0.0.1", "localhost") else origin
        private val target = "/timetable?term=autumn&layout=default#/week/3"
        val timetableUrl = origin + if (callbackLogin) target else "/timetable"
        val callbackUrl = "$origin/sso/callback?target=${encode(target)}"
        val loginUrl = if (callbackLogin) "$authenticationOrigin/login?service=${encode(callbackUrl)}#continue" else "$origin/login"
        private val thread = Thread(::serve).apply {
            name = "class-time-cookie-test-portal"
            isDaemon = true
            start()
        }

        private fun createServer(): ServerSocket {
            val address = InetAddress.getByName("127.0.0.1")
            if (!secure) return ServerSocket(0, 8, address)
            val password = "classtime-test-only".toCharArray()
            val keyStore = KeyStore.getInstance("PKCS12").apply {
                InstrumentationRegistry.getInstrumentation().context.assets
                    .open("shiguang-test-tls/localhost.p12").use { load(it, password) }
            }
            val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
                init(keyStore, password)
            }
            // WebView 仍执行正常的证书链和主机名校验，测试 CA 由 debug 资源显式信任。
            val tls = SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
            return tls.serverSocketFactory.createServerSocket(0, 8, address)
        }

        private fun serve() {
            while (running.get()) {
                try {
                    server.accept().use(::respond)
                } catch (_: SocketException) {
                    if (running.get()) throw AssertionError("本地测试教务服务意外关闭")
                } catch (error: Exception) {
                    if (running.get()) throw AssertionError("本地测试教务请求失败", error)
                }
            }
        }

        private fun respond(socket: Socket) {
            socket.soTimeout = 5_000
            val reader = socket.getInputStream().bufferedReader(StandardCharsets.US_ASCII)
            val requestLine = reader.readLine().orEmpty()
            lastRequest.set(requestLine)
            requests.add(requestLine)
            val path = requestLine.split(' ').getOrNull(1).orEmpty()
            val route = path.substringBefore('?')
            val query = path.substringAfter('?', "").split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            var cookie = ""
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.substringBefore(':').equals("Cookie", ignoreCase = true)) {
                    cookie = line.substringAfter(':').trim()
                }
                if (line.substringBefore(':').equals("Content-Length", ignoreCase = true)) {
                    contentLength = line.substringAfter(':').trim().toInt()
                }
            }
            val content = CharArray(contentLength)
            var received = 0
            while (received < contentLength) {
                val count = reader.read(content, received, contentLength - received)
                if (count < 0) break
                received += count
            }
            val values = String(content).split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            val submitted = route == "/authenticate"
            if (submitted) {
                loginSubmissions.incrementAndGet()
                values["service"]?.let(submittedServices::add)
            }
            val loginSuccess = submitted && values["studentAccount"] == "student001" && values["password"] == "test-password"
            val isLogin = route == "/login" && autoLoginOnVisit
            val authenticated = cookie.split(';').any { it.trim() == "$sessionName=$sessionValue" }
            val redirectToLogin = route == "/timetable" && !authenticated
            val location = when {
                callbackLogin && route == "/login" && authenticated -> query["service"]
                callbackLogin && loginSuccess -> values["service"] ?: "$origin/home"
                route == "/sso/complete" -> when {
                    brokenCallback -> "$origin/changed"
                    callbackToHome -> "$origin/home"
                    else -> origin + query.getValue("target")
                }
                callbackLogin && route == "/timetable" && brokenCallback -> "$origin/changed"
                redirectToLogin -> "$origin/login?next=%2Ftimetable"
                loginSuccess -> "$origin/home"
                else -> null
            }
            val body = when (route) {
                "/timetable" -> when {
                    !authenticated -> "请重新登录"
                    !mutatePageCollections && !interruptPageProbeOnce -> "课表读取成功"
                    else -> """<!doctype html><meta charset="utf-8"><title>教务课表</title>
                        <script>
                            ${if (mutatePageCollections) "Array.prototype.find = undefined; NodeList.prototype[Symbol.iterator] = undefined;" else ""}
                            ${if (interruptPageProbeOnce) "const query=document.querySelectorAll.bind(document);let pendingProbe=true;document.querySelectorAll=function(selector){if(pendingProbe){pendingProbe=false;throw new Error('页面正在更新')}return query(selector)};" else ""}
                        </script><p>课表读取成功</p>""".trimIndent()
                }
                "/whoami" -> if (authenticated) "authorized" else "unauthorized"
                "/revision" -> revision.get().toString()
                "/home" -> "<!doctype html><meta charset=\"utf-8\"><title>学生主页</title><p>请在菜单中选择课表</p>"
                "/sso/callback" -> """<!doctype html><meta charset="utf-8"><title>认证回调</title>
                    <script>setTimeout(() => location.replace('/sso/complete?target=${encode(query.getValue("target"))}'), 1200)</script>"""
                "/changed" -> "<!doctype html><meta charset=\"utf-8\"><title>入口已变更</title>请联系教务管理员"
                else -> when {
                    redirectLogin -> "<!doctype html><meta charset=\"utf-8\"><script>setTimeout(() => location.href='/home', 800)</script>"
                    autoLoginOnVisit -> "<!doctype html><meta charset=\"utf-8\"><title>模拟教务登录</title><p>用户已在此页完成登录</p>"
                    else -> """<!doctype html><meta charset="utf-8"><title>教务登录</title>
                        <form method="post" action="${if (externalSubmit) origin.replace("127.0.0.1", "localhost") else ""}/authenticate">
                        <label>学号<input name="studentAccount" autocomplete="username"></label>
                        <label>密码<input name="password" type="password"></label>
                        ${if (callbackLogin) "<input type='hidden' name='service' value='${query["service"].orEmpty().replace("&", "&amp;")}' >" else ""}
                        ${if (challenge) "<input name='captcha' placeholder='验证码'>" else ""}
                        <button type="submit" ${if (externalSubmitButton) "formaction='${origin.replace("127.0.0.1", "localhost")}/authenticate'" else ""}>登录</button></form>""".trimIndent()
                }
            }
            if (path == "/timetable") timetableResult.set(body)
            if (path == "/whoami") identityResult.set(body)
            val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
            val output = socket.getOutputStream()
            val headers = buildString {
                append(if (location != null) "HTTP/1.1 302 Found\r\n" else "HTTP/1.1 200 OK\r\n")
                append("Content-Type: text/html; charset=utf-8\r\n")
                append("Content-Length: ${if (location != null) 0 else bodyBytes.size}\r\n")
                append("Cache-Control: no-store\r\n")
                append("Connection: close\r\n")
                if (location != null) append("Location: $location\r\n")
                if (isLogin || loginSuccess || route == "/sso/complete") append("Set-Cookie: $sessionName=$sessionValue; Path=/; HttpOnly; SameSite=Lax\r\n")
                append("\r\n")
            }
            output.write(headers.toByteArray(StandardCharsets.US_ASCII))
            if (location == null) output.write(bodyBytes)
            output.flush()
        }

        fun expireSession() { sessionValue = UUID.randomUUID().toString() }

        fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

        override fun close() {
            if (!running.compareAndSet(true, false)) return
            server.close()
            thread.join(2_000)
        }
    }
}
