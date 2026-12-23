package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.gson.Gson
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

/** 前台和后台共用的页面就绪／登录流程，重定向经过登录地址时不提前中断。 */
internal class ShiguangPageNavigator(
    context: Context,
    private val binding: ShiguangSessionBinding?,
    private val loginUrl: String,
    private val onReady: (WebView) -> Unit,
    private val onNeedsUserAction: (String) -> Unit,
    private val onFailure: (Exception) -> Unit,
    private val onNavigation: (String?) -> Unit = {},
    private val onLoading: (Boolean) -> Unit = {},
    private val onRecoverableNavigationFailure: ((String) -> Unit)? = null
) : WebViewClient() {
    val startUrl = ShiguangNavigationUrls.startUrl(binding, loginUrl)
    private val handler = Handler(Looper.getMainLooper())
    private val probe = context.assets.open("shiguang/login.js").bufferedReader().use { it.readText() }
    private var generation = 0
    private var closed = false
    private var loginAttempted = false
    private var submittedAt = 0L
    private var pageFinishedAt = 0L
    private var startedUrl: String? = null
    private var lastProbeState: String? = null
    private var missedProbes = 0
    private var returnedToTimetable = false
    private var readyGeneration = -1
    private var pending: Runnable? = null
    private var lastActionMessage: String? = null

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.url.scheme !in setOf("http", "https")

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        if (closed) return
        generation++
        startedUrl = url
        missedProbes = 0
        cancelPending()
        onLoading(true)
        onNavigation(url)
    }

    override fun onPageFinished(view: WebView, url: String?) {
        if (closed || url.isNullOrBlank() || readyGeneration == generation) return
        if (url != view.url && url != startedUrl) return
        pageFinishedAt = SystemClock.elapsedRealtime()
        schedule(view, generation)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (!closed && request.isForMainFrame) {
            cancelPending()
            generation++
            onLoading(false)
            onFailure(IOException("教务系统页面加载失败（${error.errorCode}）"))
        }
    }

    fun close() {
        closed = true
        generation++
        cancelPending()
    }

    private fun schedule(view: WebView, document: Int) {
        cancelPending()
        pending = Runnable { inspect(view, document) }.also { handler.postDelayed(it, POLL_MILLIS) }
    }

    private fun probePage(view: WebView, document: Int, payload: String, result: (String) -> Unit) {
        if (closed || generation != document || readyGeneration == document) return
        view.evaluateJavascript("($probe)($payload)") { raw ->
            if (closed || generation != document || readyGeneration == document) return@evaluateJavascript
            // WebView 在文档切换时可能返回 null。即使提交回调丢失，也只重新观察页面，不重复提交。
            val state = raw?.removeSurrounding("\"")
            if (state == null || state == "null" || state.isBlank() || state == "loading") {
                if (++missedProbes < MAX_PROBES) schedule(view, document)
                else {
                    onLoading(false)
                    onFailure(IOException("教务页面未能完成加载，请打开教务页面后重试"))
                }
                return@evaluateJavascript
            }
            missedProbes = 0
            result(state)
        }
    }

    private fun inspect(view: WebView, document: Int) {
        probePage(view, document, "null") { state ->
            val now = SystemClock.elapsedRealtime()
            val previousState = lastProbeState
            lastProbeState = state
            when (state) {
                "login" -> {
                    if (!loginAttempted && binding?.credentials != null) submitLogin(view, document)
                    else if (loginAttempted && now - submittedAt < LOGIN_RESULT_MILLIS) schedule(view, document)
                    else needsAction(view, document, if (loginAttempted) "自动登录未完成，请检查账号密码或完成教务验证"
                        else "教务登录态已失效，请登录后继续读取课表")
                }
                "challenge" -> needsAction(view, document, "请完成教务系统的验证码或动态验证")
                "ready" -> {
                    if (previousState == "login") {
                        // 单页应用提交登录后未触发新文档加载时，重新计算回调稳定窗口，避免抢先打断认证跳转。
                        pageFinishedAt = now
                    }
                    if (binding != null && !ShiguangNavigationUrls.isTimetable(binding, view.url)) {
                        // 先让学校的认证回调和延迟跳转完成，不能在 SSO 中间页运行适配或抢先打开裸课表地址。
                        if (now - pageFinishedAt < LOGIN_SETTLE_MILLIS) schedule(view, document)
                        else if (!returnedToTimetable) {
                            returnedToTimetable = true
                            view.loadUrl(ShiguangNavigationUrls.cleanPageUrl(binding.pageUrl))
                        } else needsAction(
                            view,
                            document,
                            "登录后未能返回绑定课表，请打开课表页面继续读取",
                            recoverableNavigation = true
                        )
                    } else {
                        lastActionMessage = null
                        readyGeneration = document
                        onLoading(false)
                        onReady(view)
                    }
                }
                else -> needsAction(view, document, "无法识别教务页面，请打开课表后手动读取")
            }
        }
    }

    private fun submitLogin(view: WebView, document: Int) {
        val credentials = binding?.credentials ?: return
        val loginPage = loginUrl.toHttpUrlOrNull()
        if (loginPage?.scheme != "https") {
            needsAction(view, document, "教务登录未使用 HTTPS，请在页面中手动完成登录")
            return
        }
        if (!ShiguangNavigationUrls.canSubmitCredentials(loginUrl, view.url)) {
            needsAction(view, document, "登录页面已跳转到其他认证网址，请在页面中完成登录")
            return
        }
        val origin = loginPage.newBuilder().encodedPath("/").query(null).fragment(null)
            .build().toString().trimEnd('/')
        val payload = Gson().toJson(mapOf("origin" to origin,
            "username" to credentials.username, "password" to credentials.password))
        // 提交前标记，表单立即跳转也不会再次尝试相同密码；同时重置回跳机会，避免登录前的中间页消耗掉唯一回跳。
        loginAttempted = true
        returnedToTimetable = false
        submittedAt = SystemClock.elapsedRealtime()
        pageFinishedAt = submittedAt
        probePage(view, document, payload) { state ->
            when (state) {
                "submitted", "ready" -> schedule(view, document)
                "challenge" -> needsAction(view, document, "请完成教务系统的验证码或动态验证")
                "untrusted" -> needsAction(view, document, "登录表单使用了其他认证网址，请在页面中完成登录")
                else -> needsAction(view, document, "无法自动识别此登录表单，请在页面中完成登录")
            }
        }
    }

    private fun needsAction(
        view: WebView,
        document: Int,
        message: String,
        recoverableNavigation: Boolean = false
    ) {
        onLoading(false)
        if (lastActionMessage != message) {
            lastActionMessage = message
            if (recoverableNavigation && onRecoverableNavigationFailure != null) {
                onRecoverableNavigationFailure.invoke(message)
            } else {
                onNeedsUserAction(message)
            }
        }
        // 前台允许用户完成登录后继续；后台由调用者关闭并释放 WebView。
        if (!closed) schedule(view, document)
    }

    private fun cancelPending() {
        pending?.let(handler::removeCallbacks)
        pending = null
    }

    private companion object {
        const val POLL_MILLIS = 500L
        const val MAX_PROBES = 12
        const val LOGIN_SETTLE_MILLIS = 3_000L
        const val LOGIN_RESULT_MILLIS = 10_000L
    }
}
