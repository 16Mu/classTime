package com.wind.ggbond.classtime.service.contract

interface IDataExporter {

    enum class ExportFormat {
        JSON, ICS, TXT, HTML
    }

    data class ExportResult(
        val success: Boolean,
        val filePath: String? = null,
        val errorMessage: String? = null,
        val fileUri: android.net.Uri? = null,
        /** 非致命提示（例如导出时跳过的课程），成功时也可能存在。 */
        val warning: String? = null
    )

    suspend fun export(scheduleId: Long, format: ExportFormat, toDownloads: Boolean = true): ExportResult

    fun shareFile(uri: android.net.Uri)
}
