package com.wind.ggbond.classtime.util

import android.content.Context
import com.wind.ggbond.classtime.BuildConfig
import com.wind.ggbond.classtime.di.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

data class AnnouncementAction(
    val text: String,
    val action: String = ACTION_OPEN_URL,
    val url: String = ""
) {
    companion object {
        const val ACTION_DOWNLOAD_APK = "downloadApk"
        const val ACTION_OPEN_URL = "openUrl"
        const val ACTION_OPEN_PAGE = "openPage"
        const val ACTION_DISMISS = "dismiss"
    }
}

/** 新版本提醒载荷：一条提醒即可携带完整发布版本信息，字段兼容 version-v0.json 命名。 */
data class AnnouncementVersionInfo(
    val versionName: String,
    val versionCode: Long = 0,
    val updateLog: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val releasePageUrl: String = ""
) {
    fun effectiveReleasePageUrl(): String {
        if (releasePageUrl.isNotBlank()) return releasePageUrl
        val marker = "/releases/download/"
        val index = apkUrl.indexOf(marker)
        if (index >= 0) {
            val tag = apkUrl.substring(index + marker.length).substringBefore("/").trim()
            if (tag.isNotEmpty()) return "https://gitee.com/ggbondpy/classTime/releases/tag/$tag"
        }
        return apkUrl.ifBlank { "https://gitee.com/ggbondpy/classTime/releases" }
    }
}

data class AnnouncementInfo(
    val id: String,
    val title: String,
    val content: String,
    val type: AnnouncementType,
    val priority: Int,
    val publishTime: String,
    val expireTime: String,
    val targetVersionMin: String,
    val targetVersionMax: String,
    val url: String,
    // ---------- 多格式扩展字段（全部带默认值，兼容旧格式） ----------
    val kind: String = KIND_NOTICE,
    val format: String = FORMAT_TEXT,
    val imageUrl: String = "",
    val actions: List<AnnouncementAction> = emptyList(),
    val version: AnnouncementVersionInfo? = null,
    val autoShow: Boolean = true,
    val requireNewVersion: Boolean? = null,
    val cooldownHours: Int = 0
) {
    enum class AnnouncementType {
        NORMAL,
        IMPORTANT,
        FORCE
    }

    /** 默认规则：当前没有更高版本时不自动显示；只有显式配置 requireNewVersion=false 的特殊消息才在无更高版本时展示。 */
    fun effectiveRequireNewVersion(): Boolean = requireNewVersion ?: true

    fun isForce(): Boolean = type == AnnouncementType.FORCE

    fun shouldShow(currentVersion: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (targetVersionMin.isNotEmpty() && VersionUtils.compare(currentVersion, targetVersionMin) < 0) return false
        if (targetVersionMax.isNotEmpty() && VersionUtils.compare(currentVersion, targetVersionMax) > 0) return false
        if (!VersionUtils.isWithinSchedule(publishTime, expireTime, nowMillis)) return false
        return true
    }

    companion object {
        const val KIND_NOTICE = "notice"
        const val KIND_UPDATE = "update"
        const val KIND_MIGRATE = "migrate"
        const val KIND_ALERT = "alert"

        const val FORMAT_TEXT = "text"
        const val FORMAT_MARKDOWN = "markdown"
    }
}

/** 自动提醒筛选与频控规则（纯 Kotlin，可独立单元测试）。 */
internal object AnnouncementFilter {
    private const val MAX_RECORDS = 200

    /**
     * 每次冷启动最多只选出 1 条（优先级最高）允许自动展示的提醒，绝不连环弹：
     * - autoShow=false 不自动弹；
     * - effectiveRequireNewVersion() 为 true 但当前没有更高版本时不弹；
     * - 已按公告 id 关闭过的：cooldownHours<=0 视为已读不再自动弹；cooldownHours>0 需间隔满冷却时长才允许再次提醒。
     */
    fun selectForAutoShow(
        candidates: List<AnnouncementInfo>,
        hasNewVersion: Boolean,
        closedTimes: Map<String, Long>,
        nowMillis: Long
    ): AnnouncementInfo? {
        return candidates
            .asSequence()
            .filter { it.autoShow }
            .filter { !it.effectiveRequireNewVersion() || hasNewVersion }
            .filter { info ->
                val closedAt = closedTimes[info.id] ?: return@filter true
                if (info.cooldownHours <= 0) return@filter false
                val intervalMs = info.cooldownHours.coerceAtMost(24 * 365) * 3_600_000L
                nowMillis - closedAt >= intervalMs
            }
            .sortedByDescending { it.priority }
            .firstOrNull()
    }

    fun parseClosedTimes(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<String, Long>()
        raw.lineSequence().forEach { line ->
            val idx = line.lastIndexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx)
                val value = line.substring(idx + 1).trim().toLongOrNull()
                if (value != null) result[key] = value
            }
        }
        return result
    }

    fun serializeClosedTimes(map: Map<String, Long>): String {
        return map.entries
            .sortedByDescending { it.value }
            .take(MAX_RECORDS)
            .joinToString("\n") { "${it.key.replace("=", "_").replace("\n", "_")}=${it.value}" }
    }
}

@Singleton
class AnnouncementChecker @Inject constructor(
    @ApiClient private val apiClient: OkHttpClient
) {

    companion object {
        private const val TAG = "AnnouncementChecker"
        // 新软件使用独立公告通道，不再与旧版 1.x 的 announcement.json 抢文件
        private const val ANNOUNCEMENT_FILE = "announcement-v0.json"
    }

    suspend fun fetchAnnouncements(context: Context): Result<List<AnnouncementInfo>> {
        return withContext(Dispatchers.IO) {
            try {
                val currentVersion = getCurrentVersion(context)
                AppLogger.d(TAG, "当前版本: $currentVersion, 开始拉取新软件公告...")
                val userAgent = "Mozilla/5.0 (Linux; Android 10) Classtime-App/${BuildConfig.VERSION_NAME}"
                val body = GiteeFileLoader.fetchRepoFile(apiClient, ANNOUNCEMENT_FILE, userAgent)
                val list = parseAnnouncements(body, currentVersion)
                AppLogger.d(TAG, "拉取到 ${list.size} 条有效公告")
                Result.success(list)
            } catch (e: Exception) {
                AppLogger.w(TAG, "获取公告异常: ${e.message}")
                Result.failure(e)
            }
        }
    }

    internal fun parseAnnouncements(
        body: String,
        currentVersion: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AnnouncementInfo> {
        val json = JSONObject(body)
        val announcements = json.optJSONArray("announcements") ?: return emptyList()
        val list = mutableListOf<AnnouncementInfo>()
        for (i in 0 until announcements.length()) {
            val item = announcements.optJSONObject(i) ?: continue
            val versionObj = item.optJSONObject("version")?.let { v ->
                val name = v.optString("versionName").ifBlank { v.optString("latestVersion") }
                if (name.isBlank()) null else AnnouncementVersionInfo(
                    versionName = name,
                    versionCode = v.optLong("versionCode", v.optLong("latestVersionCode", 0L)),
                    updateLog = v.optString("updateLog", ""),
                    apkUrl = v.optString("apkUrl").ifBlank { v.optString("downloadUrl") },
                    sha256 = v.optString("sha256", ""),
                    releasePageUrl = v.optString("releasePageUrl", "")
                )
            }

            val typeString = item.optString("type", "normal")
            val type = when (typeString) {
                "important" -> AnnouncementInfo.AnnouncementType.IMPORTANT
                "force" -> AnnouncementInfo.AnnouncementType.FORCE
                else -> AnnouncementInfo.AnnouncementType.NORMAL
            }
            val kind = item.optString("kind").ifBlank {
                when {
                    versionObj != null -> AnnouncementInfo.KIND_UPDATE
                    typeString == "force" -> AnnouncementInfo.KIND_ALERT
                    else -> AnnouncementInfo.KIND_NOTICE
                }
            }

            val actions = mutableListOf<AnnouncementAction>()
            val actionsArray = item.optJSONArray("actions")
            if (actionsArray != null) {
                for (j in 0 until actionsArray.length()) {
                    val a = actionsArray.optJSONObject(j) ?: continue
                    val text = a.optString("text").trim()
                    if (text.isEmpty()) continue
                    actions.add(
                        AnnouncementAction(
                            text = text,
                            action = a.optString("action", AnnouncementAction.ACTION_OPEN_URL),
                            url = a.optString("url", "").trim()
                        )
                    )
                }
            }

            val title = item.optString("title").ifBlank {
                if (versionObj != null) "时课有新版本了" else ""
            }
            val content = item.optString("content").ifBlank {
                versionObj?.updateLog.orEmpty()
            }
            if (title.isBlank() && content.isBlank()) continue

            val url = item.optString("url", "").trim().ifBlank {
                versionObj?.releasePageUrl.orEmpty()
            }

            val info = AnnouncementInfo(
                id = item.optString("id", "auto_$i").ifBlank { "auto_$i" },
                title = title,
                content = content,
                type = type,
                priority = item.optInt("priority", 0),
                publishTime = item.optString("publishTime", ""),
                expireTime = item.optString("expireTime", ""),
                targetVersionMin = item.optString("targetVersionMin", ""),
                targetVersionMax = item.optString("targetVersionMax", ""),
                url = url,
                kind = kind,
                format = item.optString("format", AnnouncementInfo.FORMAT_TEXT),
                imageUrl = item.optString("imageUrl", "").trim(),
                actions = actions,
                version = versionObj,
                autoShow = item.optBoolean("autoShow", true),
                requireNewVersion = if (item.has("requireNewVersion")) item.optBoolean("requireNewVersion") else null,
                cooldownHours = item.optInt("cooldownHours", 0).coerceAtLeast(0)
            )
            if (info.shouldShow(currentVersion, nowMillis)) {
                list.add(info)
            }
        }
        return list.sortedByDescending { it.priority }
    }

    fun getCurrentVersion(context: Context): String {
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: BuildConfig.VERSION_NAME
        } catch (e: Exception) {
            BuildConfig.VERSION_NAME
        }
    }
}
