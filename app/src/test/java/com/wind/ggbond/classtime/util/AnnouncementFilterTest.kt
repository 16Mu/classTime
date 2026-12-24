package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementFilterTest {
    private fun item(
        id: String,
        priority: Int = 0,
        kind: String = AnnouncementInfo.KIND_UPDATE,
        autoShow: Boolean = true,
        requireNewVersion: Boolean? = null,
        cooldownHours: Int = 0,
        expireTime: String = "",
        minVersion: String = "",
        maxVersion: String = ""
    ) = AnnouncementInfo(
        id = id,
        title = id,
        content = "content",
        type = AnnouncementInfo.AnnouncementType.NORMAL,
        priority = priority,
        publishTime = "",
        expireTime = expireTime,
        targetVersionMin = minVersion,
        targetVersionMax = maxVersion,
        url = "",
        kind = kind,
        autoShow = autoShow,
        requireNewVersion = requireNewVersion,
        cooldownHours = cooldownHours
    )

    @Test
    fun noHigherVersionHidesAnnouncementByDefault() {
        val list = listOf(
            item("a", priority = 20),
            item("b", priority = 10, requireNewVersion = false)
        )
        // b 显式设置 requireNewVersion=false，在无更高版本时作为特殊情况仍允许展示
        assertEquals("b", AnnouncementFilter.selectForAutoShow(list, hasNewVersion = false, emptyMap(), 1000L)?.id)

        val defaultOnly = listOf(item("a"), item("c", kind = AnnouncementInfo.KIND_NOTICE))
        assertNull(AnnouncementFilter.selectForAutoShow(defaultOnly, hasNewVersion = false, emptyMap(), 1000L))
        assertEquals("a", AnnouncementFilter.selectForAutoShow(defaultOnly, hasNewVersion = true, emptyMap(), 1000L)?.id)
    }

    @Test
    fun dismissedIdIsNotShownAgainByDefaultAndNeverChains() {
        val list = listOf(item("high", priority = 30), item("low", priority = 10))
        val first = AnnouncementFilter.selectForAutoShow(list, hasNewVersion = true, emptyMap(), 1000L)
        assertEquals("high", first?.id)

        // 关闭 high 后（cooldownHours=0），同一时刻刷新候选不会弹出 high；下次冷启动只会再挑一条（low），不会连环自动连弹
        val closed = mapOf("high" to 1000L)
        val next = AnnouncementFilter.selectForAutoShow(list, hasNewVersion = true, closed, 2000L)
        assertEquals("low", next?.id)
        assertNull(AnnouncementFilter.selectForAutoShow(listOf(first!!), hasNewVersion = true, closed, 2000L))
    }

    @Test
    fun cooldownControlsRepeatReminder() {
        val info = item("repeat", cooldownHours = 24)
        val hour = 3_600_000L
        val closed = mapOf("repeat" to 100 * hour)
        assertNull(
            AnnouncementFilter.selectForAutoShow(listOf(info), hasNewVersion = true, closed, 100 * hour + 2 * hour)
        )
        assertEquals(
            "repeat",
            AnnouncementFilter.selectForAutoShow(listOf(info), hasNewVersion = true, closed, 100 * hour + 24 * hour)?.id
        )
    }

    @Test
    fun autoShowFalseAndScheduleAndVersionRangeFilterOut() {
        assertNull(
            AnnouncementFilter.selectForAutoShow(
                listOf(item("manual", autoShow = false, requireNewVersion = false)),
                hasNewVersion = false,
                closedTimes = emptyMap(),
                nowMillis = 0L
            )
        )
        // 旧 1.x 公告 1.0.0-1.9.9 对新版本 0.1.01 不显示；版本比较兼容 v 前缀
        val rangeItem = item("range", requireNewVersion = false, minVersion = "v1.0.0", maxVersion = "1.9.9")
        assertTrue(rangeItem.shouldShow("1.2.3-[GGBond]"))
        assertTrue(!rangeItem.shouldShow("0.1.01.261223-fogy"))
        assertTrue(rangeItem.shouldShow("v1.2.3"))
    }

    @Test
    fun closedTimesRoundTrip() {
        val map = mapOf("id-1" to 12345L, "id=2" to 67890L)
        val restored = AnnouncementFilter.parseClosedTimes(AnnouncementFilter.serializeClosedTimes(map))
        assertEquals(12345L, restored["id-1"])
        assertEquals(67890L, restored["id_2"])
    }
}
