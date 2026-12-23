package com.wind.ggbond.classtime.ui.screen.reminder

import androidx.compose.runtime.Composable

/**
 * Release 构建不包含提醒测试入口与测试弹窗 UI。
 */
internal object ReminderDebugTools {
    const val isEnabled: Boolean = false

    @Composable
    fun ToolsSection(onShowMessage: (String) -> Unit) = Unit
}
