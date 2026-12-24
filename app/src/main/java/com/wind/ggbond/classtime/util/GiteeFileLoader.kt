package com.wind.ggbond.classtime.util

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Base64

/**
 * 从 Gitee 仓库读取文本文件。
 * 优先走 Gitee API v5 contents 接口（全程停留在 gitee.com，不跳转到 DNS 解析不稳定的 raw.giteeusercontent.com），
 * 接口不可用时回退 raw 地址。所有失败都会抛出带原因的异常，绝不把拉取失败伪装成“无更新/无公告”。
 */
internal object GiteeFileLoader {
    private const val OWNER_REPO = "ggbondpy/classTime"
    private const val BRANCH = "main"

    fun fetchRepoFile(client: OkHttpClient, fileName: String, userAgent: String): String {
        val apiUrl = "https://gitee.com/api/v5/repos/$OWNER_REPO/contents/$fileName?ref=$BRANCH"
        var apiError = ""

        try {
            val request = Request.Builder()
                .url(apiUrl)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val content = JSONObject(body).optString("content", "")
                    if (content.isNotBlank()) {
                        return decodeBase64Text(content)
                    }
                    apiError = "API 返回内容为空"
                } else {
                    apiError = "API HTTP ${response.code}"
                }
            }
        } catch (e: Exception) {
            apiError = e.message ?: e.javaClass.simpleName
            AppLogger.w("GiteeFileLoader", "通过 API 读取 $fileName 失败，回退 raw：$apiError")
        }

        val rawUrl = "https://gitee.com/$OWNER_REPO/raw/$BRANCH/$fileName"
        try {
            val request = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .header("Referer", "https://gitee.com/$OWNER_REPO")
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string()
                    if (!body.isNullOrEmpty()) return body
                    throw IOException("raw 返回为空")
                }
                throw IOException("raw HTTP ${response.code}")
            }
        } catch (e: Exception) {
            val rawError = e.message ?: e.javaClass.simpleName
            throw IOException("获取 $fileName 失败（$apiError；$rawError）", e)
        }
    }

    internal fun decodeBase64Text(encoded: String): String {
        val bytes = Base64.getMimeDecoder().decode(encoded.trim())
        return String(bytes, Charsets.UTF_8)
    }
}
