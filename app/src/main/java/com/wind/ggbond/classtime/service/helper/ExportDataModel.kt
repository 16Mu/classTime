package com.wind.ggbond.classtime.service.helper

import com.wind.ggbond.classtime.BuildConfig

data class ExportMeta(
    val exportTime: String,
    val appName: String,
    val appVersion: String,
    val exportVersion: String,
    val format: String,
    val checksum: String = ""
) {
    companion object {
        val CURRENT_APP_VERSION: String get() = BuildConfig.VERSION_NAME
        const val CURRENT_EXPORT_VERSION = "3.0"
        const val LEGACY_EXPORT_VERSION_2_0 = "2.0"
        const val LEGACY_EXPORT_VERSION_1_0 = "1.0"
        val SUPPORTED_IMPORT_VERSIONS = setOf(CURRENT_EXPORT_VERSION, LEGACY_EXPORT_VERSION_2_0, LEGACY_EXPORT_VERSION_1_0)
    }
}
