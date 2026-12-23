package com.wind.ggbond.classtime.service.helper

import org.junit.Assert.*
import org.junit.Test
import com.wind.ggbond.classtime.BuildConfig

class ExportDataModelTest {

    @Test
    fun `ExportMeta - should have correct current version constants`() {
        assertEquals(BuildConfig.VERSION_NAME, ExportMeta.CURRENT_APP_VERSION)
        assertTrue(Regex("^0\\.\\d+\\.\\d+\\.\\d{6}-[a-z0-9]{4}(-debug)?$").matches(BuildConfig.VERSION_NAME))
        assertEquals(BuildConfig.RELEASE_BUILD_DATE, BuildConfig.VERSION_NAME.substringBefore("-").substringAfterLast("."))
        assertTrue(Regex("^[a-z0-9]{4}$").matches(BuildConfig.RELEASE_BUILD_SUFFIX))
        assertTrue(BuildConfig.VERSION_NAME.contains("-${BuildConfig.RELEASE_BUILD_SUFFIX}"))
        assertEquals("3.0", ExportMeta.CURRENT_EXPORT_VERSION)
    }

    @Test
    fun `ExportMeta - should include legacy versions in supported set`() {
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("3.0"))
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("2.0"))
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("1.0"))
    }
}
