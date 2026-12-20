package com.wind.ggbond.classtime.ui.theme

import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.wind.ggbond.classtime.util.AppLogger
import java.util.UUID

@Immutable
data class BackgroundScheme(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "自定义背景",
    val uri: String,
    val seedColor: Int = DEFAULT_SEED_COLOR,
    val createdAt: Long = System.currentTimeMillis(),
    val timetableOnly: Boolean = false,
    val courseColors: Map<String, String> = emptyMap(),
    val lightScrimTransparency: Float = 0.40f,
    val darkScrimTransparency: Float = 0.25f,
    val blurRadius: Int = 0,
) {
    companion object {
        const val DEFAULT_SEED_COLOR = 0xFFD4A574.toInt()

        internal fun readRecords(json: String?, legacyBlur: Int = 0, legacyIndex: Int = -1): List<BackgroundScheme?> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                JsonParser.parseString(json).asJsonArray.mapIndexed { index, element ->
                    try {
                        val obj = if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
                            JsonParser.parseString(element.asString).asJsonObject
                        } else element.asJsonObject
                        val type = obj.get("type")?.takeUnless { it.isJsonNull }?.asString
                        val uri = obj.get("uri")?.asString
                        if (uri.isNullOrBlank() || (type != null && !type.equals("image", ignoreCase = true))) {
                            return@mapIndexed null
                        }
                        BackgroundScheme(
                            id = obj.get("id")?.takeUnless { it.isJsonNull }?.asString ?: uri,
                            name = obj.get("name")?.takeUnless { it.isJsonNull }?.asString ?: "自定义背景",
                            uri = uri,
                            seedColor = obj.get("seedColor")?.asInt ?: DEFAULT_SEED_COLOR,
                            createdAt = obj.get("createdAt")?.asLong ?: 0L,
                            timetableOnly = obj.get("timetableOnly")?.asBoolean ?: false,
                            courseColors = obj.getAsJsonObject("courseColors")?.entrySet()
                                ?.associate { it.key to it.value.asString }.orEmpty(),
                            lightScrimTransparency = obj.get("lightScrimTransparency")?.asFloat?.coerceIn(0f, 1f) ?: 0.40f,
                            darkScrimTransparency = obj.get("darkScrimTransparency")?.asFloat?.coerceIn(0f, 1f) ?: 0.25f,
                            blurRadius = (obj.get("blurRadius")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
                                ?: if (index == legacyIndex) legacyBlur else 0).coerceIn(0, 100),
                        )
                    } catch (e: RuntimeException) {
                        AppLogger.w("BackgroundScheme", "忽略无效壁纸记录：${e.message}")
                        null
                    }
                }
            } catch (e: RuntimeException) {
                AppLogger.w("BackgroundScheme", "无法读取壁纸列表：${e.message}")
                emptyList()
            }
        }

        fun toJsonArray(schemes: List<BackgroundScheme>): String = JsonArray().apply {
            for (scheme in schemes) add(JsonObject().apply {
                addProperty("id", scheme.id)
                addProperty("name", scheme.name)
                addProperty("uri", scheme.uri)
                addProperty("seedColor", scheme.seedColor)
                addProperty("createdAt", scheme.createdAt)
                addProperty("timetableOnly", scheme.timetableOnly)
                add("courseColors", Gson().toJsonTree(scheme.courseColors))
                addProperty("lightScrimTransparency", scheme.lightScrimTransparency)
                addProperty("darkScrimTransparency", scheme.darkScrimTransparency)
                addProperty("blurRadius", scheme.blurRadius.coerceIn(0, 100))
            })
        }.toString()
    }
}

@Immutable
internal data class WallpaperLibrary(
    val images: List<BackgroundScheme> = emptyList(),
    val selectedId: String? = null,
    val enabled: Boolean = false,
    val defaultCourseColors: Map<String, String> = emptyMap(),
) {
    val selected: BackgroundScheme? get() = images.firstOrNull { it.id == selectedId }
    val active: BackgroundScheme? get() = selected.takeIf { enabled }
    val seedColor: Int get() = active?.seedColor ?: BackgroundScheme.DEFAULT_SEED_COLOR

    fun courseTheme(scheduleId: Long): WallpaperCourseTheme {
        val prefix = "$scheduleId:"
        val colors = active?.courseColors ?: defaultCourseColors
        return WallpaperCourseTheme(seedColor, colors.filterKeys { it.startsWith(prefix) }
            .mapKeys { it.key.removePrefix(prefix) }, active != null)
    }

    companion object {
        fun read(json: String?, selectedId: String?, legacyIndex: Int, enabled: Boolean, legacyBlur: Int = 0): WallpaperLibrary {
            // 旧版选中项使用原始列表下标，必须在过滤失效记录前定位。
            val records = BackgroundScheme.readRecords(json, legacyBlur, legacyIndex)
            val images = records.filterNotNull()
            val selected = if (selectedId != null) images.firstOrNull { it.id == selectedId }
                else records.getOrNull(legacyIndex)
            return WallpaperLibrary(images, (selected ?: images.firstOrNull())?.id, enabled && selected != null)
        }
    }
}

@Immutable
internal data class WallpaperCourseTheme(
    val seedColor: Int,
    val manualColors: Map<String, String>,
    val fromWallpaper: Boolean,
)
