package com.wind.ggbond.classtime.service

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.wind.ggbond.classtime.domain.notification.DeliveredRecord
import com.wind.ggbond.classtime.domain.notification.DismissedLiveRecord
import com.wind.ggbond.classtime.domain.notification.NotificationIdentity
import com.wind.ggbond.classtime.domain.notification.NotificationRuntimeSnapshot
import com.wind.ggbond.classtime.domain.notification.NotificationRuntimeStore
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SharedPreferencesNotificationRuntimeStore @Inject constructor(
    @ApplicationContext context: Context,
    private val gson: Gson,
) : NotificationRuntimeStore {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): NotificationRuntimeSnapshot {
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return NotificationRuntimeSnapshot()
        return try {
            val persisted = gson.fromJson(raw, PersistedRuntime::class.java)
                ?: return NotificationRuntimeSnapshot()
            val delivered = linkedMapOf<NotificationIdentity, DeliveredRecord>()
            persisted.delivered.orEmpty().forEach { item ->
                val sourceId = item.sourceId?.takeIf { it.isNotBlank() } ?: return@forEach
                val eventId = item.eventId?.takeIf { it.isNotBlank() } ?: return@forEach
                delivered[NotificationIdentity(sourceId, eventId)] = DeliveredRecord(
                    expiresAtMillis = item.expiresAtMillis,
                    triggerAtMillis = item.triggerAtMillis,
                    contentHash = item.contentHash,
                )
            }
            val dismissedLive = persisted.dismissedLive?.let { dismissed ->
                val sourceId = dismissed.sourceId?.takeIf { it.isNotBlank() } ?: return@let null
                val eventId = dismissed.eventId?.takeIf { it.isNotBlank() } ?: return@let null
                DismissedLiveRecord(
                    sourceId = sourceId,
                    eventId = eventId,
                    dedupKey = dismissed.dedupKey?.takeIf { it.isNotBlank() },
                    expiresAtMillis = dismissed.expiresAtMillis,
                )
            }
            NotificationRuntimeSnapshot(
                generation = persisted.generation,
                armedTriggerAtMillis = persisted.armedTriggerAtMillis,
                armedGeneration = persisted.armedGeneration,
                delivered = delivered,
                dismissedLive = dismissedLive,
            )
        } catch (error: Exception) {
            AppLogger.w(TAG, "读取课程通知运行态失败，已重置默认状态: ${error.message}")
            NotificationRuntimeSnapshot()
        }
    }

    override fun write(snapshot: NotificationRuntimeSnapshot) {
        val persisted = PersistedRuntime(
            generation = snapshot.generation,
            armedTriggerAtMillis = snapshot.armedTriggerAtMillis,
            armedGeneration = snapshot.armedGeneration,
            delivered = snapshot.delivered.map { (identity, record) ->
                PersistedDelivered(
                    sourceId = identity.sourceId,
                    eventId = identity.eventId,
                    expiresAtMillis = record.expiresAtMillis,
                    triggerAtMillis = record.triggerAtMillis,
                    contentHash = record.contentHash,
                )
            },
            dismissedLive = snapshot.dismissedLive?.let { dismissed ->
                PersistedDismissedLive(
                    sourceId = dismissed.sourceId,
                    eventId = dismissed.eventId,
                    dedupKey = dismissed.dedupKey,
                    expiresAtMillis = dismissed.expiresAtMillis,
                )
            },
        )
        // 同步提交，确保进程被杀后代次与触发时刻仍保持一致。
        prefs.edit().putString(KEY_SNAPSHOT, gson.toJson(persisted)).commit()
    }

    override fun clear() {
        prefs.edit().clear().commit()
    }

    private data class PersistedRuntime(
        @SerializedName("generation") val generation: Long = 0L,
        @SerializedName("armedTriggerAtMillis") val armedTriggerAtMillis: Long? = null,
        @SerializedName("armedGeneration") val armedGeneration: Long? = null,
        @SerializedName("delivered") val delivered: List<PersistedDelivered>? = null,
        @SerializedName("dismissedLive") val dismissedLive: PersistedDismissedLive? = null,
    )

    private data class PersistedDelivered(
        @SerializedName("sourceId") val sourceId: String? = null,
        @SerializedName("eventId") val eventId: String? = null,
        @SerializedName("expiresAtMillis") val expiresAtMillis: Long = 0L,
        @SerializedName("triggerAtMillis") val triggerAtMillis: Long = 0L,
        @SerializedName("contentHash") val contentHash: Int = 0,
    )

    private data class PersistedDismissedLive(
        @SerializedName("sourceId") val sourceId: String? = null,
        @SerializedName("eventId") val eventId: String? = null,
        @SerializedName("dedupKey") val dedupKey: String? = null,
        @SerializedName("expiresAtMillis") val expiresAtMillis: Long = 0L,
    )

    companion object {
        private const val TAG = "NotificationRuntimeStore"
        private const val PREFS_NAME = "course_notification_runtime"
        private const val KEY_SNAPSHOT = "snapshot_json"
    }
}
