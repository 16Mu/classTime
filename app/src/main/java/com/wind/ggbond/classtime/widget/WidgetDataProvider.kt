package com.wind.ggbond.classtime.widget

import android.content.Context
import com.wind.ggbond.classtime.data.repository.TimetableQuery
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** 只取得共享查询服务，小部件不再持有 DAO 或独立课表规则。 */
internal object WidgetDataProvider {
    @EntryPoint @InstallIn(SingletonComponent::class)
    interface Access { fun timetableQuery(): TimetableQuery }
    suspend fun current(context: Context): TimetableQuery.Snapshot? =
        EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).timetableQuery().current()
    fun observe(context: Context) =
        EntryPointAccessors.fromApplication(context.applicationContext, Access::class.java).timetableQuery().observeCurrent()
}
