package com.wind.ggbond.classtime.ui.screen.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.wind.ggbond.classtime.service.contract.IDataExporter
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog

@Composable
fun ExportResultDialog(
    result: IDataExporter.ExportResult,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    fun finish(action: (() -> Unit)? = null) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        action?.invoke()
        onDismiss()
    }

    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (result.success) "导出成功" else "导出失败") },
        text = {
            SelectionContainer {
                Text(
                    buildString {
                        append(
                            if (result.success) result.filePath ?: "课表文件已保存"
                            else result.errorMessage ?: "无法导出课表，请重试"
                        )
                        result.warning?.takeIf { it.isNotBlank() }?.let { append("\n\n").append(it) }
                    },
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = { TextButton(onClick = { finish() }) { Text("完成") } },
        dismissButton = {
            if (result.success) Row {
                onShare?.let { action -> TextButton(onClick = { finish(action) }) { Text("分享") } }
                onOpen?.let { action -> TextButton(onClick = { finish(action) }) { Text("打开") } }
            }
        },
    )
}
