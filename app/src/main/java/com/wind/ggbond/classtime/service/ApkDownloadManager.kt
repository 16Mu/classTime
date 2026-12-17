package com.wind.ggbond.classtime.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.R
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.di.ApiClient
import dagger.hilt.EntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

object ApkDownloadManager {

    private const val TAG = "ApkDownloadManager"
    private const val CHANNEL_ID = "apk_download_channel"
    private const val NOTIFICATION_ID = 10002

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ApkDownloadManagerEntryPoint {
        fun apiClient(): OkHttpClient
    }

    private fun getApiClient(context: Context): OkHttpClient {
        return try {
            EntryPointAccessors.fromApplication(context.applicationContext, ApkDownloadManagerEntryPoint::class.java).apiClient()
        } catch (e: Exception) {
            AppLogger.e(TAG, "获取ApiClient失败，使用默认客户端", e)
            OkHttpClient.Builder()
                .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build()
        }
    }

    sealed class DownloadState {
        object Idle : DownloadState()
        data class Downloading(val progress: Int) : DownloadState()
        data class Success(val file: File) : DownloadState()
        data class Error(val message: String) : DownloadState()
    }

    private val _downloadState = MutableLiveData<DownloadState>(DownloadState.Idle)
    val downloadState: LiveData<DownloadState> = _downloadState

    private var downloadJob: Job? = null
    private var downloadScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun cancel() {
        downloadJob?.cancel()
        downloadScope.cancel()
        downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        _downloadState.postValue(DownloadState.Idle)
    }

    fun downloadApk(context: Context, url: String, expectedSha256: String? = null) {
        if (downloadJob?.isActive == true) return

        val httpUrl = url.toHttpUrlOrNull()
        if (httpUrl == null || !httpUrl.isHttps) {
            AppLogger.w(TAG, "拒绝非 HTTPS 更新下载地址")
            _downloadState.value = DownloadState.Error("下载失败: 仅支持 HTTPS 下载地址")
            return
        }
        val expectedHash = expectedSha256?.trim()?.takeIf { it.isNotEmpty() }

        _downloadState.value = DownloadState.Downloading(0)
        createNotificationChannel(context)
        showNotification(context, 0)

        downloadJob = downloadScope.launch {
            val fileName = "classtime_update.apk"
            val outputFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            try {
                if (outputFile.exists()) outputFile.delete()

                val request = Request.Builder().url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 10) Classtime-App")
                    .build()

                val response = getApiClient(context).newCall(request).execute()
                if (!response.isSuccessful) {
                    _downloadState.postValue(DownloadState.Error("下载失败: HTTP ${response.code}"))
                    withContext(Dispatchers.Main) { cancelNotification(context) }
                    return@launch
                }
                if (!response.request.url.isHttps) {
                    response.close()
                    _downloadState.postValue(DownloadState.Error("下载失败: 下载地址不是 HTTPS"))
                    withContext(Dispatchers.Main) { cancelNotification(context) }
                    return@launch
                }

                val body = response.body ?: run {
                    _downloadState.postValue(DownloadState.Error("下载失败: 响应为空"))
                    withContext(Dispatchers.Main) { cancelNotification(context) }
                    return@launch
                }

                val contentLength = body.contentLength()
                body.byteStream().use { inputStream ->
                    FileOutputStream(outputFile).use { outputStream ->
                        val buffer = ByteArray(8192)
                        var totalRead = 0L
                        var lastProgress = -1

                        while (true) {
                            val read = inputStream.read(buffer)
                            if (read == -1) break
                            outputStream.write(buffer, 0, read)
                            totalRead += read

                            if (contentLength > 0) {
                                val progress = ((totalRead * 100) / contentLength).toInt()
                                if (progress != lastProgress) {
                                    lastProgress = progress
                                    _downloadState.postValue(DownloadState.Downloading(progress))
                                    withContext(Dispatchers.Main) { showNotification(context, progress) }
                                }
                            }
                        }
                        outputStream.flush()
                    }
                }

                if (expectedHash != null) {
                    val actualHash = computeSha256(outputFile)
                    if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                        outputFile.delete()
                        AppLogger.e(TAG, "APK完整性校验失败: 期望=$expectedHash 实际=$actualHash")
                        _downloadState.postValue(DownloadState.Error("APK完整性校验失败，文件可能被篡改"))
                        withContext(Dispatchers.Main) { cancelNotification(context) }
                        return@launch
                    }
                    AppLogger.d(TAG, "APK完整性校验通过")
                }

                try {
                    verifyApkIdentity(context, outputFile)
                } catch (e: Exception) {
                    cleanupPartialFile(outputFile)
                    AppLogger.e(TAG, "APK 校验失败: ${e.message}")
                    _downloadState.postValue(DownloadState.Error(e.message ?: "APK 校验失败，请重新下载"))
                    withContext(Dispatchers.Main) { cancelNotification(context) }
                    return@launch
                }

                _downloadState.postValue(DownloadState.Success(outputFile))
                withContext(Dispatchers.Main) {
                    showCompleteNotification(context, outputFile)
                }
                AppLogger.d(TAG, "APK 下载完成: ${outputFile.absolutePath}")
            } catch (e: CancellationException) {
                cleanupPartialFile(outputFile)
                _downloadState.postValue(DownloadState.Error("下载已取消"))
                withContext(Dispatchers.Main) { cancelNotification(context) }
            } catch (e: Exception) {
                cleanupPartialFile(outputFile)
                AppLogger.e(TAG, "APK 下载异常", e)
                _downloadState.postValue(DownloadState.Error("下载失败: ${e.message}"))
                withContext(Dispatchers.Main) { cancelNotification(context) }
            }
        }
    }

    fun resetState() {
        _downloadState.postValue(DownloadState.Idle)
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.postValue(DownloadState.Idle)
    }

    private fun cleanupPartialFile(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (e: Exception) {
            AppLogger.w(TAG, "清理部分文件失败: ${e.message}")
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(8192)
            var read: Int
            while (fis.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "应用更新下载",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "显示APK下载进度" }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun showNotification(context: Context, progress: Int) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("正在下载更新")
            .setContentText("$progress%")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setProgress(100, progress, false)
            .setOngoing(true)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun showCompleteNotification(context: Context, file: File) {
        val installIntent = getInstallIntent(context, file)
        val pendingIntent = PendingIntent.getActivity(
            context, 0, installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("下载完成")
            .setContentText("点击安装新版本")
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun cancelNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
    }

    fun getInstallIntent(context: Context, file: File): Intent {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun canRequestInstall(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun getInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = android.net.Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else Intent()
    }

    @Suppress("DEPRECATION")
    private fun verifyApkIdentity(context: Context, file: File) {
        if (!file.exists() || file.length() == 0L) {
            throw SecurityException("安装包不存在或为空，请重新下载")
        }

        val packageManager = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNATURES)
        } ?: throw SecurityException("无法解析安装包，请重新下载")

        if (archiveInfo.packageName != context.packageName) {
            throw SecurityException("安装包包名不匹配，请从官方渠道下载")
        }

        val archiveCerts = getCertificateSha256(archiveInfo)
        val installedCerts = try {
            val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
            getCertificateSha256(installedInfo)
        } catch (e: PackageManager.NameNotFoundException) {
            throw SecurityException("无法读取已安装应用签名", e)
        }

        if (archiveCerts.isEmpty() || archiveCerts != installedCerts) {
            throw SecurityException("安装包签名与已安装应用不一致，请重新下载")
        }
    }

    @Suppress("DEPRECATION")
    private fun getCertificateSha256(packageInfo: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners
        } else {
            packageInfo.signatures
        } ?: return emptySet()

        return signatures.mapTo(mutableSetOf<String>()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }
    }

    fun installApk(context: Context, file: File) {
        try {
            verifyApkIdentity(context, file)
        } catch (e: Exception) {
            cleanupPartialFile(file)
            AppLogger.e(TAG, "安装前校验失败: ${e.message}")
            throw SecurityException(e.message ?: "安装包校验失败，请重新下载", e)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !canRequestInstall(context)) {
            context.startActivity(getInstallPermissionIntent(context))
            return
        }
        try {
            context.startActivity(getInstallIntent(context, file))
        } catch (e: Exception) {
            AppLogger.e(TAG, "安装APK失败", e)
        }
    }
}
