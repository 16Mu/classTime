package com.wind.ggbond.classtime.service.shiguang

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

/** 认证入口保留学校提供的完整回调，最终课表地址只用于定位和回退。 */
internal object ShiguangNavigationUrls {
    fun startUrl(binding: ShiguangSessionBinding?, loginUrl: String): String =
        if (binding == null || hasCallback(loginUrl)) loginUrl else cleanPageUrl(binding.pageUrl)

    /** 清理一次性认证票据（ticket）与路径会话矩阵参数（;jsessionid=...），避免回跳课表时重放已过期凭据。 */
    fun cleanPageUrl(rawUrl: String): String {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return rawUrl
        val path = normalizePath(parsed.encodedPath)
        val tickets = parsed.queryParameterNames.filter(::isTransientAuthParam)
        if (path == parsed.encodedPath && tickets.isEmpty()) return rawUrl
        val builder = parsed.newBuilder()
        if (path != parsed.encodedPath) builder.encodedPath(path)
        tickets.forEach(builder::removeAllQueryParameters)
        return builder.build().toString()
    }

    /** 保存的账号密码只允许提交到同源 HTTPS 登录页；HTTP 学校仍可手动登录。 */
    fun canSubmitCredentials(loginUrl: String, currentUrl: String?): Boolean {
        val login = loginUrl.toHttpUrlOrNull() ?: return false
        val current = currentUrl?.toHttpUrlOrNull() ?: return false
        return login.scheme == "https" && current.scheme == "https" &&
            login.host == current.host && login.port == current.port
    }

    fun isTimetable(binding: ShiguangSessionBinding, currentUrl: String?): Boolean {
        val expected = binding.pageUrl.toHttpUrlOrNull() ?: return false
        val current = currentUrl?.toHttpUrlOrNull() ?: return false
        val secureUpgrade = expected.scheme == "http" && current.scheme == "https" &&
            expected.host == current.host && expected.port == 80 && current.port == 443
        if (!secureUpgrade && (expected.scheme != current.scheme || expected.host != current.host || expected.port != current.port) ||
            normalizePath(expected.encodedPath) != normalizePath(current.encodedPath) ||
            expected.encodedFragment != current.encodedFragment) return false

        // CAS 每次回调签发新的 ticket；仍须核对学期、菜单等实际课表参数。
        return expected.queryParameterNames.filterNot(::isTransientAuthParam).all {
            expected.queryParameterValues(it) == current.queryParameterValues(it)
        }
    }

    // 只去除临时会话标记，路径里也可能含有学校、学期等定位参数。
    private val sessionParameter = Regex(";jsessionid=[^;/]*", RegexOption.IGNORE_CASE)

    private fun normalizePath(encodedPath: String): String = sessionParameter.replace(encodedPath, "")

    private fun isTransientAuthParam(name: String): Boolean =
        name.equals("ticket", ignoreCase = true)

    private fun hasCallback(value: String): Boolean {
        val url = value.toHttpUrlOrNull() ?: return false
        if (url.hasCallbackParameter()) return true
        val fragmentQuery = url.encodedFragment?.substringAfter('?', "")?.takeIf(String::isNotBlank) ?: return false
        return url.newBuilder().encodedQuery(fragmentQuery).fragment(null).build().hasCallbackParameter()
    }

    private fun HttpUrl.hasCallbackParameter(): Boolean = queryParameterNames.any { name ->
        name.lowercase(Locale.ROOT) in callbackParameters && queryParameterValues(name).any { !it.isNullOrBlank() }
    }

    private val callbackParameters = setOf(
        "service", "redirect", "redirect_uri", "redirect_url", "redirecturl", "return", "return_url", "returnurl",
        "callback", "callback_url", "callbackurl", "next", "target", "relaystate", "goto"
    )
}
