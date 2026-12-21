package com.wind.ggbond.classtime.domain.notification

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

class NotificationCoordinator(
    private val sources: List<NotificationSource>,
    private val policyProvider: NotificationPolicyProvider,
    private val renderer: NotificationRenderer,
    private val triggerScheduler: NotificationTriggerScheduler,
    private val runtimeStore: NotificationRuntimeStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
) {
    private val lock = Mutex()
    private val ownedSourceIds: Set<String> = sources.flatMapTo(linkedSetOf()) { it.sourceIds }

    suspend fun cancelAll() = lock.withLock {
        val state = runtimeStore.read()
        disableLocked(state)
    }

    suspend fun clearDismissedLive() = lock.withLock {
        val state = runtimeStore.read()
        if (state.dismissedLive != null) {
            runtimeStore.write(state.copy(dismissedLive = null))
        }
    }

    suspend fun dismissLive(
        identity: NotificationIdentity,
        expiresAtMillis: Long,
        dedupKey: String? = null,
    ) = lock.withLock {
        if (identity.sourceId !in ownedSourceIds) return@withLock
        val now = clock()
        val state = runtimeStore.read()
        val activeDelivered = state.delivered.filterValues { it.expiresAtMillis > now }
        val nextDismissed = if (expiresAtMillis > now) {
            DismissedLiveRecord(
                sourceId = identity.sourceId,
                eventId = identity.eventId,
                dedupKey = dedupKey,
                expiresAtMillis = expiresAtMillis,
            )
        } else {
            state.dismissedLive?.takeIf { it.expiresAtMillis > now }
        }
        runtimeStore.write(
            state.copy(
                delivered = activeDelivered,
                dismissedLive = nextDismissed,
            )
        )
        renderer.cancel(identity)
    }

    suspend fun syncAll() = lock.withLock {
        evaluateLocked(deliveryWindowStart = null, expectedGeneration = null)
    }

    suspend fun deliver(scheduledTriggerAtMillis: Long, generation: Long) = lock.withLock {
        evaluateLocked(deliveryWindowStart = scheduledTriggerAtMillis, expectedGeneration = generation)
    }

    private suspend fun evaluateLocked(
        deliveryWindowStart: Long?,
        expectedGeneration: Long?,
    ) {
        val state = runtimeStore.read()
        if (expectedGeneration != null) {
            if (
                deliveryWindowStart == null ||
                deliveryWindowStart <= 0L ||
                expectedGeneration != state.armedGeneration ||
                deliveryWindowStart != state.armedTriggerAtMillis
            ) {
                return
            }
        }

        val now = clock()
        val delivered = state.delivered
            .filterValues { it.expiresAtMillis > now }
            .toMutableMap()
        var dismissedLive = state.dismissedLive

        var policy = policyProvider.readPolicy()
        if (!policy.enabled) {
            disableLocked(state)
            return
        }
        val zone = zoneProvider()
        var capabilities = renderer.capabilities(policy)
        var evaluations = evaluateSources(now, zone, policy, capabilities)

        // DataStore 与 Room 不共享事务：发布通知前重新读取策略，关闭开关优先取消当前代次。
        val latestPolicy = policyProvider.readPolicy()
        if (!latestPolicy.enabled) {
            disableLocked(state)
            return
        }
        if (latestPolicy != policy) {
            policy = latestPolicy
            capabilities = renderer.capabilities(policy)
            evaluations = evaluateSources(now, zone, policy, capabilities)
            val confirmedPolicy = policyProvider.readPolicy()
            if (!confirmedPolicy.enabled) {
                disableLocked(state)
                return
            }
            policy = confirmedPolicy
        }
        renderer.cancelLegacyCourseNotifications()

        val activeOwnedBySource = ownedSourceIds.associateWith { sourceId ->
            renderer.activeOwnedIdentities(sourceId)
        }

        val currentLives = evaluations.mapNotNull { it.liveOccurrence ?: it.activeLive }
            .filter { it.sourceId in ownedSourceIds }
        val activeLives = if (capabilities.liveSupported && capabilities.notificationsEnabled) {
            evaluations.mapNotNull { it.activeLive }.filter { it.sourceId in ownedSourceIds }
        } else {
            emptyList()
        }
        val dismissedCurrentLive = dismissedLive?.let { dismissed ->
            currentLives.firstOrNull { live ->
                live.sourceId == dismissed.sourceId && live.eventId == dismissed.eventId
            }
        }
        dismissedLive = when {
            dismissedCurrentLive != null -> dismissedLive.copy(
                dedupKey = dismissedCurrentLive.dedupKey,
                expiresAtMillis = dismissedCurrentLive.endMillis,
            )
            dismissedLive != null && dismissedLive.expiresAtMillis <= now -> null
            else -> dismissedLive
        }

        val suppressedDedupKeys = linkedSetOf<String>()
        evaluations.forEach { eval ->
            suppressedDedupKeys.addAll(eval.suppressedDedupKeys)
        }
        dismissedLive?.dedupKey?.let { suppressedDedupKeys.add(it) }

        val renderedLiveIdsBySource = linkedMapOf<String, MutableSet<NotificationIdentity>>()
        activeLives.forEach { live ->
            live.dedupKey?.let { suppressedDedupKeys.add(it) }
            val isDismissed = dismissedLive != null &&
                dismissedLive.sourceId == live.sourceId &&
                dismissedLive.eventId == live.eventId
            if (isDismissed) {
                renderer.cancel(live.identity)
                delivered.remove(live.identity)
            } else {
                val activeOwned = activeOwnedBySource[live.sourceId].orEmpty()
                val contentHash = contentFingerprint(live)
                val prev = delivered[live.identity]
                val needsRender = live.identity !in activeOwned ||
                    prev == null ||
                    prev.contentHash != contentHash ||
                    prev.triggerAtMillis != live.startMillis
                if (needsRender) {
                    renderer.renderLive(live, now)
                    delivered[live.identity] = DeliveredRecord(
                        expiresAtMillis = live.endMillis,
                        triggerAtMillis = live.startMillis,
                        contentHash = contentHash,
                    )
                }
                renderedLiveIdsBySource
                    .getOrPut(live.sourceId) { linkedSetOf() }
                    .add(live.identity)
            }
        }

        val oneShotEventsBySource = linkedMapOf<String, MutableMap<NotificationIdentity, ScheduledNotificationEvent>>()
        evaluations.forEach { eval ->
            if (eval.sourceId !in ownedSourceIds) return@forEach
            val map = oneShotEventsBySource.getOrPut(eval.sourceId) { linkedMapOf() }
            eval.oneShotEvents.forEach { event ->
                map[event.content.identity] = event
            }
        }

        // 按来源独立撤销不再有效的通知（含课表切换、课程删改/合并、改期到未来、实时通知接管与过期）。
        ownedSourceIds.forEach { sourceId ->
            val activeOwned = activeOwnedBySource[sourceId].orEmpty()
            val renderedLiveIds = renderedLiveIdsBySource[sourceId].orEmpty()
            val eventsById = oneShotEventsBySource[sourceId].orEmpty()

            activeOwned.forEach { identity ->
                if (identity in renderedLiveIds) return@forEach
                val event = eventsById[identity]
                val stillValidOneShot = event != null &&
                    event.triggerAtMillis <= now &&
                    now < event.retainUntilMillis &&
                    (event.content.dedupKey == null || event.content.dedupKey !in suppressedDedupKeys)
                if (!stillValidOneShot) {
                    renderer.cancel(identity)
                }
            }
        }

        // 处理所有来源的一次性事件投递、改期重放清理与原位更新。
        ownedSourceIds.forEach { sourceId ->
            val activeOwned = activeOwnedBySource[sourceId].orEmpty()
            val events = oneShotEventsBySource[sourceId]?.values.orEmpty()

            events.forEach { event ->
                val identity = event.content.identity
                if (event.triggerAtMillis > now) {
                    val prev = delivered[identity]
                    if (prev != null && prev.triggerAtMillis != event.triggerAtMillis) {
                        delivered.remove(identity)
                    }
                    return@forEach
                }

                val dedupKey = event.content.dedupKey
                if (dedupKey != null && dedupKey in suppressedDedupKeys) {
                    return@forEach
                }

                val contentHash = contentFingerprint(event.content)
                val prev = delivered[identity]
                val expiresAt = maxOf(event.fireUntilMillis, event.retainUntilMillis)

                if (prev == null) {
                    if (now < event.fireUntilMillis && capabilities.notificationsEnabled) {
                        renderer.renderOneShot(event.content, policy)
                        delivered[identity] = DeliveredRecord(
                            expiresAtMillis = expiresAt,
                            triggerAtMillis = event.triggerAtMillis,
                            contentHash = contentHash,
                        )
                    }
                } else if (
                    identity in activeOwned &&
                    now < event.retainUntilMillis &&
                    (prev.contentHash != contentHash || prev.triggerAtMillis != event.triggerAtMillis)
                ) {
                    if (capabilities.notificationsEnabled) {
                        renderer.renderOneShot(event.content, policy)
                        delivered[identity] = DeliveredRecord(
                            expiresAtMillis = expiresAt,
                            triggerAtMillis = event.triggerAtMillis,
                            contentHash = contentHash,
                        )
                    }
                }
            }
        }

        val nextTrigger = evaluations.asSequence()
            .mapNotNull { it.nextEvaluationMillis }
            .filter { it > now }
            .minOrNull()

        val nextGeneration = state.generation + 1L
        val nextSnapshot = NotificationRuntimeSnapshot(
            generation = nextGeneration,
            armedTriggerAtMillis = nextTrigger,
            armedGeneration = if (nextTrigger != null) nextGeneration else null,
            delivered = delivered.toMap(),
            dismissedLive = dismissedLive,
        )

        if (state.armedGeneration != null || state.armedTriggerAtMillis != null) {
            triggerScheduler.disarm(state.armedGeneration, state.armedTriggerAtMillis)
        }
        runtimeStore.write(nextSnapshot)
        if (nextTrigger != null) {
            triggerScheduler.arm(nextTrigger, nextGeneration)
        }
    }

    private suspend fun evaluateSources(
        nowMillis: Long,
        zone: ZoneId,
        policy: CourseNotificationPolicy,
        capabilities: NotificationCapabilities,
    ): List<NotificationSourceEvaluation> = buildList {
        sources.forEach { source ->
            addAll(source.evaluate(nowMillis, zone, policy, capabilities))
        }
    }

    private fun disableLocked(state: NotificationRuntimeSnapshot) {
        triggerScheduler.disarm(state.armedGeneration, state.armedTriggerAtMillis)
        renderer.cancelLegacyCourseNotifications()
        ownedSourceIds.forEach { sourceId ->
            renderer.activeOwnedIdentities(sourceId).forEach { identity ->
                renderer.cancel(identity)
            }
        }
        runtimeStore.write(
            NotificationRuntimeSnapshot(
                generation = state.generation + 1L,
                armedTriggerAtMillis = null,
                armedGeneration = null,
                delivered = emptyMap(),
                dismissedLive = null,
            )
        )
    }

    private fun contentFingerprint(content: NotificationContent): Int {
        var result = content.sourceId.hashCode()
        result = 31 * result + content.eventId.hashCode()
        result = 31 * result + content.title.hashCode()
        result = 31 * result + content.body.hashCode()
        result = 31 * result + content.status.name.hashCode()
        result = 31 * result + content.startMillis.hashCode()
        result = 31 * result + content.endMillis.hashCode()
        result = 31 * result + (content.countdownTargetMillis?.hashCode() ?: 0)
        result = 31 * result + when (val dest = content.destination) {
            NotificationDestination.MainTimetable -> 1
            is NotificationDestination.CourseDetail -> 31 * 2 + dest.courseId.hashCode()
        }
        result = 31 * result + content.lifecycle.name.hashCode()
        result = 31 * result + (content.dedupKey?.hashCode() ?: 0)
        return result
    }
}
