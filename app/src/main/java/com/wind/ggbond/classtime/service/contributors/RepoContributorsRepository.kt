package com.wind.ggbond.classtime.service.contributors

import android.content.Context
import android.util.AtomicFile
import com.google.gson.Gson
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** 致谢列表中的单个开源仓库元数据。 */
internal data class AcknowledgedRepo(
    val id: String,
    val name: String,
    val role: String,
    val repoFullName: String,
    val url: String,
    val gitCodeMirror: String? = null,
    val communityNotice: String? = null
)

/** 单个仓库贡献者的展示与缓存模型。 */
internal data class RepoContributor(
    val name: String,
    val avatarUrl: String,
    val profileUrl: String,
    val contributions: Int
)

internal data class CachedContributors(
    val repoFullName: String,
    val fetchedAtMillis: Long,
    val source: String,
    val contributors: List<RepoContributor>
)

internal object AcknowledgementCatalog {
    const val SHIGUANG_COMMUNITY_NOTICE =
        "拾光课表适配仓库基于 MIT 协议开源，请保留原始开发者的贡献记录与署名。"

    val repositories: List<AcknowledgedRepo> = listOf(
        AcknowledgedRepo(
            id = "shiguang_warehouse",
            name = "拾光课表适配仓库",
            role = "教务适配 · MIT",
            repoFullName = "ShiGuangSchedule/shiguang_warehouse",
            url = "https://github.com/ShiGuangSchedule/shiguang_warehouse",
            gitCodeMirror = "ShiGuangSchedule/shiguang_warehouse",
            communityNotice = SHIGUANG_COMMUNITY_NOTICE
        ),
        AcknowledgedRepo(
            id = "androidx",
            name = "AndroidX",
            role = "Compose、Room、WorkManager、Glance · Apache-2.0",
            repoFullName = "androidx/androidx",
            url = "https://github.com/androidx/androidx"
        ),
        AcknowledgedRepo(
            id = "hilt",
            name = "Hilt",
            role = "依赖注入 · Apache-2.0",
            repoFullName = "google/dagger",
            url = "https://github.com/google/dagger"
        ),
        AcknowledgedRepo(
            id = "okhttp",
            name = "OkHttp",
            role = "网络请求 · Apache-2.0",
            repoFullName = "square/okhttp",
            url = "https://github.com/square/okhttp"
        ),
        AcknowledgedRepo(
            id = "material_kolor",
            name = "MaterialKolor",
            role = "主题配色 · Apache-2.0",
            repoFullName = "jordond/MaterialKolor",
            url = "https://github.com/jordond/MaterialKolor"
        ),
        AcknowledgedRepo(
            id = "zxing",
            name = "ZXing",
            role = "二维码编解码 · Apache-2.0",
            repoFullName = "zxing/zxing",
            url = "https://github.com/zxing/zxing"
        ),
        AcknowledgedRepo(
            id = "zxing_android_embedded",
            name = "ZXing Android Embedded",
            role = "连续相机扫码 · Apache-2.0",
            repoFullName = "journeyapps/zxing-android-embedded",
            url = "https://github.com/journeyapps/zxing-android-embedded"
        ),
        AcknowledgedRepo(
            id = "txqr",
            name = "TXQR",
            role = "动态二维码传输方案参考 · MIT",
            repoFullName = "divan/txqr",
            url = "https://github.com/divan/txqr"
        ),
        AcknowledgedRepo(
            id = "coil",
            name = "Coil",
            role = "图片加载 · Apache-2.0",
            repoFullName = "coil-kt/coil",
            url = "https://github.com/coil-kt/coil"
        )
    )

    fun findById(id: String): AcknowledgedRepo? = repositories.firstOrNull { it.id == id }
}

/**
 * 拉取并缓存开源仓库贡献者（头像与名称）。
 * 按优先级尝试 GitHub REST API、GitHub contributors-data（无 API 配额限制），
 * 对配置了国内镜像的仓库（如拾光适配仓库）额外提供 GitCode 兜底。
 */
@Singleton
internal class RepoContributorsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    data class LoadResult(
        val contributors: List<RepoContributor>,
        val source: String,
        val fromCache: Boolean
    )

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val cacheLock = Mutex()
    private val memoryCache = mutableMapOf<String, CachedContributors>()

    suspend fun load(repo: AcknowledgedRepo, forceRefresh: Boolean = false): LoadResult =
        withContext(Dispatchers.IO) {
            val cached = readCache(repo)
            val now = System.currentTimeMillis()
            if (!forceRefresh && cached != null && cached.contributors.isNotEmpty() &&
                now - cached.fetchedAtMillis < CACHE_TTL_MILLIS
            ) {
                return@withContext LoadResult(cached.contributors, cached.source, fromCache = true)
            }

            val remote = runCatching { fetchRemote(repo) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()

            if (remote != null && remote.first.isNotEmpty()) {
                val entry = CachedContributors(
                    repoFullName = repo.repoFullName,
                    fetchedAtMillis = System.currentTimeMillis(),
                    source = remote.second,
                    contributors = remote.first
                )
                writeCache(repo, entry)
                return@withContext LoadResult(entry.contributors, entry.source, fromCache = false)
            }

            if (cached != null && cached.contributors.isNotEmpty()) {
                return@withContext LoadResult(cached.contributors, "${cached.source}（本地缓存）", fromCache = true)
            }

            throw IOException("无法获取 ${repo.name} 的贡献者列表，请检查网络连接后重试")
        }

    private suspend fun fetchRemote(repo: AcknowledgedRepo): Pair<List<RepoContributor>, String>? {
        val rest = attempt { fetchGitHubRest(repo.repoFullName) }
        if (!rest.isNullOrEmpty()) return rest to "GitHub"

        val graph = attempt { fetchGitHubContributorsData(repo.repoFullName) }
        if (!graph.isNullOrEmpty()) return graph to "GitHub"

        val mirrorRepo = repo.gitCodeMirror
        if (!mirrorRepo.isNullOrBlank()) {
            val mirror = attempt { fetchGitCodeContributors(mirrorRepo) }
            if (!mirror.isNullOrEmpty()) return mirror to "GitCode 国内镜像"
        }
        return null
    }

    private fun fetchGitHubRest(repoFullName: String): List<RepoContributor> {
        val all = mutableListOf<RepoContributor>()
        for (page in 1..MAX_REST_PAGES) {
            val url = "https://api.github.com/repos/$repoFullName/contributors?per_page=100&page=$page"
            val response = readHttps(
                url = url,
                accept = "application/vnd.github+json",
                userAgent = "ClassTime/Android",
                limit = REST_PAGE_LIMIT_BYTES
            ) ?: throw IOException("GitHub API 请求失败")
            val parsed = parseGitHubRestJson(response.decodeToString())
            all.addAll(parsed)
            if (parsed.size < 100) break
        }
        return deduplicate(all)
    }

    private suspend fun fetchGitHubContributorsData(repoFullName: String): List<RepoContributor> {
        val url = "https://github.com/$repoFullName/graphs/contributors-data"
        repeat(3) { attemptIndex ->
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) ClassTime/Android")
                .build()
            val bodyBytes = http.newCall(request).execute().use { response ->
                when {
                    response.code == 202 -> null
                    !response.isSuccessful || !response.request.url.isHttps ->
                        throw IOException("GitHub 请求失败（${response.code}）")
                    else -> readBodyLimited(response, GRAPH_DATA_LIMIT_BYTES)
                }
            }
            if (bodyBytes != null) {
                val parsed = parseGitHubGraphJson(bodyBytes.decodeToString())
                if (parsed.isNotEmpty()) return deduplicate(parsed)
            }
            if (attemptIndex < 2) delay(1500)
        }
        throw IOException("GitHub 贡献统计生成超时")
    }

    private fun fetchGitCodeContributors(repoFullName: String): List<RepoContributor> {
        val url = "https://gitcode.com/api/v5/repos/$repoFullName/contributors"
        val bytes = readHttps(
            url = url,
            accept = "application/json",
            userAgent = "ClassTime/Android",
            limit = REST_PAGE_LIMIT_BYTES
        ) ?: throw IOException("GitCode API 请求失败")
        return deduplicate(parseGitCodeJson(bytes.decodeToString()))
    }

    private fun readHttps(url: String, accept: String, userAgent: String, limit: Int): ByteArray? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", userAgent)
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful || !response.request.url.isHttps) return null
            readBodyLimited(response, limit)
        }
    }

    private fun readBodyLimited(response: okhttp3.Response, limit: Int): ByteArray {
        val body = response.body ?: throw IOException("响应内容为空")
        if (body.contentLength() > limit) throw IOException("响应内容过大")
        return ByteArrayOutputStream().use { output ->
            val input = body.byteStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                if (output.size() + count > limit) throw IOException("响应内容过大")
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private suspend fun readCache(repo: AcknowledgedRepo): CachedContributors? = cacheLock.withLock {
        memoryCache[repo.id]?.let { return@withLock it }
        val file = cacheFile(repo)
        val parsed = attempt {
            file.openRead().bufferedReader().use { gson.fromJson(it, CachedContributors::class.java) }
        }?.takeIf { it.repoFullName == repo.repoFullName && it.contributors.isNotEmpty() }
        if (parsed != null) memoryCache[repo.id] = parsed
        parsed
    }

    private suspend fun writeCache(repo: AcknowledgedRepo, entry: CachedContributors) = cacheLock.withLock {
        memoryCache[repo.id] = entry
        val file = cacheFile(repo)
        val output = file.startWrite()
        try {
            output.write(gson.toJson(entry).toByteArray(Charsets.UTF_8))
            output.flush()
            file.finishWrite(output)
        } catch (_: Exception) {
            file.failWrite(output)
        }
    }

    private fun cacheFile(repo: AcknowledgedRepo): AtomicFile {
        val dir = File(context.cacheDir, "repo-contributors").apply { mkdirs() }
        return AtomicFile(File(dir, "${repo.id}.json"))
    }

    private inline fun <T> attempt(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        private const val CACHE_TTL_MILLIS = 24L * 60 * 60 * 1000
        private const val MAX_REST_PAGES = 3
        private const val REST_PAGE_LIMIT_BYTES = 2 * 1024 * 1024
        private const val GRAPH_DATA_LIMIT_BYTES = 20 * 1024 * 1024

        internal fun parseGitHubRestJson(json: String): List<RepoContributor> {
            val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
            if (!root.isJsonArray) return emptyList()
            return root.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val obj = element.asJsonObject
                val type = obj.get("type")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val login = obj.get("login")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                if (login.isEmpty() || type.equals("Bot", ignoreCase = true) || login.endsWith("[bot]")) {
                    return@mapNotNull null
                }
                val rawAvatar = obj.get("avatar_url")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val htmlUrl = obj.get("html_url")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    .takeUnless { it.isNullOrBlank() } ?: "https://github.com/$login"
                val contributions = obj.get("contributions")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                RepoContributor(
                    name = login,
                    avatarUrl = normalizeAvatarUrl(rawAvatar, login),
                    profileUrl = htmlUrl,
                    contributions = contributions
                )
            }
        }

        internal fun parseGitHubGraphJson(json: String): List<RepoContributor> {
            val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
            if (!root.isJsonArray) return emptyList()
            return root.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val obj = element.asJsonObject
                val author = obj.get("author")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val login = author.get("login")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                if (login.isEmpty() || login.endsWith("[bot]")) return@mapNotNull null
                val rawAvatar = author.get("avatar")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                val path = author.get("path")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                val profileUrl = if (path.startsWith("/")) "https://github.com$path" else "https://github.com/$login"
                val total = obj.get("total")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                RepoContributor(
                    name = login,
                    avatarUrl = normalizeAvatarUrl(rawAvatar, login),
                    profileUrl = profileUrl,
                    contributions = total
                )
            }.sortedByDescending { it.contributions }
        }

        internal fun parseGitCodeJson(json: String): List<RepoContributor> {
            val root = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
            if (!root.isJsonArray) return emptyList()
            return root.asJsonArray.mapNotNull { element ->
                if (!element.isJsonObject) return@mapNotNull null
                val obj = element.asJsonObject
                val name = obj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim().orEmpty()
                if (name.isEmpty() || name.endsWith("[bot]")) return@mapNotNull null
                val contributions = obj.get("contributions")?.takeIf { !it.isJsonNull }?.asInt ?: 0
                val isGitHubHandle = GITHUB_HANDLE_REGEX.matches(name)
                RepoContributor(
                    name = name,
                    avatarUrl = if (isGitHubHandle) "https://avatars.githubusercontent.com/$name?s=120" else "",
                    profileUrl = if (isGitHubHandle) "https://github.com/$name" else "",
                    contributions = contributions
                )
            }.sortedByDescending { it.contributions }
        }

        internal fun normalizeAvatarUrl(rawUrl: String, login: String): String {
            val parsed = rawUrl.trim().toHttpUrlOrNull()
            if (parsed == null || !parsed.isHttps) {
                return if (GITHUB_HANDLE_REGEX.matches(login)) {
                    "https://avatars.githubusercontent.com/$login?s=120"
                } else ""
            }
            return if (parsed.host.endsWith("githubusercontent.com")) {
                parsed.newBuilder().setQueryParameter("s", "120").build().toString()
            } else {
                parsed.toString()
            }
        }

        internal fun deduplicate(list: List<RepoContributor>): List<RepoContributor> {
            val byKey = linkedMapOf<String, RepoContributor>()
            for (item in list) {
                val key = item.name.lowercase()
                val existing = byKey[key]
                if (existing == null) {
                    byKey[key] = item
                } else {
                    byKey[key] = existing.copy(
                        avatarUrl = existing.avatarUrl.ifBlank { item.avatarUrl },
                        profileUrl = existing.profileUrl.ifBlank { item.profileUrl },
                        contributions = maxOf(existing.contributions, item.contributions)
                    )
                }
            }
            return byKey.values.sortedByDescending { it.contributions }
        }

        private val GITHUB_HANDLE_REGEX = Regex("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?$")
    }
}
