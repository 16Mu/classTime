package com.wind.ggbond.classtime.service.helper

import org.junit.Assert.*
import org.junit.Test

class ExportDataModelTest {

    @Test
    fun `ExportMeta - should have correct current version constants`() {
        assertEquals("0.1.0.261213", ExportMeta.CURRENT_APP_VERSION)
        assertEquals("3.0", ExportMeta.CURRENT_EXPORT_VERSION)
    }

    @Test
    fun `ExportMeta - should include legacy versions in supported set`() {
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("3.0"))
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("2.0"))
        assertTrue(ExportMeta.SUPPORTED_IMPORT_VERSIONS.contains("1.0"))
    }
}
