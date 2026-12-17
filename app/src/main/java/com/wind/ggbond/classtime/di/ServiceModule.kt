package com.wind.ggbond.classtime.di

import com.wind.ggbond.classtime.service.UnifiedReminderScheduler
import com.wind.ggbond.classtime.service.ExportService
import com.wind.ggbond.classtime.service.contract.IAlarmScheduler
import com.wind.ggbond.classtime.service.contract.IDataExporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ServiceModule {

    @Binds
    @Singleton
    abstract fun bindAlarmScheduler(
        impl: UnifiedReminderScheduler
    ): IAlarmScheduler

    @Binds
    @Singleton
    abstract fun bindDataExporter(
        impl: ExportService
    ): IDataExporter
}
