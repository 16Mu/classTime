package com.wind.ggbond.classtime.service

import android.content.Context
import android.content.Intent

/**
 * Release 构建不打包任何提醒测试广播处理逻辑。
 */
internal object ReminderTestBridge {
    fun isTestAction(action: String): Boolean = false

    suspend fun handleTestBroadcast(context: Context, intent: Intent) = Unit
}
