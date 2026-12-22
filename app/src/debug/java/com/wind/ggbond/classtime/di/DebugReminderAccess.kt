package com.wind.ggbond.classtime.di

import com.wind.ggbond.classtime.service.UnifiedReminderScheduler
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 设备测试使用与广播接收器相同的调度实例和互斥锁。 */
@EntryPoint @InstallIn(SingletonComponent::class)
interface DebugReminderAccess {
    fun reminderScheduler(): UnifiedReminderScheduler
}
