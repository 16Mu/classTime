package com.wind.ggbond.classtime.domain.notification

import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.data.local.entity.CourseAdjustment
import com.wind.ggbond.classtime.data.local.entity.Schedule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class NotificationCoordinatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val monday: LocalDate = LocalDate.of(2026, 12, 7)

    private val schedule1 = Schedule(
        id = 1L,
        name = "2026秋",
        startDate = monday,
        endDate = monday.plusWeeks(20).minusDays(1),
        totalWeeks = 20,
        isCurrent = true,
    )

    private val schedule2 = Schedule(
        id = 2L,
        name = "2027春",
        startDate = monday,
        endDate = monday.plusWeeks(20).minusDays(1),
        totalWeeks = 20,
        isCurrent = true,
    )

    private val times = listOf(
        ClassTime(sectionNumber = 1, startTime = LocalTime.of(8, 0), endTime = LocalTime.of(8, 45)),
        ClassTime(sectionNumber = 2, startTime = LocalTime.of(8, 55), endTime = LocalTime.of(9, 40)),
        ClassTime(sectionNumber = 3, startTime = LocalTime.of(10, 0), endTime = LocalTime.of(10, 45)),
        ClassTime(sectionNumber = 4, startTime = LocalTime.of(10, 55), endTime = LocalTime.of(11, 40)),
    )

    private fun epoch(date: LocalDate, hour: Int, minute: Int, second: Int = 0): Long =
        date.atTime(hour, minute, second).atZone(zone).toInstant().toEpochMilli()

    private fun course(
        id: Long = 1L,
        scheduleId: Long = schedule1.id,
        name: String = "高等数学",
        classroom: String = "A101",
        dayOfWeek: Int = 1,
        startSection: Int = 1,
        sectionCount: Int = 2,
        weeks: List<Int> = listOf(1),
        customStartTime: LocalTime? = null,
        customEndTime: LocalTime? = null,
    ) = Course(
        id = id,
        scheduleId = scheduleId,
        courseName = name,
        classroom = classroom,
        dayOfWeek = dayOfWeek,
        startSection = startSection,
        sectionCount = sectionCount,
        weeks = weeks,
        customStartTime = customStartTime,
        customEndTime = customEndTime,
    )

    // ===================== Pure-Kotlin Fakes =====================

    private class FakePolicyProvider(
        var policy: CourseNotificationPolicy = CourseNotificationPolicy(
            enabled = true,
            leadMinutes = 10,
            headsUpEnabled = true,
        ),
    ) : NotificationPolicyProvider {
        var onRead: (() -> CourseNotificationPolicy)? = null
        override suspend fun readPolicy(): CourseNotificationPolicy = onRead?.invoke() ?: policy
    }

    private class FakeRenderer(
        var notificationsEnabled: Boolean = true,
        var liveSupported: Boolean = false,
    ) : NotificationRenderer {
        val active = linkedMapOf<NotificationIdentity, NotificationContent>()
        val oneShotRenders = mutableListOf<Pair<NotificationContent, CourseNotificationPolicy>>()
        val liveRenders = mutableListOf<Pair<NotificationContent, Long>>()
        val cancels = mutableListOf<NotificationIdentity>()
        var legacyCancelCount = 0

        override fun capabilities(policy: CourseNotificationPolicy): NotificationCapabilities =
            NotificationCapabilities(
                notificationsEnabled = notificationsEnabled,
                liveSupported = notificationsEnabled && liveSupported,
            )

        override fun activeOwnedIdentities(sourceId: String): Set<NotificationIdentity> =
            active.keys.filter { it.sourceId == sourceId }.toSet()

        override fun cancelLegacyCourseNotifications() {
            legacyCancelCount++
        }

        override fun renderOneShot(content: NotificationContent, policy: CourseNotificationPolicy) {
            oneShotRenders += content to policy
            active[content.identity] = content
        }

        override fun renderLive(content: NotificationContent, nowMillis: Long) {
            liveRenders += content to nowMillis
            active[content.identity] = content
        }

        override fun cancel(identity: NotificationIdentity) {
            cancels += identity
            active.remove(identity)
        }
    }

    private data class ArmRecord(val triggerAtMillis: Long, val generation: Long)
    private data class DisarmRecord(val previousGeneration: Long?, val previousTriggerAtMillis: Long?)

    private class FakeTriggerScheduler : NotificationTriggerScheduler {
        val armCalls = mutableListOf<ArmRecord>()
        val disarmCalls = mutableListOf<DisarmRecord>()
        var currentArmed: ArmRecord? = null

        override fun arm(triggerAtMillis: Long, generation: Long) {
            val record = ArmRecord(triggerAtMillis, generation)
            currentArmed = record
            armCalls += record
        }

        override fun disarm(previousGeneration: Long?, previousTriggerAtMillis: Long?) {
            disarmCalls += DisarmRecord(previousGeneration, previousTriggerAtMillis)
            if (
                currentArmed?.generation == previousGeneration &&
                currentArmed?.triggerAtMillis == previousTriggerAtMillis
            ) {
                currentArmed = null
            }
        }
    }

    private class FakeRuntimeStore(
        var snapshot: NotificationRuntimeSnapshot = NotificationRuntimeSnapshot(),
    ) : NotificationRuntimeStore {
        override fun read(): NotificationRuntimeSnapshot = snapshot
        override fun write(snapshot: NotificationRuntimeSnapshot) {
            this.snapshot = snapshot
        }

        override fun clear() {
            snapshot = NotificationRuntimeSnapshot()
        }
    }

    private class FakeTimetableSource(
        var snapshot: TimetableSnapshot?,
    ) : NotificationSource {
        var onEvaluate: (() -> Unit)? = null

        override val sourceIds: Set<String> = setOf(
            CourseNotificationSources.REMINDER,
            CourseNotificationSources.LIVE,
        )

        override suspend fun evaluate(
            nowMillis: Long,
            zone: ZoneId,
            policy: CourseNotificationPolicy,
            capabilities: NotificationCapabilities,
        ): List<NotificationSourceEvaluation> {
            onEvaluate?.invoke()
            val current = snapshot ?: return listOf(
                NotificationSourceEvaluation(sourceId = CourseNotificationSources.REMINDER),
                NotificationSourceEvaluation(sourceId = CourseNotificationSources.LIVE),
            )
            return CourseNotificationDomainResolver.evaluate(
                snapshot = current,
                nowMillis = nowMillis,
                zone = zone,
                policy = policy,
                capabilities = capabilities,
            )
        }
    }

    private class FakeCustomSource(
        override val sourceIds: Set<String>,
        var evaluator: (Long, ZoneId, CourseNotificationPolicy, NotificationCapabilities) -> List<NotificationSourceEvaluation>,
    ) : NotificationSource {
        override suspend fun evaluate(
            nowMillis: Long,
            zone: ZoneId,
            policy: CourseNotificationPolicy,
            capabilities: NotificationCapabilities,
        ): List<NotificationSourceEvaluation> = evaluator(nowMillis, zone, policy, capabilities)
    }

    private inner class Harness(
        courses: List<Course> = listOf(course()),
        adjustments: List<CourseAdjustment> = emptyList(),
        schedule: Schedule = schedule1,
        initialNow: Long = epoch(monday, 7, 40),
        policy: CourseNotificationPolicy = CourseNotificationPolicy(
            enabled = true,
            leadMinutes = 10,
            headsUpEnabled = true,
        ),
        liveSupported: Boolean = false,
        notificationsEnabled: Boolean = true,
    ) {
        var now: Long = initialNow
        var currentZone: ZoneId = zone
        val source = FakeTimetableSource(TimetableSnapshot(schedule, courses, adjustments, times))
        val policyProvider = FakePolicyProvider(policy)
        val renderer = FakeRenderer(notificationsEnabled = notificationsEnabled, liveSupported = liveSupported)
        val triggerScheduler = FakeTriggerScheduler()
        val runtimeStore = FakeRuntimeStore()

        fun createCoordinator(store: NotificationRuntimeStore = runtimeStore): NotificationCoordinator =
            NotificationCoordinator(
                sources = listOf(source),
                policyProvider = policyProvider,
                renderer = renderer,
                triggerScheduler = triggerScheduler,
                runtimeStore = store,
                clock = { now },
                zoneProvider = { currentZone },
            )

        val coordinator: NotificationCoordinator = createCoordinator()
    }

    // ===================== Tests =====================

    @Test
    fun `master switch OFF bumps generation, disarms trigger, cancels owned notifications, and leaves unrelated sources untouched`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 52),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = true,
        )
        val unrelated = NotificationContent(
            sourceId = "exam.reminder",
            eventId = "exam:99",
            title = "期末考试",
            body = "明天 09:00",
            status = NotificationStatus.UPCOMING,
            startMillis = epoch(monday, 9, 0),
            endMillis = epoch(monday, 11, 0),
        )
        h.renderer.active[unrelated.identity] = unrelated

        // Enable and render live notification + arm next trigger
        h.coordinator.syncAll()
        val liveId = NotificationIdentity(CourseNotificationSources.LIVE, "1:1:1:LIVE")
        assertTrue(liveId in h.renderer.active)
        assertTrue(unrelated.identity in h.renderer.active)
        val armedBefore = requireNotNull(h.triggerScheduler.currentArmed)
        val genBefore = h.runtimeStore.snapshot.generation

        // Turn master switch OFF
        h.policyProvider.policy = h.policyProvider.policy.copy(enabled = false)
        h.coordinator.syncAll()

        assertEquals(genBefore + 1L, h.runtimeStore.snapshot.generation)
        assertNull(h.runtimeStore.snapshot.armedTriggerAtMillis)
        assertNull(h.runtimeStore.snapshot.armedGeneration)
        assertNull(h.triggerScheduler.currentArmed)
        assertEquals(
            DisarmRecord(armedBefore.generation, armedBefore.triggerAtMillis),
            h.triggerScheduler.disarmCalls.last(),
        )
        assertFalse(liveId in h.renderer.active)
        assertTrue(liveId in h.renderer.cancels)
        assertTrue("其他来源通知不得被误撤销", unrelated.identity in h.renderer.active)
        assertFalse(unrelated.identity in h.renderer.cancels)

        // Turn master switch ON -> re-evaluates snapshot, renders in-window live, arms next trigger
        h.policyProvider.policy = h.policyProvider.policy.copy(enabled = true)
        h.coordinator.syncAll()

        assertTrue(liveId in h.renderer.active)
        assertNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 8, 0), h.triggerScheduler.currentArmed!!.triggerAtMillis)
        assertEquals(h.runtimeStore.snapshot.generation, h.triggerScheduler.currentArmed!!.generation)
    }

    @Test
    fun `changing global lead minutes re-evaluates immediately and surfaces newly in-window course`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 5),
            liveSupported = false,
        )

        h.coordinator.syncAll()
        assertTrue("提前 5 分钟时 07:50 尚未进入窗口", h.renderer.active.isEmpty())
        assertEquals(epoch(monday, 7, 55), h.triggerScheduler.currentArmed?.triggerAtMillis)

        // Change lead minutes from 5 -> 15
        h.policyProvider.policy = h.policyProvider.policy.copy(leadMinutes = 15)
        h.coordinator.syncAll()

        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        assertTrue("改为提前 15 分钟后 07:50 立即进入窗口并发布", startId in h.renderer.active)
        assertEquals(1, h.renderer.oneShotRenders.size)
        assertEquals(epoch(monday, 9, 39), h.triggerScheduler.currentArmed?.triggerAtMillis)
    }

    @Test
    fun `exact boundary and delayed background trigger deliver valid events without misses`() = runTest {
        val h = Harness(
            courses = listOf(course(id = 1L, startSection = 1, sectionCount = 2)),
            initialNow = epoch(monday, 7, 30),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )

        h.coordinator.syncAll()
        val firstArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 7, 50), firstArm.triggerAtMillis)

        // Exact boundary: now == triggerAt (07:50:00)
        h.now = epoch(monday, 7, 50, 0)
        h.coordinator.deliver(firstArm.triggerAtMillis, firstArm.generation)
        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        assertTrue(startId in h.renderer.active)

        // Delayed background trigger for END: scheduledAt = 09:39:00, arrives 45s late at 09:39:45 (< fireUntil 09:40:00)
        val endArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), endArm.triggerAtMillis)
        h.now = epoch(monday, 9, 39, 45)
        h.coordinator.deliver(endArm.triggerAtMillis, endArm.generation)

        val endId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:END")
        assertTrue(endId in h.renderer.active)
    }

    @Test
    fun `delayed START trigger still delivers before class start, while expired START, END, and NEXT do not backfill`() = runTest {
        // Delayed START: scheduled 07:50, arrives 07:57 (< 08:00) -> delivers
        val delayed = Harness(
            initialNow = epoch(monday, 7, 30),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        delayed.coordinator.syncAll()
        val delayedArm = requireNotNull(delayed.triggerScheduler.currentArmed)
        delayed.now = epoch(monday, 7, 57)
        delayed.coordinator.deliver(delayedArm.triggerAtMillis, delayedArm.generation)
        assertEquals(1, delayed.renderer.oneShotRenders.size)
        assertEquals("1:1:1:START", delayed.renderer.oneShotRenders.single().first.eventId)

        // Zero-minute START is valid only at the exact class-start millisecond.
        val zeroLead = Harness(
            initialNow = epoch(monday, 7, 59, 59),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 0),
        )
        zeroLead.coordinator.syncAll()
        val zeroLeadArm = requireNotNull(zeroLead.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 8, 0), zeroLeadArm.triggerAtMillis)
        zeroLead.now = epoch(monday, 8, 0, 1)
        zeroLead.coordinator.deliver(zeroLeadArm.triggerAtMillis, zeroLeadArm.generation)
        assertTrue("零分钟开始提醒迟到越过开课边界后不得补发", zeroLead.renderer.oneShotRenders.isEmpty())

        // Expired START (now == fireUntil == 08:00), expired END (now == 09:40), expired NEXT (now == 10:00)
        val courses = listOf(
            course(id = 1L, name = "高等数学", startSection = 1, sectionCount = 2),
            course(id = 2L, name = "大学英语", startSection = 3, sectionCount = 2),
        )
        val expiredStart = Harness(
            courses = courses,
            initialNow = epoch(monday, 7, 30),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        expiredStart.coordinator.syncAll()
        val startArm = requireNotNull(expiredStart.triggerScheduler.currentArmed)
        expiredStart.now = epoch(monday, 8, 0)
        expiredStart.coordinator.deliver(startArm.triggerAtMillis, startArm.generation)
        assertTrue(expiredStart.renderer.oneShotRenders.isEmpty())

        // Armed for 09:39 (END for course 1 & NEXT for course 2), but system wakes at 10:00 (past both END 09:40 and NEXT 10:00).
        val endAndNextArm = requireNotNull(expiredStart.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), endAndNextArm.triggerAtMillis)
        expiredStart.now = epoch(monday, 10, 0)
        expiredStart.coordinator.deliver(endAndNextArm.triggerAtMillis, endAndNextArm.generation)
        assertTrue(
            "过期 START/END/NEXT 不应补发，实际: ${expiredStart.renderer.oneShotRenders.map { it.first.eventId }}",
            expiredStart.renderer.oneShotRenders.isEmpty(),
        )

        // Delayed NEXT trigger inside [09:40, 10:00) after course 1 ended: NEXT still delivers, expired END does NOT backfill.
        val delayedNext = Harness(
            courses = courses,
            initialNow = epoch(monday, 9, 0),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        delayedNext.coordinator.syncAll()
        val nextArm = requireNotNull(delayedNext.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), nextArm.triggerAtMillis)
        delayedNext.now = epoch(monday, 9, 42)
        delayedNext.coordinator.deliver(nextArm.triggerAtMillis, nextArm.generation)
        assertEquals(
            listOf("1:2:1:NEXT"),
            delayedNext.renderer.oneShotRenders.map { it.first.eventId },
        )
        // Delivered NEXT stays retained when course 2 START fires at 09:50 and is revoked once course 2 ends at 11:40.
        val start2Arm = requireNotNull(delayedNext.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 50), start2Arm.triggerAtMillis)
        delayedNext.now = epoch(monday, 9, 50)
        delayedNext.coordinator.deliver(start2Arm.triggerAtMillis, start2Arm.generation)
        assertTrue(
            NotificationIdentity(CourseNotificationSources.REMINDER, "1:2:1:NEXT") in
                delayedNext.renderer.activeOwnedIdentities(CourseNotificationSources.REMINDER),
        )
        assertTrue(
            NotificationIdentity(CourseNotificationSources.REMINDER, "1:2:1:START") in
                delayedNext.renderer.activeOwnedIdentities(CourseNotificationSources.REMINDER),
        )
        delayedNext.now = epoch(monday, 11, 40)
        delayedNext.coordinator.syncAll()
        assertTrue(delayedNext.renderer.activeOwnedIdentities(CourseNotificationSources.REMINDER).isEmpty())

        // Direct coordinator guard check: even if a source returns an event with fireUntil <= now, coordinator never backfills
        val boundaryNow = epoch(monday, 9, 40)
        val expiredEvent = ScheduledNotificationEvent(
            content = NotificationContent(
                sourceId = "custom.source",
                eventId = "expired:1",
                title = "过期事件",
                body = "不应补发",
                status = NotificationStatus.ENDING_SOON,
                startMillis = epoch(monday, 8, 0),
                endMillis = boundaryNow,
            ),
            triggerAtMillis = epoch(monday, 9, 39),
            fireUntilMillis = boundaryNow,
            retainUntilMillis = boundaryNow + 60_000L,
        )
        val renderer = FakeRenderer()
        val coordinator = NotificationCoordinator(
            sources = listOf(
                FakeCustomSource(setOf("custom.source")) { _, _, _, _ ->
                    listOf(NotificationSourceEvaluation(sourceId = "custom.source", oneShotEvents = listOf(expiredEvent)))
                }
            ),
            policyProvider = FakePolicyProvider(CourseNotificationPolicy(enabled = true)),
            renderer = renderer,
            triggerScheduler = FakeTriggerScheduler(),
            runtimeStore = FakeRuntimeStore(),
            clock = { boundaryNow },
            zoneProvider = { zone },
        )
        coordinator.syncAll()
        assertTrue("now == fireUntil 时协调器不得补发", renderer.oneShotRenders.isEmpty())
    }

    @Test
    fun `idempotency prevents duplicates, in-place edits update active notification, and rescheduling to future revokes and re-delivers`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")

        // First sync delivers START
        h.coordinator.syncAll()
        assertEquals(1, h.renderer.oneShotRenders.size)
        assertEquals("A101 · 第1–2节", h.renderer.active[startId]?.body)

        // Repeated syncAll does NOT duplicate
        h.now = epoch(monday, 7, 51)
        h.coordinator.syncAll()
        h.coordinator.syncAll()
        assertEquals(1, h.renderer.oneShotRenders.size)

        // Editing classroom & course name while active updates existing notification in place
        h.now = epoch(monday, 7, 52)
        h.source.snapshot = h.source.snapshot!!.copy(
            courses = listOf(course(id = 1L, name = "高等数学（进阶）", classroom = "理教305")),
        )
        h.coordinator.syncAll()
        assertEquals(2, h.renderer.oneShotRenders.size)
        assertEquals("高等数学（进阶）", h.renderer.active[startId]?.title)
        assertEquals("理教305 · 第1–2节", h.renderer.active[startId]?.body)
        assertFalse(startId in h.renderer.cancels)

        // Rescheduling same occurrence to a future time (sec 3-4, 10:00 -> trigger 09:50)
        // must revoke premature notification AND clear delivered marker so it fires again at 09:50!
        h.now = epoch(monday, 7, 53)
        h.source.snapshot = h.source.snapshot!!.copy(
            adjustments = listOf(
                CourseAdjustment(
                    id = 10L,
                    originalCourseId = 1L,
                    scheduleId = schedule1.id,
                    originalWeekNumber = 1,
                    originalDayOfWeek = 1,
                    originalStartSection = 1,
                    originalSectionCount = 2,
                    newWeekNumber = 1,
                    newDayOfWeek = 1,
                    newStartSection = 3,
                    newSectionCount = 2,
                    newClassroom = "新楼401",
                )
            ),
        )
        h.coordinator.syncAll()

        assertFalse("改期到未来后应立即撤销提前发布的通知", startId in h.renderer.active)
        assertTrue(startId in h.renderer.cancels)
        assertFalse("改期到未来后应清除已投递标记", startId in h.runtimeStore.snapshot.delivered)

        val futureArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 50), futureArm.triggerAtMillis)

        // Deliver at the new future trigger time (09:50)
        h.now = epoch(monday, 9, 50)
        h.coordinator.deliver(futureArm.triggerAtMillis, futureArm.generation)
        assertEquals(3, h.renderer.oneShotRenders.size)
        assertTrue(startId in h.renderer.active)
        assertEquals("新楼401 · 第3–4节", h.renderer.active[startId]?.body)
    }

    @Test
    fun `stale generation or mismatched trigger callback is completely ignored`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 30),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        h.coordinator.syncAll()
        val oldArm = requireNotNull(h.triggerScheduler.currentArmed)

        // Reschedule bumps generation
        h.coordinator.syncAll()
        val currentArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertTrue(currentArm.generation > oldArm.generation)

        val snapshotBefore = h.runtimeStore.snapshot
        val armsBefore = h.triggerScheduler.armCalls.size
        val disarmsBefore = h.triggerScheduler.disarmCalls.size

        h.now = epoch(monday, 7, 50)
        // Old generation
        h.coordinator.deliver(oldArm.triggerAtMillis, oldArm.generation)
        // Wrong trigger timestamp for current generation
        h.coordinator.deliver(currentArm.triggerAtMillis + 60_000L, currentArm.generation)
        // Non-positive trigger
        h.coordinator.deliver(0L, currentArm.generation)

        assertTrue(h.renderer.oneShotRenders.isEmpty())
        assertTrue(h.renderer.liveRenders.isEmpty())
        assertTrue(h.renderer.cancels.isEmpty())
        assertEquals(armsBefore, h.triggerScheduler.armCalls.size)
        assertEquals(disarmsBefore, h.triggerScheduler.disarmCalls.size)
        assertEquals(snapshotBefore, h.runtimeStore.snapshot)

        // CancelAll then fire previously current generation -> also ignored
        h.coordinator.cancelAll()
        val cancelledSnapshot = h.runtimeStore.snapshot
        h.coordinator.deliver(currentArm.triggerAtMillis, currentArm.generation)
        assertTrue(h.renderer.oneShotRenders.isEmpty())
        assertEquals(cancelledSnapshot, h.runtimeStore.snapshot)
    }

    @Test
    fun `race guard aborts rendering and disables cleanly when policy turns OFF during source evaluation`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 52),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = true,
        )
        val existingOwned = NotificationContent(
            sourceId = CourseNotificationSources.REMINDER,
            eventId = "1:99:1:START",
            title = "旧通知",
            body = "A101",
            status = NotificationStatus.UPCOMING,
            startMillis = epoch(monday, 8, 0),
            endMillis = epoch(monday, 9, 40),
        )
        h.renderer.active[existingOwned.identity] = existingOwned

        // Simulate user turning off master switch while source.evaluate() is reading Room snapshot
        h.source.onEvaluate = {
            h.policyProvider.policy = h.policyProvider.policy.copy(enabled = false)
        }

        h.coordinator.syncAll()

        assertTrue("总开关在评估期间关闭后不得发布任何普通通知", h.renderer.oneShotRenders.isEmpty())
        assertTrue("总开关在评估期间关闭后不得发布任何实时通知", h.renderer.liveRenders.isEmpty())
        assertFalse("已有本来源通知应被撤销", existingOwned.identity in h.renderer.active)
        assertNull(h.triggerScheduler.currentArmed)
        assertNull(h.runtimeStore.snapshot.armedGeneration)
        assertEquals(1L, h.runtimeStore.snapshot.generation)
        assertEquals(1, h.renderer.legacyCancelCount)
    }

    @Test
    fun `race guard re-evaluates when policy changes mid-flight and aborts if confirmed policy is disabled`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 5),
        )
        var readCount = 0
        h.policyProvider.onRead = {
            readCount++
            when (readCount) {
                1 -> CourseNotificationPolicy(enabled = true, leadMinutes = 5)
                2 -> CourseNotificationPolicy(enabled = true, leadMinutes = 15)
                else -> CourseNotificationPolicy(enabled = false, leadMinutes = 15)
            }
        }

        h.coordinator.syncAll()

        assertEquals(3, readCount)
        assertTrue(h.renderer.oneShotRenders.isEmpty())
        assertNull(h.triggerScheduler.currentArmed)
    }

    @Test
    fun `live notification appears in pre-class window, updates same identity at start boundary, and revokes at end boundary`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 45),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = true,
        )
        val liveId = NotificationIdentity(CourseNotificationSources.LIVE, "1:1:1:LIVE")

        // Before lead window (07:45)
        h.coordinator.syncAll()
        assertFalse(liveId in h.renderer.active)
        val preClassArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 7, 50), preClassArm.triggerAtMillis)

        // Pre-class window starts (07:50) -> live appears with UPCOMING countdown to startMillis
        h.now = epoch(monday, 7, 50)
        h.coordinator.deliver(preClassArm.triggerAtMillis, preClassArm.generation)
        val upcomingLive = requireNotNull(h.renderer.active[liveId])
        assertEquals(NotificationStatus.UPCOMING, upcomingLive.status)
        assertEquals(epoch(monday, 8, 0), upcomingLive.countdownTargetMillis)
        assertTrue(upcomingLive.body.contains("距上课"))
        assertEquals(1, h.renderer.liveRenders.size)

        // Repeated syncAll() with unchanged active live content must NOT redundantly re-post (avoids SystemUI inflation abort)
        h.now = epoch(monday, 7, 51)
        h.coordinator.syncAll()
        assertEquals(1, h.renderer.liveRenders.size)

        // Start boundary (08:00) -> updates SAME identity, countdown target flips from start to end
        val startArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 8, 0), startArm.triggerAtMillis)
        h.now = epoch(monday, 8, 0)
        h.coordinator.deliver(startArm.triggerAtMillis, startArm.generation)
        val ongoingLive = requireNotNull(h.renderer.active[liveId])
        assertEquals(liveId, ongoingLive.identity)
        assertEquals(NotificationStatus.ONGOING, ongoingLive.status)
        assertEquals(epoch(monday, 9, 40), ongoingLive.countdownTargetMillis)
        assertTrue(ongoingLive.body.contains("上课中"))
        assertEquals(2, h.renderer.liveRenders.size)

        // END reminder trigger (09:39) delivers END while live remains active, and arms end boundary (09:40)
        val endReminderArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), endReminderArm.triggerAtMillis)
        h.now = epoch(monday, 9, 39)
        h.coordinator.deliver(endReminderArm.triggerAtMillis, endReminderArm.generation)
        assertTrue(liveId in h.renderer.active)
        assertTrue(NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:END") in h.renderer.active)

        // End boundary (09:40) -> revokes live notification (and expired END notification)
        val endBoundaryArm = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 40), endBoundaryArm.triggerAtMillis)
        h.now = epoch(monday, 9, 40)
        h.coordinator.deliver(endBoundaryArm.triggerAtMillis, endBoundaryArm.generation)
        assertFalse(liveId in h.renderer.active)
        assertTrue(liveId in h.renderer.cancels)
    }

    @Test
    fun `live suppresses and revokes matching START while preserving END and NEXT, and falls back to START when liveSupported is false`() = runTest {
        val courses = listOf(
            course(id = 1L, name = "高等数学", startSection = 1, sectionCount = 2),
            course(id = 2L, name = "大学英语", startSection = 3, sectionCount = 2),
        )
        val h = Harness(
            courses = courses,
            initialNow = epoch(monday, 7, 52),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = false,
        )
        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        val liveId = NotificationIdentity(CourseNotificationSources.LIVE, "1:1:1:LIVE")
        val endId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:END")
        val nextId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:2:1:NEXT")

        // Platform liveSupported = false -> ordinary START delivers normally
        h.coordinator.syncAll()
        assertTrue(startId in h.renderer.active)
        assertFalse(liveId in h.renderer.active)

        // Platform liveSupported becomes true -> live renders AND previously active START is revoked
        h.renderer.liveSupported = true
        h.now = epoch(monday, 7, 53)
        h.coordinator.syncAll()
        assertTrue(liveId in h.renderer.active)
        assertFalse("实时通知接管后应撤销同课次普通开始提醒", startId in h.renderer.active)
        assertTrue(startId in h.renderer.cancels)

        // At 09:39 while live for course 1 is still active, END and NEXT still deliver normally
        h.now = epoch(monday, 9, 39)
        h.coordinator.syncAll()
        assertTrue(liveId in h.renderer.active)
        assertTrue(endId in h.renderer.active)
        assertTrue(nextId in h.renderer.active)
    }

    @Test
    fun `swipe-dismiss suppresses only current occurrence until expiresAt, allows next course, and clears on clearDismissedLive or master toggle`() = runTest {
        val courses = listOf(
            course(id = 1L, name = "高等数学", startSection = 1, sectionCount = 2),
            course(
                id = 2L,
                name = "大学英语",
                startSection = 3,
                sectionCount = 2,
                customStartTime = LocalTime.of(11, 30),
                customEndTime = LocalTime.of(12, 15),
            ),
        )
        val h = Harness(
            courses = courses,
            initialNow = epoch(monday, 7, 52),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = true,
        )
        val live1 = NotificationIdentity(CourseNotificationSources.LIVE, "1:1:1:LIVE")
        val start1 = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        val live2 = NotificationIdentity(CourseNotificationSources.LIVE, "1:2:1:LIVE")

        h.coordinator.syncAll()
        assertTrue(live1 in h.renderer.active)

        // User swipes away course 1 live notification
        h.coordinator.dismissLive(
            identity = live1,
            expiresAtMillis = epoch(monday, 9, 40),
            dedupKey = "1:1:1:START",
        )
        assertFalse(live1 in h.renderer.active)

        // Repeated syncAll before 09:40 must NOT pop live1 back or fall back to suppressed start1
        h.now = epoch(monday, 7, 55)
        h.coordinator.syncAll()
        assertFalse(live1 in h.renderer.active)
        assertFalse(start1 in h.renderer.active)

        h.now = epoch(monday, 8, 15)
        h.coordinator.syncAll()
        assertFalse(live1 in h.renderer.active)
        h.renderer.liveSupported = false

        // Extending the same stable occurrence moves the suppression deadline to its new end.
        h.source.snapshot = requireNotNull(h.source.snapshot).copy(
            courses = courses.map { item ->
                if (item.id == 1L) item.copy(customEndTime = LocalTime.of(11, 0)) else item
            },
        )
        h.coordinator.syncAll()
        assertEquals(epoch(monday, 11, 0), h.runtimeStore.snapshot.dismissedLive?.expiresAtMillis)
        h.now = epoch(monday, 9, 50)
        h.coordinator.syncAll()
        assertFalse("延长课次后已划除的实时通知应继续抑制", live1 in h.renderer.active)
        assertFalse("回退到普通通知时也应继续抑制同一课次的 START", start1 in h.renderer.active)
        assertEquals(epoch(monday, 11, 0), h.runtimeStore.snapshot.dismissedLive?.expiresAtMillis)

        // After the extended course 1 ends, course 2 appears in its own lead window.
        h.now = epoch(monday, 11, 0)
        h.coordinator.syncAll()
        h.now = epoch(monday, 11, 20)
        h.renderer.liveSupported = true
        h.coordinator.syncAll()
        assertTrue(live2 in h.renderer.active)

        // Dismiss course 2 live -> clearDismissedLive() restores it on next syncAll
        h.coordinator.dismissLive(
            identity = live2,
            expiresAtMillis = epoch(monday, 11, 40),
            dedupKey = "1:2:1:START",
        )
        h.now = epoch(monday, 11, 22)
        h.coordinator.syncAll()
        assertFalse(live2 in h.renderer.active)

        h.coordinator.clearDismissedLive()
        h.now = epoch(monday, 11, 23)
        h.coordinator.syncAll()
        assertTrue(live2 in h.renderer.active)

        // Dismiss again -> master switch OFF then ON clears suppression
        h.coordinator.dismissLive(
            identity = live2,
            expiresAtMillis = epoch(monday, 11, 40),
            dedupKey = "1:2:1:START",
        )
        h.now = epoch(monday, 11, 24)
        h.policyProvider.policy = h.policyProvider.policy.copy(enabled = false)
        h.coordinator.syncAll()
        assertNull(h.runtimeStore.snapshot.dismissedLive)

        h.policyProvider.policy = h.policyProvider.policy.copy(enabled = true)
        h.coordinator.syncAll()
        assertTrue(live2 in h.renderer.active)
    }

    @Test
    fun `schedule switch, course deletion, and course merge immediately revoke stale owned notifications without touching unrelated sources`() = runTest {
        val c1 = course(id = 1L, name = "高等数学", startSection = 1, sectionCount = 2)
        val c2 = course(id = 2L, name = "高等数学重复行", startSection = 1, sectionCount = 2)
        val h = Harness(
            courses = listOf(c1, c2),
            initialNow = epoch(monday, 7, 52),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
        )
        val unrelated = NotificationContent(
            sourceId = "other.system",
            eventId = "keep-me",
            title = "外部通知",
            body = "保留",
            status = NotificationStatus.UPCOMING,
            startMillis = epoch(monday, 8, 0),
            endMillis = epoch(monday, 9, 40),
        )
        h.renderer.active[unrelated.identity] = unrelated

        val id1 = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        val id2 = NotificationIdentity(CourseNotificationSources.REMINDER, "1:2:1:START")

        h.coordinator.syncAll()
        assertTrue(id1 in h.renderer.active)
        assertTrue(id2 in h.renderer.active)

        // Course merge: duplicate c2 merged into c1 -> id2 revoked, id1 & unrelated kept
        h.source.snapshot = h.source.snapshot!!.copy(courses = listOf(c1))
        h.coordinator.syncAll()
        assertTrue(id1 in h.renderer.active)
        assertFalse(id2 in h.renderer.active)
        assertTrue(unrelated.identity in h.renderer.active)

        // Schedule switch to schedule2 -> schedule1's id1 revoked, schedule2's new course delivered, unrelated kept
        val s2Course = course(id = 1L, scheduleId = schedule2.id, name = "线性代数", startSection = 1, sectionCount = 2)
        val s2Id = NotificationIdentity(CourseNotificationSources.REMINDER, "2:1:1:START")
        h.source.snapshot = TimetableSnapshot(schedule2, listOf(s2Course), emptyList(), times)
        h.coordinator.syncAll()
        assertFalse(id1 in h.renderer.active)
        assertTrue(s2Id in h.renderer.active)
        assertTrue(unrelated.identity in h.renderer.active)

        // Course deletion: delete s2Course -> s2Id revoked, unrelated still untouched
        h.source.snapshot = h.source.snapshot!!.copy(courses = emptyList())
        h.coordinator.syncAll()
        assertFalse(s2Id in h.renderer.active)
        assertTrue(unrelated.identity in h.renderer.active)
        assertFalse(unrelated.identity in h.renderer.cancels)
    }

    @Test
    fun `process restart preserves generation checks, delivered idempotency, and dismissed live suppression`() = runTest {
        val h = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            liveSupported = false,
        )
        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")
        val endId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:END")
        val liveId = NotificationIdentity(CourseNotificationSources.LIVE, "1:1:1:LIVE")

        // Process 1 delivers START (still inside valid START window 07:50..08:00) and arms END at 09:39
        h.coordinator.syncAll()
        assertEquals(1, h.renderer.oneShotRenders.size)
        assertTrue(startId in h.renderer.active)
        val armedAfterStart = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), armedAfterStart.triggerAtMillis)

        // Simulate process restart #1 while still inside START fire window (07:52 < 08:00)
        val restartedAfterStart = h.createCoordinator(store = h.runtimeStore)

        // 1) Stale generation rejected by restarted coordinator
        h.now = epoch(monday, 7, 52)
        restartedAfterStart.deliver(armedAfterStart.triggerAtMillis, armedAfterStart.generation - 1L)
        assertEquals(1, h.renderer.oneShotRenders.size)

        // 2) syncAll after restart does NOT duplicate already-delivered START even while now < fireUntil
        restartedAfterStart.syncAll()
        assertEquals("重启后仍在 START 有效窗内也不应重复投递", 1, h.renderer.oneShotRenders.size)

        // 3) Dismiss live notification, then simulate process restart #2
        h.renderer.liveSupported = true
        restartedAfterStart.dismissLive(liveId, expiresAtMillis = epoch(monday, 9, 40), dedupKey = "1:1:1:START")
        val armedForEnd = requireNotNull(h.triggerScheduler.currentArmed)
        assertEquals(epoch(monday, 9, 39), armedForEnd.triggerAtMillis)

        val restartedAfterDismiss = h.createCoordinator(store = h.runtimeStore)
        h.now = epoch(monday, 9, 39)
        // Stale generation still rejected
        restartedAfterDismiss.deliver(armedForEnd.triggerAtMillis, armedForEnd.generation - 1L)
        assertFalse(endId in h.renderer.active)

        // Valid armed generation accepted: dismissed live stays suppressed, END delivers
        restartedAfterDismiss.deliver(armedForEnd.triggerAtMillis, armedForEnd.generation)
        assertFalse("重启后已划除的实时通知不应弹回", liveId in h.renderer.active)
        assertTrue(endId in h.renderer.active)
        assertEquals(
            listOf("1:1:1:START", "1:1:1:END"),
            h.renderer.oneShotRenders.map { it.first.eventId },
        )
    }

    @Test
    fun `permission recovery delivers missed notification before fireUntil and does not backfill after fireUntil`() = runTest {
        // Case 1: Permission disabled at trigger (07:50), re-enabled at 07:55 (< 08:00) -> delivers cleanly
        val h = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            notificationsEnabled = false,
        )
        val startId = NotificationIdentity(CourseNotificationSources.REMINDER, "1:1:1:START")

        h.coordinator.syncAll()
        assertTrue(h.renderer.oneShotRenders.isEmpty())
        assertFalse("无权限时不得将事件记为已投递", startId in h.runtimeStore.snapshot.delivered)

        h.renderer.notificationsEnabled = true
        h.now = epoch(monday, 7, 55)
        h.coordinator.syncAll()
        assertEquals(1, h.renderer.oneShotRenders.size)
        assertTrue(startId in h.renderer.active)
        assertTrue(startId in h.runtimeStore.snapshot.delivered)

        // Case 2: Permission disabled at 07:50, re-enabled at 08:01 (>= fireUntil 08:00) -> no backfill
        val expired = Harness(
            initialNow = epoch(monday, 7, 50),
            policy = CourseNotificationPolicy(enabled = true, leadMinutes = 10),
            notificationsEnabled = false,
        )
        expired.coordinator.syncAll()
        assertTrue(expired.renderer.oneShotRenders.isEmpty())

        expired.renderer.notificationsEnabled = true
        expired.now = epoch(monday, 8, 1)
        expired.coordinator.syncAll()
        assertTrue("超过有效窗口后恢复权限不应补发", expired.renderer.oneShotRenders.isEmpty())
    }

    @Test
    fun `multi-source isolation ensures source A revokes only source A identities and never touches source B or external sources`() = runTest {
        var now = epoch(monday, 7, 55)
        val start = epoch(monday, 8, 0)
        val end = epoch(monday, 9, 40)

        var sourceAEnabled = true
        val eventA = ScheduledNotificationEvent(
            content = NotificationContent(
                sourceId = "source.a",
                eventId = "shared-event-id",
                title = "来源A",
                body = "正文A",
                status = NotificationStatus.UPCOMING,
                startMillis = start,
                endMillis = end,
            ),
            triggerAtMillis = epoch(monday, 7, 50),
            fireUntilMillis = start,
            retainUntilMillis = end,
        )
        val eventB = ScheduledNotificationEvent(
            content = NotificationContent(
                sourceId = "source.b",
                eventId = "shared-event-id",
                title = "来源B",
                body = "正文B",
                status = NotificationStatus.UPCOMING,
                startMillis = start,
                endMillis = end,
            ),
            triggerAtMillis = epoch(monday, 7, 50),
            fireUntilMillis = start,
            retainUntilMillis = end,
        )

        val sourceA = FakeCustomSource(setOf("source.a")) { _, _, _, _ ->
            listOf(
                NotificationSourceEvaluation(
                    sourceId = "source.a",
                    oneShotEvents = if (sourceAEnabled) listOf(eventA) else emptyList(),
                )
            )
        }
        val sourceB = FakeCustomSource(setOf("source.b")) { _, _, _, _ ->
            listOf(
                NotificationSourceEvaluation(
                    sourceId = "source.b",
                    oneShotEvents = listOf(eventB),
                )
            )
        }

        val renderer = FakeRenderer(notificationsEnabled = true, liveSupported = false)
        val external = NotificationContent(
            sourceId = "source.external",
            eventId = "shared-event-id",
            title = "外部来源",
            body = "不受协调器管辖",
            status = NotificationStatus.UPCOMING,
            startMillis = start,
            endMillis = end,
        )
        renderer.active[external.identity] = external

        val coordinator = NotificationCoordinator(
            sources = listOf(sourceA, sourceB),
            policyProvider = FakePolicyProvider(CourseNotificationPolicy(enabled = true)),
            renderer = renderer,
            triggerScheduler = FakeTriggerScheduler(),
            runtimeStore = FakeRuntimeStore(),
            clock = { now },
            zoneProvider = { zone },
        )

        coordinator.syncAll()
        assertTrue(eventA.content.identity in renderer.active)
        assertTrue(eventB.content.identity in renderer.active)
        assertTrue(external.identity in renderer.active)

        // Source A drops its event -> ONLY source A's (source.a, shared-event-id) is revoked
        sourceAEnabled = false
        now = epoch(monday, 7, 56)
        coordinator.syncAll()

        assertFalse(eventA.content.identity in renderer.active)
        assertTrue(eventB.content.identity in renderer.active)
        assertTrue(external.identity in renderer.active)
        assertEquals(listOf(eventA.content.identity), renderer.cancels)

        // dismissLive for unowned external source is ignored
        coordinator.dismissLive(external.identity, expiresAtMillis = end)
        assertTrue(external.identity in renderer.active)
        assertFalse(external.identity in renderer.cancels)
    }
}
