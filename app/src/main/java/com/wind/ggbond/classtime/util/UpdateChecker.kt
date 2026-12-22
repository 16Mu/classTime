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
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.util.concurrent.TimeUnit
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
    val sha256: String? = null
) {
    fun needUpdate(currentVersion: String, currentVersionCode: Int = 0): Boolean {
        return if (latestVersionCode > 0 && currentVersionCode > 0) {
            latestVersionCode > currentVersionCode
        } else {
            compareVersion(currentVersion, latestVersion) < 0
        }
    }

    fun needForceUpdate(currentVersion: String, currentVersionCode: Int = 0): Boolean {
        if (!needUpdate(currentVersion, currentVersionCode)) return false
        return forceUpdate || compareVersion(currentVersion, minSupportVersion) < 0
    }
    
    private fun compareVersion(v1: String, v2: String): Int {
        val parts1 = v1.removePrefix("v").split("-").first().split(".").map { it.toIntOrNull() ?: 0 }
        val parts2 = v2.removePrefix("v").split("-").first().split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(parts1.size, parts2.size)) {
            val p1 = parts1.getOrElse(i) { 0 }
            val p2 = parts2.getOrElse(i) { 0 }
            if (p1 < p2) return -1
            if (p1 > p2) return 1
        }
        return 0
    }
}

internal object UpdateChannelPolicy {
    fun matchesApplication(installedApplicationId: String, metadataApplicationId: String, releaseApplicationId: String): Boolean {
        return installedApplicationId == releaseApplicationId && metadataApplicationId == releaseApplicationId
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
        
        private const val VERSION_URL = "https://gitee.com/ggbondpy/classTime/raw/main/version-v0.json"
    }
    
    suspend fun checkUpdate(context: Context): Result<VersionInfo?> {
        return withContext(Dispatchers.IO) {
            try {
                if (BuildConfig.DEBUG || BuildConfig.APPLICATION_ID != BuildConfig.RELEASE_APPLICATION_ID) {
                    AppLogger.d(TAG, "当前构建不读取 v0 更新通道")
                    return@withContext Result.success(null)
                }

                val currentVersion = getCurrentVersion(context)
                val currentVersionCode = getCurrentVersionCode(context)
                AppLogger.d(TAG, "当前版本: $currentVersion ($currentVersionCode), 开始检查更新...")

                val result = fetchVersionInfo(VERSION_URL)

                if (result != null) {
                    val needUpdate = result.needUpdate(currentVersion, currentVersionCode)
                    AppLogger.d(TAG, "检查完成: 最新版本=${result.latestVersion}, 需要更新=$needUpdate")
                    Result.success(result)
                } else {
                    AppLogger.w(TAG, "获取版本信息失败")
                    Result.success(null)
                }
            } catch (e: Exception) {
                AppLogger.e(TAG, "检查更新异常: ${e.message}")
                Result.failure(e)
            }
        }
    }
    
    private fun fetchVersionInfo(url: String): VersionInfo? {
        var response: Response? = null
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10) Classtime-App/${BuildConfig.VERSION_NAME}")
                .header("Accept", "application/json")
                .header("Referer", "https://gitee.com/ggbondpy/classTime")
                .build()
            
            response = apiClient.newCall(request).execute()
            if (response.isSuccessful) {
                val body = response.body?.string() ?: return null
                val json = JSONObject(body)
                val metadataApplicationId = json.optString("applicationId").trim()
                val downloadUrl = json.optString("downloadUrl").trim()
                if (!UpdateChannelPolicy.matchesApplication(
                        BuildConfig.APPLICATION_ID,
                        metadataApplicationId,
                        BuildConfig.RELEASE_APPLICATION_ID,
                    )
                ) {
                    AppLogger.w(TAG, "版本信息 applicationId 不匹配")
                    return null
                }
                if (!UpdateChannelPolicy.isGiteeReleaseDownload(downloadUrl)) {
                    AppLogger.w(TAG, "版本信息下载地址不属于 Gitee Release")
                    return null
                }
                val sha256 = if (json.isNull("sha256")) null
                             else json.optString("sha256").trim().ifEmpty { null }

                VersionInfo(
                    latestVersion = json.getString("latestVersion"),
                    latestVersionCode = json.getInt("latestVersionCode"),
                    downloadUrl = downloadUrl,
                    updateLog = json.getString("updateLog"),
                    forceUpdate = json.optBoolean("forceUpdate", false),
                    minSupportVersion = json.optString("minSupportVersion", "0.1.0"),
                    publishTime = json.optString("publishTime", ""),
                    sha256 = sha256
                )
            } else {
                AppLogger.w(TAG, "HTTP ${response.code}: $url")
                null
            }
        } catch (e: Exception) {
            AppLogger.e(TAG, "fetchVersionInfo 异常: ${e.message}")
            null
        } finally {
            response?.close()
        }
    }
    
    fun getCurrentVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: com.wind.ggbond.classtime.BuildConfig.VERSION_NAME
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
