package com.wind.ggbond.classtime.di

import com.wind.ggbond.classtime.data.repository.SettingsRepositoryImpl
import com.wind.ggbond.classtime.domain.notification.NotificationCoordinator
import com.wind.ggbond.classtime.domain.notification.NotificationPolicyProvider
import com.wind.ggbond.classtime.domain.notification.NotificationRenderer
import com.wind.ggbond.classtime.domain.notification.NotificationRuntimeStore
import com.wind.ggbond.classtime.domain.notification.NotificationTriggerScheduler
import com.wind.ggbond.classtime.service.AndroidNotificationRenderer
import com.wind.ggbond.classtime.service.AndroidNotificationTriggerScheduler
import com.wind.ggbond.classtime.service.CourseTimetableNotificationSource
import com.wind.ggbond.classtime.service.ExportService
import com.wind.ggbond.classtime.service.SharedPreferencesNotificationRuntimeStore
import com.wind.ggbond.classtime.service.UnifiedReminderScheduler
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.contract.IDataExporter
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ServiceModule {

    @Binds
    @Singleton
    abstract fun bindAlarmScheduler(
        impl: UnifiedReminderScheduler,
    ): IAlarmScheduler

    @Binds
    @Singleton
    abstract fun bindDataExporter(
        impl: ExportService,
    ): IDataExporter

    @Binds
    @Singleton
    abstract fun bindNotificationPolicyProvider(
        impl: SettingsRepositoryImpl,
    ): NotificationPolicyProvider

    @Binds
    @Singleton
    abstract fun bindNotificationRenderer(
        impl: AndroidNotificationRenderer,
    ): NotificationRenderer

    @Binds
    @Singleton
    abstract fun bindNotificationTriggerScheduler(
        impl: AndroidNotificationTriggerScheduler,
    ): NotificationTriggerScheduler

    @Binds
    @Singleton
    abstract fun bindNotificationRuntimeStore(
        impl: SharedPreferencesNotificationRuntimeStore,
    ): NotificationRuntimeStore

    companion object {
        @Provides
        @Singleton
        fun provideNotificationCoordinator(
            courseTimetableNotificationSource: CourseTimetableNotificationSource,
            policyProvider: NotificationPolicyProvider,
            renderer: NotificationRenderer,
            triggerScheduler: NotificationTriggerScheduler,
            runtimeStore: NotificationRuntimeStore,
        ): NotificationCoordinator = NotificationCoordinator(
            sources = listOf(courseTimetableNotificationSource),
            policyProvider = policyProvider,
            renderer = renderer,
            triggerScheduler = triggerScheduler,
            runtimeStore = runtimeStore,
        )
    }
}
