package com.wind.ggbond.classtime.di

import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 仅调试构建提供设备验收数据入口。 */
@EntryPoint @InstallIn(SingletonComponent::class)
interface DebugDatabaseAccess { fun courseDatabase(): CourseDatabase }
