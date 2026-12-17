package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import android.util.AtomicFile
import com.google.gson.JsonParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ShiguangWarehouse @Inject constructor(@ApplicationContext private val context: Context) {
    data class Catalog(val scriptsRevision: String, val indexRevision: String, val index: WarehouseIndex, val source: String)
    data class Update(val changed: Boolean, val catalog: Catalog)
    private data class Revisions(val scripts: String, val index: String)

    private val http = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private val catalogFile = AtomicFile(File(context.filesDir, "shiguang-catalog.bin"))
    private val _catalog = MutableStateFlow<Catalog?>(null)
    val catalog = _catalog.asStateFlow()

    suspend fun load(): Catalog = withContext(Dispatchers.IO) { lock.withLock { current() } }

    suspend fun checkForUpdate(): Update = withContext(Dispatchers.IO) {
        lock.withLock {
            val local = current()
            val refs = coroutineScope {
                val mirror = async { attempt { mirrorRefs() } }
                val upstream = async { attempt { upstreamRefs() } }
                upstream.await() ?: mirror.await() ?: throw IOException("无法连接拾光适配仓库")
            }
            if (local.scriptsRevision == refs.scripts && local.indexRevision == refs.index) return@withLock Update(false, local)
            val (index, source) = fromSources(refs.index, "school_index.pb") { bytes ->
                bytes to WarehouseIndex.decode(bytes).also {
                    require(it.version >= local.index.version) { "镜像暂未同步" }
                }
            }
            val updated = Catalog(refs.scripts, refs.index, index.second, source)
            val output = catalogFile.startWrite()
            try {
                DataOutputStream(output).apply {
                    writeUTF(updated.scriptsRevision)
                    writeUTF(updated.indexRevision)
                    writeUTF(updated.source)
                    write(index.first)
                    flush()
                }
                catalogFile.finishWrite(output)
            } catch (e: Exception) {
                catalogFile.failWrite(output)
                throw e
            }
            _catalog.value = updated
            Update(true, updated)
        }
    }

    suspend fun script(selected: Catalog, adapter: SchoolAdapter): String = withContext(Dispatchers.IO) {
        require(selected.index.schools.any { adapter in it.adapters }) { "此适配在当前版本不可用" }
        val cache = AtomicFile(File(context.cacheDir, "shiguang/${selected.scriptsRevision}/${adapter.scriptPath}"))
        attempt { cache.readFully().decodeToString() }?.takeIf(String::isNotBlank)?.let { return@withContext it }
        val (bytes, _) = fromSources(selected.scriptsRevision, adapter.scriptPath) { data ->
            val text = data.decodeToString(throwOnInvalidSequence = true).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            require(text.isNotEmpty() && !text.startsWith('<') && ('{' in text || '(' in text)) { "适配脚本格式无效" }
            data
        }
        synchronized(cacheGuard) {
            val output = cache.startWrite()
            try {
                output.write(bytes)
                cache.finishWrite(output)
            } catch (e: IOException) {
                cache.failWrite(output)
            }
        }
        bytes.decodeToString().removePrefix("\uFEFF")
    }

    private fun current(): Catalog = _catalog.value ?: run {
        val cached = attempt {
            DataInputStream(catalogFile.openRead()).use { input ->
                val main = revision(input.readUTF())
                val index = revision(input.readUTF())
                val source = input.readUTF()
                Catalog(main, index, WarehouseIndex.decode(input.readBytes()), source)
            }
        }
        val bundled = context.assets.open("shiguang/revision.txt").bufferedReader().use { reader ->
            val main = revision(reader.readLine())
            val index = revision(reader.readLine())
            val data = context.assets.open("shiguang/school_index.pb").use { it.readBytes() }
            Catalog(main, index, WarehouseIndex.decode(data), "随应用提供")
        }
        // 升级后旧下载缓存不能遮住随包新增的学校；已下载的更新版本仍优先。
        cached?.takeIf { it.index.version >= bundled.index.version } ?: bundled
    }.also { _catalog.value = it }

    private fun mirrorRefs(): Revisions {
        fun branch(name: String): String {
            val response = read("$MIRROR/branches/$name", 32_768).decodeToString()
            return revision(JsonParser.parseString(response).asJsonObject.getAsJsonObject("commit").get("id").asString)
        }
        return Revisions(branch("main"), branch("index-pb-release"))
    }

    private fun upstreamRefs(): Revisions {
        val advert = read("https://github.com/$REPO.git/info/refs?service=git-upload-pack", 1_048_576).decodeToString()
        fun branch(name: String) = revision(Regex("([0-9a-f]{40}) refs/heads/$name(?:[\\n\\u0000]|$)")
            .find(advert)?.groupValues?.get(1).orEmpty())
        return Revisions(branch("main"), branch("index-pb-release"))
    }

    private fun <T> fromSources(ref: String, path: String, decode: (ByteArray) -> T): Pair<T, String> {
        val mirror = "$MIRROR/raw/".toHttpUrl().newBuilder().apply {
            path.split('/').forEach { addPathSegment(it) }
            addQueryParameter("ref", ref)
        }.build()
        val upstream = "https://raw.githubusercontent.com/$REPO/$ref/".toHttpUrl().newBuilder().apply {
            path.split('/').forEach { addPathSegment(it) }
        }.build()
        val urls = listOf(mirror.toString() to "GitCode 国内镜像", upstream.toString() to "GitHub")
        return urls.firstNotNullOfOrNull { (url, source) -> attempt {
            decode(read(url, 1_048_576)) to source
        } } ?: throw IOException("拾光仓库中的文件暂不可用，请稍后重试")
    }

    private fun read(url: String, limit: Int): ByteArray {
        val request = Request.Builder().url(url).header("User-Agent", "ClassTime/Android").build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful || !response.request.url.isHttps || response.request.url.host != request.url.host) {
                throw IOException("仓库请求失败（${response.code}）")
            }
            val body = response.body ?: throw IOException("仓库文件为空")
            if (body.contentLength() > limit) throw IOException("仓库文件过大")
            ByteArrayOutputStream().use { output ->
                val input = body.byteStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (output.size() + count > limit) throw IOException("仓库文件过大")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        }
    }

    private fun revision(raw: String): String = raw.also { require(it.matches(Regex("[0-9a-f]{40}"))) }
    private inline fun <T> attempt(operation: () -> T): T? = try { operation() }
        catch (error: CancellationException) { throw error }
        catch (_: Exception) { null }

    companion object {
        private const val REPO = "ShiGuangSchedule/shiguang_warehouse"
        private const val MIRROR = "https://gitcode.com/api/v5/repos/$REPO"
        private val cacheGuard = Any()
    }
}
