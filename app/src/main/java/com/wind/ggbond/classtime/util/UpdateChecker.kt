package com.wind.ggbond.classtime.util

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.di.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class VersionInfo(
    val latestVersion: String,
    val latestVersionCode: Int,
    val downloadUrl: String,
    val updateLog: String,
    val forceUpdate: Boolean,
    val minSupportVersion: String,
    val publishTime: String,
    val sha256: String? = null,
    val releasePageUrl: String = ""
) {
    fun needUpdate(currentVersion: String, currentVersionCode: Int = 0): Boolean {
        return if (latestVersionCode > 0 && currentVersionCode > 0) {
            latestVersionCode > currentVersionCode
        } else {
            VersionUtils.compare(currentVersion, latestVersion) < 0
        }
    }

    fun needForceUpdate(currentVersion: String, currentVersionCode: Int = 0): Boolean {
        if (!needUpdate(currentVersion, currentVersionCode)) return false
        return forceUpdate || (minSupportVersion.isNotBlank() && VersionUtils.compare(currentVersion, minSupportVersion) < 0)
    }

    /** 内置下载失败时回退浏览器打开发布页使用的地址：优先显式 releasePageUrl，其次从 APK 直链推导 tag 发布页。 */
    fun effectiveReleasePageUrl(): String {
        if (releasePageUrl.isNotBlank()) return releasePageUrl
        val marker = "/releases/download/"
        val index = downloadUrl.indexOf(marker)
        if (index >= 0) {
            val after = downloadUrl.substring(index + marker.length)
            val tag = after.substringBefore("/").trim()
            if (tag.isNotEmpty()) return "https://gitee.com/ggbondpy/classTime/releases/tag/$tag"
        }
        return "https://gitee.com/ggbondpy/classTime/releases"
    }
}

internal object UpdateChannelPolicy {
    fun matchesApplication(installedApplicationId: String, metadataApplicationId: String, releaseApplicationId: String): Boolean {
        return installedApplicationId == releaseApplicationId && metadataApplicationId == releaseApplicationId
    }

    /** 清单本身必须属于正式新应用的发布通道（本机安装 debug 包也允许手动检查测试拉取）。 */
    fun matchesReleaseChannel(metadataApplicationId: String, releaseApplicationId: String): Boolean {
        return metadataApplicationId == releaseApplicationId
    }

    fun isGiteeReleaseDownload(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        return parsed.isHttps && parsed.host == "gitee.com" &&
            parsed.encodedPath.startsWith("/ggbondpy/classTime/releases/download/")
    }
}

@Singleton
class UpdateChecker @Inject constructor(
    @ApiClient private val apiClient: OkHttpClient
) {

    companion object {
        private const val TAG = "UpdateChecker"
        private const val VERSION_FILE = "version-v0.json"
    }

    /**
     * 查询最新版本信息（纯数据查询，不直接操作 UI 弹窗状态）。
     * 返回非空 VersionInfo 或明确的失败原因；网络/解析/校验失败绝不伪装成“无更新”。
     */
    suspend fun checkUpdate(context: Context): Result<VersionInfo> {
        return withContext(Dispatchers.IO) {
            try {
                val currentVersion = getCurrentVersion(context)
                val currentVersionCode = getCurrentVersionCode(context)
                AppLogger.d(TAG, "当前版本: $currentVersion ($currentVersionCode), 开始检查更新...")

                val userAgent = "Mozilla/5.0 (Linux; Android 10) Classtime-App/${BuildConfig.VERSION_NAME}"
                val body = GiteeFileLoader.fetchRepoFile(apiClient, VERSION_FILE, userAgent)
                val result = parseVersionInfo(body)
                val needUpdate = result.needUpdate(currentVersion, currentVersionCode)
                AppLogger.d(TAG, "检查完成: 最新版本=${result.latestVersion}, 需要更新=$needUpdate")
                Result.success(result)
            } catch (e: Exception) {
                AppLogger.w(TAG, "检查更新失败: ${e.message}")
                Result.failure(e)
            }
        }
    }

    internal fun parseVersionInfo(body: String): VersionInfo {
        val json = JSONObject(body)
        val metadataApplicationId = json.optString("applicationId").trim()
        val downloadUrl = json.optString("downloadUrl").trim()
        if (!UpdateChannelPolicy.matchesReleaseChannel(metadataApplicationId, BuildConfig.RELEASE_APPLICATION_ID)) {
            throw IOException("版本信息 applicationId 不匹配（$metadataApplicationId）")
        }
        if (!UpdateChannelPolicy.isGiteeReleaseDownload(downloadUrl)) {
            throw IOException("版本信息下载地址不属于 Gitee Release")
        }
        val sha256 = if (json.isNull("sha256")) null else json.optString("sha256").trim().ifEmpty { null }

        return VersionInfo(
            latestVersion = json.getString("latestVersion"),
            latestVersionCode = json.getInt("latestVersionCode"),
            downloadUrl = downloadUrl,
            updateLog = json.optString("updateLog", ""),
            forceUpdate = json.optBoolean("forceUpdate", false),
            minSupportVersion = json.optString("minSupportVersion", "0.1.0"),
            publishTime = json.optString("publishTime", ""),
            sha256 = sha256,
            releasePageUrl = json.optString("releasePageUrl", "").trim()
        )
    }

    fun getCurrentVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
        } catch (e: PackageManager.NameNotFoundException) {
            BuildConfig.VERSION_NAME
        }
    }

    fun getCurrentVersionCode(context: Context): Int {
        return try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(packageInfo).toInt()
        } catch (e: PackageManager.NameNotFoundException) {
            1
        }
    }
}
