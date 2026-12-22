package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.wind.ggbond.classtime.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * 教务 WebView 会话隔离：
 * - 支持 MULTI_PROFILE 的设备按「学校 + 适配器」分配独立 WebView Profile，天然隔离 Cookie / Storage / Cache；
 * - 不支持 MULTI_PROFILE 的低版本设备自动回退：记录当前活跃的学校适配器键，切换学校/适配器时先清空全局 Cookie 与 WebStorage 再加载。
 */
internal object ShiguangWebSessionIsolation {
    private const val TAG = "ShiguangWebIsolation"
    private const val PREFS_NAME = "shiguang_webview_isolation"
    private const val KEY_ACTIVE_SESSION = "active_session_key"
    internal const val PROFILE_PREFIX = "shiguang_"

    private val mainHandler = Handler(Looper.getMainLooper())

    fun sessionKey(schoolId: String, adapterId: String): String =
        "${schoolId.trim()}|${adapterId.trim()}"

    /**
     * 为指定「学校 + 适配器」生成确定且仅含 ASCII 字母数字的 Profile 名称。
     * 同校不同适配器（如本科与研究生）相互隔离，不同学校互不干扰。
     */
    fun profileName(schoolId: String, adapterId: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(sessionKey(schoolId, adapterId).toByteArray(Charsets.UTF_8))
        val hex = buildString(16) {
            for (index in 0 until 8) {
                val value = digest[index].toInt() and 0xFF
                append(HEX_CHARS[value ushr 4])
                append(HEX_CHARS[value and 0x0F])
            }
        }
        return "$PROFILE_PREFIX$hex"
    }

    fun isMultiProfileSupported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }.getOrDefault(false)

    /**
     * 必须在主线程、首次 loadUrl 前调用。
     * 先第一时间绑定专属 Profile，再执行 [onConfigured] 装配 WebSettings/Client，最后在会话隔离就绪后回调 [onReadyToLoad]。
     */
    fun attachAndPrepare(
        webView: WebView,
        schoolId: String,
        adapterId: String,
        onConfigured: () -> Unit = {},
        onReadyToLoad: () -> Unit
    ) {
        if (isMultiProfileSupported()) {
            val profile = profileName(schoolId, adapterId)
            val attached = runCatching {
                WebViewCompat.setProfile(webView, profile)
                val cookieManager = WebViewCompat.getProfile(webView).cookieManager
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(webView, true)
                true
            }.onFailure { error ->
                AppLogger.w(TAG, "WebView 独立 Profile 绑定失败，回退至切换清理模式：${error.message}")
            }.getOrDefault(false)
            if (attached) {
                onConfigured()
                onReadyToLoad()
                return
            }
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)
        onConfigured()
        val tracker = FallbackIsolationTracker(preferences(webView.context))
        val targetKey = sessionKey(schoolId, adapterId)
        if (!tracker.needsReset(targetKey)) {
            tracker.markActive(targetKey)
            onReadyToLoad()
            return
        }

        runCatching { WebStorage.getInstance().deleteAllData() }
            .onFailure { AppLogger.w(TAG, "清理旧 WebStorage 失败：${it.message}") }
        cookieManager.removeAllCookies {
            runCatching {
                cookieManager.removeSessionCookies(null)
                cookieManager.flush()
            }
            tracker.markActive(targetKey)
            runOnMainThread(onReadyToLoad)
        }
    }

    fun cookieManagerFor(webView: WebView?): CookieManager {
        if (webView != null && isMultiProfileSupported()) {
            runCatching { return WebViewCompat.getProfile(webView).cookieManager }
        }
        return CookieManager.getInstance()
    }

    fun cookieManagerForSession(context: Context, schoolId: String, adapterId: String): CookieManager {
        if (isMultiProfileSupported()) {
            runCatching {
                return ProfileStore.getInstance()
                    .getOrCreateProfile(profileName(schoolId, adapterId))
                    .cookieManager
            }
        }
        FallbackIsolationTracker(preferences(context)).markActive(sessionKey(schoolId, adapterId))
        return CookieManager.getInstance()
    }

    fun flushCookies(webView: WebView? = null) {
        runCatching { cookieManagerFor(webView).flush() }
            .onFailure { AppLogger.w(TAG, "刷新 WebView Cookie 失败：${it.message}") }
    }

    /** 解除绑定或主动重置某所学校时，清理该校对应的独立会话 Cookie 与存储。 */
    suspend fun clearSession(context: Context, schoolId: String, adapterId: String) {
        withContext(Dispatchers.Main.immediate) {
            if (isMultiProfileSupported()) {
                val targetProfile = profileName(schoolId, adapterId)
                runCatching {
                    val store = ProfileStore.getInstance()
                    store.getProfile(targetProfile)?.let { profile ->
                        profile.cookieManager.removeAllCookies(null)
                        profile.cookieManager.removeSessionCookies(null)
                        profile.cookieManager.flush()
                        profile.webStorage.deleteAllData()
                    }
                    runCatching { store.deleteProfile(targetProfile) }
                }.onFailure { error ->
                    AppLogger.w(TAG, "清理学校独立 Profile 失败：${error.message}")
                }
            }

            val tracker = FallbackIsolationTracker(preferences(context))
            val targetKey = sessionKey(schoolId, adapterId)
            if (tracker.isActive(targetKey)) {
                runCatching {
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.removeAllCookies(null)
                    cookieManager.removeSessionCookies(null)
                    cookieManager.flush()
                    WebStorage.getInstance().deleteAllData()
                }.onFailure { error ->
                    AppLogger.w(TAG, "清理回退会话数据失败：${error.message}")
                }
                tracker.clear()
            }
        }
    }

    /** 清除全部应用数据时一并清理全部教务隔离 Profile、全局 Cookie 与存储。 */
    suspend fun clearAll(context: Context) {
        withContext(Dispatchers.Main.immediate) {
            if (isMultiProfileSupported()) {
                runCatching {
                    val store = ProfileStore.getInstance()
                    store.allProfileNames
                        .filter { it.startsWith(PROFILE_PREFIX) }
                        .forEach { name ->
                            runCatching {
                                store.getProfile(name)?.let { profile ->
                                    profile.cookieManager.removeAllCookies(null)
                                    profile.cookieManager.removeSessionCookies(null)
                                    profile.cookieManager.flush()
                                    profile.webStorage.deleteAllData()
                                }
                                runCatching { store.deleteProfile(name) }
                            }
                        }
                }.onFailure { error ->
                    AppLogger.w(TAG, "清理全部教务 Profile 失败：${error.message}")
                }
            }
            runCatching {
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies(null)
                cookieManager.removeSessionCookies(null)
                cookieManager.flush()
                WebStorage.getInstance().deleteAllData()
            }.onFailure { error ->
                AppLogger.w(TAG, "清理默认 WebView 数据失败：${error.message}")
            }
            FallbackIsolationTracker(preferences(context)).clear()
        }
    }

    private fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun runOnMainThread(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action()
        else mainHandler.post(action)
    }

    private const val HEX_CHARS = "0123456789abcdef"

    /** 低版本不支持 MULTI_PROFILE 时的切换跟踪器（纯逻辑可单测）。 */
    internal class FallbackIsolationTracker(
        private val preferences: SharedPreferences
    ) {
        fun activeKey(): String? = preferences.getString(KEY_ACTIVE_SESSION, null)?.takeIf { it.isNotBlank() }

        fun isActive(key: String): Boolean = activeKey() == key

        /**
         * 只要存在历史会话且与目标学校/适配器不一致，就需要先清空 Cookie 和 WebStorage；
         * 首次未记录过会话键时，也可能残留历史版本未隔离的全局 Cookie，同样需要清空一次。
         */
        fun needsReset(targetKey: String): Boolean = activeKey() != targetKey

        fun markActive(key: String) {
            preferences.edit().putString(KEY_ACTIVE_SESSION, key).apply()
        }

        fun clear() {
            preferences.edit().remove(KEY_ACTIVE_SESSION).apply()
        }
    }
}
