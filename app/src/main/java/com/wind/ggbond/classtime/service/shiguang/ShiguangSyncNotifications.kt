package com.wind.ggbond.classtime.service.shiguang

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.wind.ggbond.classtime.MainActivity
import com.wind.ggbond.classtime.R
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class ShiguangSyncNotifications @Inject constructor() {
    fun postChanges(context: Context, schoolName: String, added: Int, updated: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled() ||
            (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
        ) return

        manager.createNotificationChannel(NotificationChannel(
            CHANNEL_ID,
            "教务课表更新",
            NotificationManager.IMPORTANCE_DEFAULT
        ))
        val tap = PendingIntent.getActivity(
            context,
            REQUEST_CODE,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val parts = buildList {
            if (added > 0) add("新增 $added 门")
            if (updated > 0) add("更新 $updated 门")
        }
        val title = if (schoolName.isBlank()) "教务课表已更新" else "$schoolName · 课表已更新"
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(parts.joinToString("，"))
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        manager.notify(TAG, NOTIFICATION_ID, notification)
    }

    private companion object {
        const val CHANNEL_ID = "shiguang_course_sync"
        const val TAG = "shiguang-course-sync"
        const val REQUEST_CODE = 8204
        const val NOTIFICATION_ID = 8204
    }
}
