package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.wind.ggbond.classtime.data.datastore.DataStoreManager
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

private data class BatchDraftPayload(
    @SerializedName("version") val version: Int = CURRENT_DRAFT_VERSION,
    @SerializedName("scheduleId") val scheduleId: Long = 0L,
    @SerializedName("updatedAt") val updatedAt: Long = 0L,
    @SerializedName("courses") val courses: List<BatchCourseDraftDto> = emptyList()
)

private data class BatchCourseDraftDto(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("courseName") val courseName: String = "",
    @SerializedName("teacher") val teacher: String = "",
    @SerializedName("defaultClassroom") val defaultClassroom: String = "",
    @SerializedName("credit") val credit: Float? = null,
    @SerializedName("courseType") val courseType: String? = null,
    @SerializedName("courseCode") val courseCode: String = "",
    @SerializedName("note") val note: String = "",
    @SerializedName("isExpanded") val isExpanded: Boolean = false,
    @SerializedName("timeSlots") val timeSlots: List<BatchTimeSlotDraftDto> = emptyList()
)

private data class BatchTimeSlotDraftDto(
    @SerializedName("id") val id: Long = 0L,
    @SerializedName("dayOfWeek") val dayOfWeek: Int = 1,
    @SerializedName("startSection") val startSection: Int = 1,
    @SerializedName("sectionCount") val sectionCount: Int = 2,
    @SerializedName("classroom") val classroom: String = "",
    @SerializedName("customWeeks") val customWeeks: List<Int> = emptyList(),
    @SerializedName("customStartTime") val customStartTime: String? = null,
    @SerializedName("customEndTime") val customEndTime: String? = null
)

private const val CURRENT_DRAFT_VERSION = 1

/**
 * 批量添加课程草稿 JSON 编解码器（纯函数，便于 JVM 单元测试）。
 */
internal object BatchCourseDraftCodec {

    private val gson = Gson()
    private val clockFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

    fun encode(
        scheduleId: Long,
        courses: List<BatchCourseItem>,
        updatedAt: Long = System.currentTimeMillis()
    ): String {
        val payload = BatchDraftPayload(
            version = CURRENT_DRAFT_VERSION,
            scheduleId = scheduleId,
            updatedAt = updatedAt,
            courses = courses.map { course ->
                BatchCourseDraftDto(
                    id = course.id,
                    courseName = course.courseName,
                    teacher = course.teacher,
                    defaultClassroom = course.defaultClassroom,
                    credit = course.credit,
                    courseType = course.courseType,
                    courseCode = course.courseCode,
                    note = course.note,
                    isExpanded = course.isExpanded,
                    timeSlots = course.timeSlots.map { slot ->
                        BatchTimeSlotDraftDto(
                            id = slot.id,
                            dayOfWeek = slot.dayOfWeek,
                            startSection = slot.startSection,
                            sectionCount = slot.sectionCount,
                            classroom = slot.classroom,
                            customWeeks = slot.customWeeks,
                            customStartTime = slot.customStartTime?.format(clockFormatter),
                            customEndTime = slot.customEndTime?.format(clockFormatter)
                        )
                    }
                )
            }
        )
        return gson.toJson(payload)
    }

    /**
     * 解码草稿 JSON；遇到空串、损坏数据、不兼容版本或课表 ID 不匹配时返回 null。
     */
    fun decode(json: String?, expectedScheduleId: Long): List<BatchCourseItem>? {
        if (json.isNullOrBlank()) return null
        val payload = runCatching { gson.fromJson(json, BatchDraftPayload::class.java) }.getOrNull()
            ?: return null
        if (payload.version != CURRENT_DRAFT_VERSION) return null
        if (payload.scheduleId != expectedScheduleId) return null
        val rawCourses = payload.courses ?: return null
        val usedCourseIds = HashSet<Long>()
        val usedSlotIds = HashSet<Long>()

        return rawCourses.map { dto ->
            val courseId = dto.id.takeIf { it > 0L && usedCourseIds.add(it) }
                ?: nextBatchEntityId().also { usedCourseIds.add(it) }
            val slots = (dto.timeSlots ?: emptyList()).map { slotDto ->
                val slotId = slotDto.id.takeIf { it > 0L && usedSlotIds.add(it) }
                    ?: nextBatchEntityId().also { usedSlotIds.add(it) }
                val startClock = parseClock(slotDto.customStartTime)
                val endClock = parseClock(slotDto.customEndTime)
                val validCustom = startClock != null && endClock != null && endClock.isAfter(startClock)
                TimeSlot(
                    id = slotId,
                    dayOfWeek = slotDto.dayOfWeek.coerceIn(1, 7),
                    startSection = slotDto.startSection.coerceAtLeast(1),
                    sectionCount = slotDto.sectionCount.coerceAtLeast(1),
                    classroom = slotDto.classroom.orEmpty(),
                    customWeeks = (slotDto.customWeeks ?: emptyList()).filter { it >= 1 }.distinct().sorted(),
                    customStartTime = if (validCustom) startClock else null,
                    customEndTime = if (validCustom) endClock else null
                )
            }
            BatchCourseItem(
                id = courseId,
                courseName = dto.courseName.orEmpty(),
                teacher = dto.teacher.orEmpty(),
                defaultClassroom = dto.defaultClassroom.orEmpty(),
                credit = dto.credit?.takeIf { it > 0f },
                courseType = dto.courseType?.takeIf { it.isNotBlank() },
                courseCode = dto.courseCode.orEmpty(),
                timeSlots = slots,
                note = dto.note.orEmpty(),
                isExpanded = dto.isExpanded
            )
        }
    }

    private fun parseClock(value: String?): LocalTime? {
        if (value.isNullOrBlank()) return null
        return runCatching { LocalTime.parse(value.trim(), clockFormatter) }.getOrNull()
            ?: runCatching { LocalTime.parse(value.trim()) }.getOrNull()
    }
}

/**
 * 批量添加课程实时草稿持久化接口。
 */
interface IBatchCourseDraftStorage {
    suspend fun load(scheduleId: Long): List<BatchCourseItem>
    suspend fun save(scheduleId: Long, courses: List<BatchCourseItem>): Long
    suspend fun clear()
}

/**
 * 基于应用设置 DataStore 的实时草稿存储实现。
 * 复用 settingsDataStore，确保「清除所有数据」自动同步清理未提交草稿。
 */
@Singleton
class BatchCourseDraftStorage @Inject constructor(
    @ApplicationContext private val context: Context
) : IBatchCourseDraftStorage {

    companion object {
        private const val TAG = "BatchCourseDraft"
        private val BATCH_COURSE_DRAFT_JSON_KEY = stringPreferencesKey("batch_course_draft_json")
    }

    override suspend fun load(scheduleId: Long): List<BatchCourseItem> {
        return try {
            val prefs = DataStoreManager.getSettingsDataStore(context).data.first()
            val raw = prefs[BATCH_COURSE_DRAFT_JSON_KEY]
            BatchCourseDraftCodec.decode(raw, scheduleId).orEmpty()
        } catch (e: Exception) {
            AppLogger.w(TAG, "读取批量课程草稿失败: ${e.message}")
            emptyList()
        }
    }

    override suspend fun save(scheduleId: Long, courses: List<BatchCourseItem>): Long {
        val now = System.currentTimeMillis()
        try {
            DataStoreManager.getSettingsDataStore(context).edit { prefs ->
                if (courses.isEmpty()) {
                    prefs.remove(BATCH_COURSE_DRAFT_JSON_KEY)
                } else {
                    prefs[BATCH_COURSE_DRAFT_JSON_KEY] = BatchCourseDraftCodec.encode(
                        scheduleId = scheduleId,
                        courses = courses,
                        updatedAt = now
                    )
                }
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "保存批量课程草稿失败: ${e.message}")
        }
        return now
    }

    override suspend fun clear() {
        try {
            DataStoreManager.getSettingsDataStore(context).edit { prefs ->
                prefs.remove(BATCH_COURSE_DRAFT_JSON_KEY)
            }
        } catch (e: Exception) {
            AppLogger.w(TAG, "清空批量课程草稿失败: ${e.message}")
        }
    }
}
