package com.wind.ggbond.classtime.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionUtilsTest {
    @Test
    fun versionComparisonIgnoresVPrefixAndSuffix() {
        assertTrue(VersionUtils.compare("v0.1.01", "0.1.0") > 0)
        assertTrue(VersionUtils.compare("0.1.01", "v0.1.01") == 0)
        assertTrue(VersionUtils.compare("v1.2.3-[GGBond]-[Wind]-[Release]", "1.2.3") == 0)
        assertTrue(VersionUtils.compare("0.1.01.261223-fogy", "0.1.01.261222-j7ai") > 0)
        assertTrue(VersionUtils.compare("V1.2.0", "v1.10.0") < 0)
    }

    @Test
    fun displayNeverProducesDoubleV() {
        assertEquals("v0.1.01", VersionUtils.display("0.1.01"))
        assertEquals("v0.1.01", VersionUtils.display("v0.1.01"))
        assertEquals("v2.0.0", VersionUtils.display("V2.0.0"))
        assertTrue(VersionUtils.sameTag("0.1.01", "v0.1.01"))
    }

    @Test
    fun publishAndExpireTimeAreEnforced() {
        val now = VersionUtils.parseStartMillis("2026-12-24")!!
        assertFalse(
            VersionUtils.isWithinSchedule("2026-12-25", "", now)
        )
        assertTrue(
            VersionUtils.isWithinSchedule("2026-12-24", "2026-12-24", now)
        )
        assertFalse(
            VersionUtils.isWithinSchedule("", "2026-12-23", now)
        )
        assertTrue(
            VersionUtils.isWithinSchedule("invalid-date", "", now)
        )
    }

    @Test
    fun releasePageUrlDerivationUsesRealTag() {
        val info = VersionInfo(
            latestVersion = "0.1.01.261223-fogy",
            latestVersionCode = 2,
            downloadUrl = "https://gitee.com/ggbondpy/classTime/releases/download/0.1.01/classtime-0.1.01.261223-fogy.apk",
            updateLog = "",
            forceUpdate = false,
            minSupportVersion = "0.1.0",
            publishTime = ""
        )
        assertEquals(
            "https://gitee.com/ggbondpy/classTime/releases/tag/0.1.01",
            info.effectiveReleasePageUrl()
        )
    }

    @Test
    fun forceUpdateReceivesCurrentVersionCode() {
        val info = VersionInfo(
            latestVersion = "0.1.01",
            latestVersionCode = 3,
            downloadUrl = "https://gitee.com/ggbondpy/classTime/releases/download/0.1.01/app.apk",
            updateLog = "",
            forceUpdate = true,
            minSupportVersion = "0.1.0",
            publishTime = ""
        )
        assertTrue(info.needForceUpdate("0.1.01", currentVersionCode = 2))
        assertFalse(info.needForceUpdate("0.1.01", currentVersionCode = 3))
    }
}
