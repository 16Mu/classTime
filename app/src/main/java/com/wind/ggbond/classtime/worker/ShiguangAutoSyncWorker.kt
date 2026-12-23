package com.wind.ggbond.classtime.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncPreferences
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncRunCoordinator
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import com.wind.ggbond.classtime.service.shiguang.ShiguangBackgroundSessionRunner
import com.wind.ggbond.classtime.service.shiguang.ShiguangNavigationUrls
import com.wind.ggbond.classtime.service.shiguang.ShiguangNeedsUserActionException
import com.wind.ggbond.classtime.service.shiguang.ShiguangSessionStore
import com.wind.ggbond.classtime.service.shiguang.ShiguangSyncNotifications
import com.wind.ggbond.classtime.service.shiguang.ShiguangWarehouse
import com.wind.ggbond.classtime.service.shiguang.status
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock

@HiltWorker
internal class ShiguangAutoSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val warehouse: ShiguangWarehouse,
    private val sessions: ShiguangSessionStore,
    private val runner: ShiguangBackgroundSessionRunner,
    private val store: TimetableTransferStore,
    private val preferences: ShiguangAutoSyncPreferences,
    private val scheduler: ShiguangAutoSyncScheduler,
    private val notifications: ShiguangSyncNotifications,
    private val runCoordinator: ShiguangAutoSyncRunCoordinator
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = runCoordinator.mutex.withLock {
        doWorkLocked()
    }

    private suspend fun doWorkLocked(): Result {
        val manualRun = inputData.getBoolean(KEY_MANUAL_RUN, false)
        val startupRun = inputData.getBoolean(KEY_STARTUP_RUN, false)
        val settings = preferences.current()
        if (!manualRun && (!settings.enabled || settings.requiresUserAction)) return Result.success()

        return try {
            val binding = sessions.load() ?: run {
                if (manualRun) {
                    preferences.recordSync("尚未绑定教务系统，请先完成一次拾光课表导入")
                } else if (preferences.disableIfStillUnbound(sessions)) {
                    scheduler.refresh()
                }
                return Result.success()
            }
            val catalog = warehouse.load()
            val school = catalog.index.schools.singleOrNull { it.id == binding.schoolId }
                ?: throw ShiguangNeedsUserActionException("教务适配已不可用，请重新导入课表完成绑定")
            val adapter = school.adapters.singleOrNull { it.id == binding.adapterId }
                ?: throw ShiguangNeedsUserActionException("教务适配已不可用，请重新导入课表完成绑定")
            val script = warehouse.script(catalog, adapter)
            val navigationBinding = binding.copy(loginUrl = adapter.loginUrl)
            val fetched = runner.fetch(navigationBinding, script)
            val changes = store.applyAutoSync(binding.scheduleId, fetched.transfer, binding.sourceCourseIds)
            val cleanedPageUrl = ShiguangNavigationUrls.cleanPageUrl(fetched.pageUrl)
            sessions.update(binding) {
                it.copy(loginUrl = navigationBinding.loginUrl, pageUrl = cleanedPageUrl, sourceCourseIds = changes.sourceCourseIds,
                    promptAnswers = fetched.promptAnswers)
            }

            val wasPausedForUserAction = preferences.current().requiresUserAction
            preferences.recordSync(changes.status(), requiresUserAction = false)
            if (wasPausedForUserAction) scheduler.refresh()
            if (changes.added + changes.updated > 0 && preferences.current().notifyChanges) {
                notifications.postChanges(applicationContext, binding.schoolName, changes.added, changes.updated)
            }
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: ShiguangNeedsUserActionException) {
            if (!manualRun && error.retryable && runAttemptCount < 1) {
                return Result.retry()
            }
            preferences.recordSync(
                error.message ?: "需要打开教务系统完成验证",
                requiresUserAction = true
            )
            scheduler.refresh()
            Result.success()
        } catch (error: Exception) {
            val maxRetries = if (startupRun) MAX_STARTUP_RETRIES else MAX_RETRIES
            if (runAttemptCount < maxRetries) return Result.retry()
            preferences.recordSync(error.message?.take(MAX_STATUS_LENGTH) ?: "同步失败，请稍后重试")
            Result.failure()
        }
    }

    private companion object {
        const val KEY_MANUAL_RUN = "manual_run"
        const val KEY_STARTUP_RUN = "startup_run"
        const val MAX_RETRIES = 2
        const val MAX_STARTUP_RETRIES = 1
        const val MAX_STATUS_LENGTH = 240
    }
}
