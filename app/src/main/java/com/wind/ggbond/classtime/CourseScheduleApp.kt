package com.wind.ggbond.classtime

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.wind.ggbond.classtime.worker.ShiguangUpdateWorker
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import dagger.hilt.android.HiltAndroidApp
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.StartupTracker
import javax.inject.Inject

@HiltAndroidApp
class CourseScheduleApp : Application(), Configuration.Provider {
    
    @Inject
    lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var timetableChanges: com.wind.ggbond.classtime.service.TimetableChangeObserver
    @Inject internal lateinit var shiguangAutoSyncScheduler: ShiguangAutoSyncScheduler
    
    companion object {
        private const val TAG = "CourseScheduleApp"
    }
    
    override fun onCreate() {
        StartupTracker.markAppCreateStart()
        super.onCreate()
        timetableChanges.start()
        ShiguangUpdateWorker.enqueue(this)
        shiguangAutoSyncScheduler.refresh()
        shiguangAutoSyncScheduler.triggerStartupSyncIfNeeded()
        StartupTracker.markAppCreateEnd()
        AppLogger.d(TAG, "Application 已启动，WorkManager 配置已就绪")
    }
    
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.INFO)
            .build()
    
}
