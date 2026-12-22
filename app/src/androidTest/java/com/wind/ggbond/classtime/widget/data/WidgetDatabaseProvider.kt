package com.wind.ggbond.classtime.widget.data

import android.content.Context
import com.wind.ggbond.classtime.data.local.database.CourseDatabase
import com.wind.ggbond.classtime.di.DebugDatabaseAccess
import dagger.hilt.android.EntryPointAccessors

internal object WidgetDatabaseProvider {
    fun getDatabase(context: Context): CourseDatabase =
        EntryPointAccessors.fromApplication(context.applicationContext, DebugDatabaseAccess::class.java).courseDatabase()
}
