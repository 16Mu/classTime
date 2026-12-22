package com.wind.ggbond.classtime.service.shiguang

import com.google.protobuf.CodedInputStream
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

internal data class SchoolAdapter(
    val id: String,
    val name: String,
    val category: Int,
    val scriptPath: String,
    val loginUrl: String,
    val description: String,
    val maintainer: String
)

internal data class WarehouseSchool(val id: String, val name: String, val initial: String, val adapters: List<SchoolAdapter>) {
    fun contributorSummary(): String =
        adapters.map { it.maintainer.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("、")
}

internal data class WarehouseIndex(val version: String, val schools: List<WarehouseSchool>) {
    companion object {
        private val versionFormat = Regex("TIME_[0-9]{14}_[0-9]{3}")

        fun decode(bytes: ByteArray): WarehouseIndex {
            val input = CodedInputStream.newInstance(bytes)
            var protocol = 0
            var version = ""
            val schools = mutableListOf<WarehouseSchool>()
            input.fields { tag ->
                when (tag) {
                    8 -> protocol = readInt32()
                    18 -> version = readStringRequireUtf8()
                    26 -> school(readByteArray())?.let(schools::add)
                    else -> skipField(tag)
                }
            }
            require(protocol == 2 && versionFormat.matches(version) && schools.isNotEmpty()) { "拾光索引版本或数据无效" }
            return WarehouseIndex(version, schools)
        }

        private fun school(bytes: ByteArray): WarehouseSchool? {
            var id = ""
            var name = ""
            var folder = ""
            var initial = ""
            val adapters = mutableListOf<ByteArray>()
            CodedInputStream.newInstance(bytes).fields { tag ->
                when (tag) {
                    10 -> id = readStringRequireUtf8()
                    18 -> name = readStringRequireUtf8()
                    26 -> initial = readStringRequireUtf8()
                    34 -> folder = readStringRequireUtf8()
                    42 -> adapters.add(readByteArray())
                    else -> skipField(tag)
                }
            }
            if (name.isBlank() || !safePath(folder)) return null
            val entries = adapters.mapNotNull { adapter(folder, it) }
            return WarehouseSchool(id, name, initial, entries).takeIf { entries.isNotEmpty() }
        }

        private fun adapter(folder: String, bytes: ByteArray): SchoolAdapter? {
            val values = Array(8) { "" }
            var category = 0
            CodedInputStream.newInstance(bytes).fields { tag ->
                when (tag) {
                    10, 18, 34, 42, 50, 58 -> values[tag ushr 3] = readStringRequireUtf8()
                    24 -> category = readEnum()
                    else -> skipField(tag)
                }
            }
            val path = values[4]
            val url = values[5].toHttpUrlOrNull()
            if (category !in 2..3 || values[1].isBlank() || values[2].isBlank() ||
                !safePath(path) || !path.endsWith(".js", ignoreCase = true) || url == null ||
                url.username.isNotEmpty() || url.password.isNotEmpty()) return null
            return SchoolAdapter(values[1], values[2], category, "resources/$folder/$path", url.toString(), values[6], values[7])
        }

        private fun safePath(path: String): Boolean = path.isNotEmpty() && path.length <= 250 &&
            path.split('/').all { it.isNotEmpty() && it != "." && it != ".." && '\\' !in it && '?' !in it && '#' !in it }

        private inline fun CodedInputStream.fields(consume: CodedInputStream.(Int) -> Unit) {
            while (!isAtEnd) {
                val tag = readTag()
                if (tag == 0) break
                consume(tag)
            }
        }
    }
}
