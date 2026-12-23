package com.wind.ggbond.classtime.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateChannelPolicyTest {
    @Test
    fun metadataMustMatchInstalledApplicationId() {
        assertTrue(
            UpdateChannelPolicy.matchesApplication(
                installedApplicationId = "com.wind_ggbd.classtime",
                metadataApplicationId = "com.wind_ggbd.classtime",
                releaseApplicationId = "com.wind_ggbd.classtime",
            ),
        )
        assertFalse(
            UpdateChannelPolicy.matchesApplication(
                installedApplicationId = "com.wind.ggbond.classtime",
                metadataApplicationId = "com.wind_ggbd.classtime",
                releaseApplicationId = "com.wind_ggbd.classtime",
            ),
        )
        assertFalse(
            UpdateChannelPolicy.matchesApplication(
                installedApplicationId = "com.wind_ggbd.classtime",
                metadataApplicationId = "com.wind.ggbond.classtime",
                releaseApplicationId = "com.wind_ggbd.classtime",
            ),
        )
    }

    @Test
    fun updateDownloadMustUseThisGiteeReleaseChannel() {
        assertTrue(
            UpdateChannelPolicy.isGiteeReleaseDownload(
                "https://gitee.com/ggbondpy/classTime/releases/download/v0.1/classtime-0.1.0.261219-a1b2.apk",
            ),
        )
        assertFalse(
            UpdateChannelPolicy.isGiteeReleaseDownload(
                "https://example.org/releases/download/v0.1/app.apk",
            ),
        )
        assertFalse(
            UpdateChannelPolicy.isGiteeReleaseDownload(
                "http://gitee.com/ggbondpy/classTime/releases/download/v0.1/app.apk",
            ),
        )
        assertFalse(
            UpdateChannelPolicy.isGiteeReleaseDownload(
                "https://gitee.com/other/repo/releases/download/v0.1/app.apk",
            ),
        )
    }

    @Test
    fun releaseVersionCodeDrivesOrderingAndRandomSuffixDoesNot() {
        val nextRelease = VersionInfo(
            latestVersion = "0.1.0.261219-a1b2",
            latestVersionCode = 2,
            downloadUrl = "https://gitee.com/ggbondpy/classTime/releases/download/v0.1/app.apk",
            updateLog = "",
            forceUpdate = false,
            minSupportVersion = "0.1.0",
            publishTime = "",
        )
        assertTrue(nextRelease.needUpdate("0.1.0.261219-z9x8", currentVersionCode = 1))

        val sameRelease = nextRelease.copy(latestVersionCode = 1)
        assertFalse(sameRelease.needUpdate("0.1.0.261219-z9x8", currentVersionCode = 1))

        val patchRelease = nextRelease.copy(
            latestVersion = "0.1.01.261223-a1b2",
            latestVersionCode = 2,
        )
        assertTrue(patchRelease.needUpdate("0.1.0.261222-j7ai", currentVersionCode = 1))
        assertTrue(patchRelease.needUpdate("0.1.0.261222-j7ai", currentVersionCode = 0))
        assertFalse(patchRelease.needForceUpdate("0.1.0.261222-j7ai", currentVersionCode = 1))
    }
}
