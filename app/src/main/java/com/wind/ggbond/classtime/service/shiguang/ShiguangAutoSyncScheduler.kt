package com.wind.ggbond.classtime.service.shiguang

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.worker.ShiguangAutoSyncWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ShiguangAutoSyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: ShiguangAutoSyncPreferences,
    private val sessions: ShiguangSessionStore
) {
    private val refreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pendingRefresh: Job? = null

    @Synchronized
    fun refresh() {
        pendingRefresh?.cancel()
        val config = preferences.current()
        if (!config.enabled || sessions.binding.value != null) {
            updatePeriodicWork(config)
            return
        }
        // 冷启动时状态流尚未加载。在确认绑定前不排入新任务，已暂停的任务立即撤销。
        if (config.requiresUserAction) updatePeriodicWork(config)
        pendingRefresh = refreshScope.launch {
            try {
                if (sessions.load() == null) preferences.disableIfStillUnbound(sessions)
                synchronized(this@ShiguangAutoSyncScheduler) {
                    ensureActive()
                    updatePeriodicWork(preferences.current())
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                AppLogger.w("ShiguangAutoSync", "暂时无法核对教务同步状态，将在下次刷新时重试")
            }
        }
    }

    private fun updatePeriodicWork(config: ShiguangAutoSyncSettings) {
        val work = WorkManager.getInstance(context)
        if (!config.enabled || config.requiresUserAction) {
            work.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ShiguangAutoSyncWorker>(config.intervalHours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        work.enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun syncNow() {
        val request = OneTimeWorkRequestBuilder<ShiguangAutoSyncWorker>()
            .setInputData(Data.Builder().putBoolean(KEY_MANUAL_RUN, true).build())
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(MANUAL_WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    @Synchronized
    fun cancelAll() {
        pendingRefresh?.cancel()
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(PERIODIC_WORK_NAME)
            cancelUniqueWork(MANUAL_WORK_NAME)
        }
    }

    private companion object {
        const val PERIODIC_WORK_NAME = "shiguang-course-auto-sync"
        const val MANUAL_WORK_NAME = "shiguang-course-sync-now"
        const val KEY_MANUAL_RUN = "manual_run"
    }
}
