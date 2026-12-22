package com.wind.ggbond.classtime.service.shiguang

import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.wind.ggbond.classtime.util.AppLogger

/**
 * 统一配置教务导入前台 WebView 与后台同步 WebView：
 * 1. 强制 MATCH_PARENT 布局参数，防止 Compose AndroidView 内 DOM 百分比高度或框架页塌陷成“中间一小块悬浮窗”；
 * 2. 启用宽视口、概览模式自适应缩放、双指缩放、混合内容兼容，解决传统 PC 端教务页被截断或四周空白的问题；
 * 3. 前台支持多窗口重定向回当前 WebView，并安全转发网页原生 alert/confirm，避免弹出页或认证页无响应。
 */
internal object ShiguangWebViewConfig {
    private const val TAG = "ShiguangWebViewConfig"
    private const val HEADLESS_WIDTH = 1080
    private const val HEADLESS_HEIGHT = 1920
    private const val POPUP_TIMEOUT_MS = 10_000L

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    fun configure(
        webView: WebView,
        interactive: Boolean,
        desktopMode: Boolean = false
    ) {
        if (interactive) {
            webView.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            webView.isFocusable = true
            webView.isFocusableInTouchMode = true
            webView.scrollBarStyle = View.SCROLLBARS_INSIDE_OVERLAY
        } else {
            // 后台无附着 WebView 默认宽高为 0x0，部分教务页依赖视口与 getClientRects() 渲染和探测，给予标准竖屏尺寸。
            val widthSpec = View.MeasureSpec.makeMeasureSpec(HEADLESS_WIDTH, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(HEADLESS_HEIGHT, View.MeasureSpec.EXACTLY)
            webView.measure(widthSpec, heightSpec)
            webView.layout(0, 0, HEADLESS_WIDTH, HEADLESS_HEIGHT)
        }

        webView.setInitialScale(0)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(interactive)
            builtInZoomControls = interactive
            displayZoomControls = false
            layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
            textZoom = 100
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(interactive)
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = false
            allowContentAccess = false
        }
        applyUserAgent(webView, desktopMode)
    }

    fun applyUserAgent(webView: WebView, desktopMode: Boolean) {
        val defaultUa = runCatching { WebSettings.getDefaultUserAgent(webView.context) }.getOrNull()
        webView.settings.userAgentString = if (desktopMode) DESKTOP_USER_AGENT else defaultUa
        webView.settings.layoutAlgorithm = if (desktopMode) {
            WebSettings.LayoutAlgorithm.NORMAL
        } else {
            WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
        }
    }

    internal data class JsDialogRequest(
        val id: Int,
        val isConfirm: Boolean,
        val message: String,
        val result: JsResult
    )

    /**
     * 前台教务 WebChromeClient：
     * - 拦截 target="_blank" / window.open() 并在当前 WebView 中打开，避免新窗口丢失或打不开；
     * - 透传页面加载进度与原生 alert/confirm 对话框；
     * - 释放时自动取消未完成的临时窗口和弹窗回调，避免内存泄露或 JS 线程阻塞。
     */
    internal class InteractiveChromeClient(
        private val onProgress: (Int) -> Unit = {},
        private val onJsDialog: ((JsDialogRequest) -> Unit)? = null
    ) : WebChromeClient() {
        private val handler = Handler(Looper.getMainLooper())
        private val activePopups = mutableSetOf<WebView>()
        private var nextDialogId = 0

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            onProgress(newProgress)
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            val hostView = view ?: return false
            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
            val popup = WebView(hostView.context)
            activePopups.add(popup)
            var finished = false
            val cleanup: () -> Unit = {
                if (!finished) {
                    finished = true
                    activePopups.remove(popup)
                    runCatching {
                        popup.stopLoading()
                        popup.destroy()
                    }
                }
            }
            val timeout = Runnable(cleanup)
            fun forwardUrl(url: String?) {
                if (finished || url.isNullOrBlank()) return
                val lower = url.lowercase()
                if (lower.startsWith("http://") || lower.startsWith("https://")) {
                    handler.removeCallbacks(timeout)
                    cleanup()
                    hostView.loadUrl(url)
                }
            }
            popup.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(popupView: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url?.toString()
                    if (request.url?.scheme in setOf("http", "https") && !url.isNullOrBlank()) {
                        forwardUrl(url)
                        return true
                    }
                    return true
                }

                override fun onPageStarted(popupView: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    forwardUrl(url)
                }
            }
            handler.postDelayed(timeout, POPUP_TIMEOUT_MS)
            transport.webView = popup
            resultMsg.sendToTarget()
            return true
        }

        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
            val callback = onJsDialog ?: return super.onJsAlert(view, url, message, result)
            val jsResult = result ?: return false
            callback(JsDialogRequest(++nextDialogId, isConfirm = false, message = message.orEmpty(), result = jsResult))
            return true
        }

        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
            val callback = onJsDialog ?: return super.onJsConfirm(view, url, message, result)
            val jsResult = result ?: return false
            callback(JsDialogRequest(++nextDialogId, isConfirm = true, message = message.orEmpty(), result = jsResult))
            return true
        }

        fun close() {
            handler.removeCallbacksAndMessages(null)
            val snapshot = activePopups.toList()
            activePopups.clear()
            snapshot.forEach { popup ->
                runCatching {
                    popup.stopLoading()
                    popup.destroy()
                }.onFailure { AppLogger.w(TAG, "释放临时弹窗 WebView 失败：${it.message}") }
            }
        }
    }
}
