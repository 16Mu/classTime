package com.wind.ggbond.classtime.service

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.wind.ggbond.classtime.data.repository.ClassTimeRepository
import com.wind.ggbond.classtime.data.repository.CourseRepository
import com.wind.ggbond.classtime.data.repository.ScheduleRepository
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.contract.IDataExporter
import com.wind.ggbond.classtime.service.contract.IDataExporter.ExportFormat
import com.wind.ggbond.classtime.service.contract.IDataExporter.ExportResult
import com.wind.ggbond.classtime.service.helper.ExportDirectoryManager
import com.wind.ggbond.classtime.service.helper.ExportFormatter
import com.wind.ggbond.classtime.util.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ExportService @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val courses: CourseRepository,
    private val schedules: ScheduleRepository,
    private val classTimes: ClassTimeRepository,
    private val formatter: ExportFormatter,
    private val directories: ExportDirectoryManager,
    private val transfer: TimetableTransferStore
) : IDataExporter {
    override suspend fun export(scheduleId: Long, format: ExportFormat, toDownloads: Boolean): ExportResult =
        withContext(Dispatchers.IO) {
            try {
                var skipped: List<String> = emptyList()
                val content = if (format == ExportFormat.JSON) TimetableJson.encode(transfer.read(scheduleId))
                else {
                    val schedule = schedules.getScheduleById(scheduleId) ?: error("未找到课表")
                    val rows = courses.getAllCoursesBySchedule(scheduleId).first()
                    val times = classTimes.getClassTimesByConfigSync(schedule.classTimeConfigName)
                    when (format) {
                        ExportFormat.JSON -> error("不支持的格式")
                        ExportFormat.ICS -> formatter.buildIcsReport(rows, schedule, times)
                            .also { skipped = it.skippedCourses }.content
                        ExportFormat.TXT -> formatter.buildTextContent(rows, schedule, times)
                        ExportFormat.HTML -> formatter.buildHtmlContent(rows, schedule, times)
                    }
                }
                val filename = "课程表_${formatter.getCurrentDateString()}.${format.name.lowercase(java.util.Locale.ROOT)}"
                save(filename, content, format, toDownloads).let { result ->
                    if (skipped.isEmpty()) result
                    else result.copy(warning = "以下课程缺少作息时间，未能导出：${skipped.distinct().joinToString("、")}")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.w("ExportService", "导出失败：${error.message}")
                ExportResult(false, errorMessage = error.message ?: "无法导出课表")
            }
        }

    private fun save(name: String, content: String, format: ExportFormat, toDownloads: Boolean): ExportResult {
        if (toDownloads && Build.VERSION.SDK_INT >= 29) {
            try {
                val directory = "${Environment.DIRECTORY_DOWNLOADS}/时课"
                val uri = publishDownload(name, content, format, directory)
                return ExportResult(true, "$directory/$name", fileUri = uri)
            } catch (error: IOException) {
                AppLogger.w("ExportService", "公共下载目录不可用：${error.message}")
            } catch (error: SecurityException) {
                AppLogger.w("ExportService", "公共下载目录不可用：${error.message}")
            }
        } else if (toDownloads && directories.isExternalStorageWritable()) {
            try {
                return writeFile(directories.getExportDir(format), name, content)
            } catch (error: IOException) {
                AppLogger.w("ExportService", "公共下载目录不可用：${error.message}")
            } catch (error: SecurityException) {
                AppLogger.w("ExportService", "公共下载目录不可用：${error.message}")
            }
        }
        val directory = if (toDownloads) directories.getFallbackDir(format) else File(context.cacheDir, "schedule-share")
        return writeFile(directory, name, content)
    }

    @androidx.annotation.RequiresApi(29)
    private fun publishDownload(name: String, content: String, format: ExportFormat, directory: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime(format))
            put(MediaStore.Downloads.RELATIVE_PATH, directory)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("无法创建下载文件")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("无法打开下载文件")).bufferedWriter(Charsets.UTF_8).use {
                it.write(content)
            }
            val published = resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            if (published != 1) throw IOException("无法发布下载文件")
        } catch (error: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw error
        }
        return uri
    }

    private fun writeFile(directory: File, name: String, content: String): ExportResult {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("无法创建导出目录")
        val file = File(directory, name)
        file.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return ExportResult(true, file.absolutePath, fileUri = uri)
    }

    override fun shareFile(uri: Uri) {
        val type = context.contentResolver.getType(uri) ?: "application/octet-stream"
        val send = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "课表", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(send, "分享课表").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: android.content.ActivityNotFoundException) {
            Toast.makeText(context, "没有可分享文件的应用", Toast.LENGTH_SHORT).show()
        }
    }

    private fun mime(format: ExportFormat): String = when (format) {
        ExportFormat.JSON -> "application/json"
        ExportFormat.ICS -> "text/calendar"
        ExportFormat.TXT -> "text/plain"
        ExportFormat.HTML -> "text/html"
    }
}
