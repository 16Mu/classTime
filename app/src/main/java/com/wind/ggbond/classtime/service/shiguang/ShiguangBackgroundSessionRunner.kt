package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

internal data class ShiguangFetchResult(
    val transfer: TimetableTransfer,
    val pageUrl: String,
    val promptAnswers: List<ShiguangPromptAnswer>
)

internal class ShiguangNeedsUserActionException(
    message: String,
    val retryable: Boolean = false
) : IOException(message)

@Singleton
internal class ShiguangBackgroundSessionRunner @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val fetchMutex = Mutex()

    suspend fun fetch(binding: ShiguangSessionBinding, script: String): ShiguangFetchResult =
        fetchMutex.withLock { fetchLocked(binding, script) }

    private suspend fun fetchLocked(binding: ShiguangSessionBinding, script: String): ShiguangFetchResult {
        val target = Uri.parse(binding.pageUrl)
        require(target.scheme in setOf("http", "https") && !target.host.isNullOrBlank()) {
            "首次导入的教务页面地址无效，请重新导入课表"
        }
        return withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val handler = Handler(Looper.getMainLooper())
                var webView: WebView? = null
                var session: ShiguangWebSession? = null
                var navigator: ShiguangPageNavigator? = null
                var promptAnswers = emptyList<ShiguangPromptAnswer>()
                var started = false
                var finished = false
                var cleanup: () -> Unit = {}

                fun fail(error: Exception) {
                    if (finished) return
                    finished = true
                    cleanup()
                    if (continuation.isActive) continuation.resumeWith(Result.failure(error))
                }

                fun succeed(transfer: TimetableTransfer) {
                    if (finished) return
                    ShiguangWebSessionIsolation.flushCookies(webView)
                    finished = true
                    val currentUrl = ShiguangNavigationUrls.cleanPageUrl(webView?.url ?: binding.pageUrl)
                    cleanup()
                    if (continuation.isActive) continuation.resume(ShiguangFetchResult(transfer, currentUrl, promptAnswers))
                }

                val timeout = Runnable { fail(IOException("教务系统响应超时，请检查网络后重试")) }
                cleanup = {
                    handler.removeCallbacks(timeout)
                    navigator?.close()
                    session?.clear()
                    webView?.let { view ->
                        ShiguangWebSessionIsolation.flushCookies(view)
                        runCatching { view.webChromeClient = null }
                        runCatching { view.webViewClient = WebViewClient() }
                        runCatching { view.stopLoading() }
                        runCatching { view.destroy() }
                    }
                    webView = null
                }

                try {
                    session = ShiguangWebSession(
                        schoolName = binding.schoolName,
                        onPrompt = { prompt ->
                            if (prompt != null) fail(ShiguangNeedsUserActionException(
                                "教务适配需要确认「${prompt.title.take(80)}」，请打开教务页面继续读取课表"
                            ))
                        },
                        onPreview = ::succeed,
                        onMessage = { message ->
                            if (message.contains("适配返回的数据过大") || message.contains("适配返回的数据无效")) {
                                fail(IOException(message))
                            }
                        },
                        onRunning = {},
                        onFailure = { message ->
                            fail(IOException("教务适配读取失败（$message）"))
                        },
                        replayAnswers = binding.promptAnswers.orEmpty(),
                        onAnswers = { promptAnswers = it }
                    )
                    navigator = ShiguangPageNavigator(
                        context = context,
                        binding = binding,
                        loginUrl = binding.loginUrl,
                        onReady = { view ->
                            if (!finished && !started) {
                                started = true
                                try { session?.run(view, script) }
                                catch (error: Exception) { fail(IOException("无法在教务页面运行课表适配", error)) }
                            }
                        },
                        onNeedsUserAction = { fail(ShiguangNeedsUserActionException(it)) },
                        onFailure = ::fail,
                        onNavigation = { started = false; session?.clear() },
                        onRecoverableNavigationFailure = {
                            fail(ShiguangNeedsUserActionException(it, retryable = true))
                        }
                    )
                    val createdView = WebView(context)
                    webView = createdView
                    continuation.invokeOnCancellation { handler.post { if (!finished) { finished = true; cleanup() } } }
                    handler.postDelayed(timeout, TIMEOUT_MILLIS)
                    ShiguangWebSessionIsolation.attachAndPrepare(
                        webView = createdView,
                        schoolId = binding.schoolId,
                        adapterId = binding.adapterId,
                        onConfigured = {
                            ShiguangWebViewConfig.configure(createdView, interactive = false)
                            createdView.webChromeClient = WebChromeClient()
                            createdView.webViewClient = requireNotNull(navigator)
                        },
                        onReadyToLoad = {
                            if (!finished && webView === createdView) {
                                ShiguangWebSessionIsolation.flushCookies(createdView)
                                createdView.loadUrl(requireNotNull(navigator).startUrl)
                            }
                        }
                    )
                } catch (error: Exception) {
                    fail(error)
                }
            }
        }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 90_000L
    }
}
