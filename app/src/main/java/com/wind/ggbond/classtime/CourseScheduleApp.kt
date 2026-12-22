package com.wind.ggbond.classtime

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.request.allowHardware
import com.wind.ggbond.classtime.worker.ShiguangUpdateWorker
import com.wind.ggbond.classtime.service.shiguang.ShiguangAutoSyncScheduler
import dagger.hilt.android.HiltAndroidApp
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.util.StartupTracker
import javax.inject.Inject

@HiltAndroidApp
class CourseScheduleApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {
    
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
    
    override fun newImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, 0.20)
                .build()
        }
        .allowHardware(true)
        .build()

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.INFO)
            .build()
    
}
