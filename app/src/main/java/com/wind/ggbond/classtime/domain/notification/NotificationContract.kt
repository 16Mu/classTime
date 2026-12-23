package com.wind.ggbond.classtime.domain.notification

import java.time.ZoneId

data class CourseNotificationPolicy(
    val enabled: Boolean = false,
    val leadMinutes: Int = DEFAULT_LEAD_MINUTES,
    val headsUpEnabled: Boolean = true,
    val liveEnabled: Boolean = true,
) {
    val sanitizedLeadMinutes: Int
        get() = leadMinutes.coerceAtLeast(0)

    companion object {
        const val DEFAULT_LEAD_MINUTES = 10
        const val MIN_UI_LEAD_MINUTES = 5
        const val MAX_UI_LEAD_MINUTES = 60
    }
}

data class NotificationCapabilities(
    val notificationsEnabled: Boolean,
    val liveSupported: Boolean,
)

sealed interface NotificationDestination {
    data object MainTimetable : NotificationDestination
    data class CourseDetail(val courseId: Long) : NotificationDestination
}

enum class NotificationLifecycle {
    ONE_SHOT,
    ONGOING_LIVE,
}

enum class NotificationStatus {
    UPCOMING,
    ONGOING,
    ENDING_SOON,
    NEXT_UP,
}

data class NotificationIdentity(
    val sourceId: String,
    val eventId: String,
)

data class NotificationContent(
    val sourceId: String,
    val eventId: String,
    val title: String,
    val body: String,
    val status: NotificationStatus,
    val startMillis: Long,
    val endMillis: Long,
    val countdownTargetMillis: Long? = null,
    val destination: NotificationDestination = NotificationDestination.MainTimetable,
    val lifecycle: NotificationLifecycle = NotificationLifecycle.ONE_SHOT,
    val dedupKey: String? = null,
) {
    val identity: NotificationIdentity
        get() = NotificationIdentity(sourceId, eventId)
}

data class ScheduledNotificationEvent(
    val content: NotificationContent,
    val triggerAtMillis: Long,
    val fireUntilMillis: Long,
    val retainUntilMillis: Long,
)

data class NotificationSourceEvaluation(
    val sourceId: String,
    val oneShotEvents: List<ScheduledNotificationEvent> = emptyList(),
    val activeLive: NotificationContent? = null,
    val liveOccurrence: NotificationContent? = null,
    val suppressedDedupKeys: Set<String> = emptySet(),
    val nextEvaluationMillis: Long? = null,
)

interface NotificationSource {
    val sourceIds: Set<String>
    suspend fun evaluate(
        nowMillis: Long,
        zone: ZoneId,
        policy: CourseNotificationPolicy,
        capabilities: NotificationCapabilities,
    ): List<NotificationSourceEvaluation>
}

interface NotificationPolicyProvider {
    suspend fun readPolicy(): CourseNotificationPolicy
}

interface NotificationRenderer {
    fun capabilities(policy: CourseNotificationPolicy): NotificationCapabilities
    fun activeOwnedIdentities(sourceId: String): Set<NotificationIdentity>
    fun cancelLegacyCourseNotifications()
    fun renderOneShot(content: NotificationContent, policy: CourseNotificationPolicy)
    fun renderLive(content: NotificationContent, nowMillis: Long)
    fun cancel(identity: NotificationIdentity)
}

interface NotificationTriggerScheduler {
    fun arm(triggerAtMillis: Long, generation: Long)
    fun disarm(previousGeneration: Long?, previousTriggerAtMillis: Long?)
}

data class DeliveredRecord(
    val expiresAtMillis: Long,
    val triggerAtMillis: Long,
    val contentHash: Int,
)

data class DismissedLiveRecord(
    val sourceId: String,
    val eventId: String,
    val dedupKey: String?,
    val expiresAtMillis: Long,
)

data class NotificationRuntimeSnapshot(
    val generation: Long = 0L,
    val armedTriggerAtMillis: Long? = null,
    val armedGeneration: Long? = null,
    val delivered: Map<NotificationIdentity, DeliveredRecord> = emptyMap(),
    val dismissedLive: DismissedLiveRecord? = null,
)

interface NotificationRuntimeStore {
    fun read(): NotificationRuntimeSnapshot
    fun write(snapshot: NotificationRuntimeSnapshot)
    fun clear()
}

object CourseNotificationSources {
    const val REMINDER = "course.reminder"
    const val LIVE = "course.live"
}
