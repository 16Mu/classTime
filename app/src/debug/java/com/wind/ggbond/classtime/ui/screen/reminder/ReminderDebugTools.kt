package com.wind.ggbond.classtime.ui.screen.reminder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NextPlan
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SettingsSuggest
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.domain.notification.CourseReminderKind
import com.wind.ggbond.classtime.service.DebugReminderTestEntryPoint
import com.wind.ggbond.classtime.service.ReminderTestBridge
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.util.ReminderDiagnostic
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 仅 Debug 构建可见的课程提醒测试与诊断工具区域。
 */
internal object ReminderDebugTools {
    const val isEnabled: Boolean = true

    @Composable
    fun ToolsSection(onShowMessage: (String) -> Unit) {
        val context = LocalContext.current
        val haptic = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        var showDialog by remember { mutableStateOf(false) }

        fun scheduleTest(
            kind: CourseReminderKind,
            requireTwoCourses: Boolean,
            successMessage: String,
            failMessage: String,
        ) {
            scope.launch {
                runScheduleTest(
                    context = context,
                    kind = kind,
                    requireTwoCourses = requireTwoCourses,
                    successMessage = successMessage,
                    failMessage = failMessage,
                    onShowMessage = onShowMessage,
                )
            }
        }

        Column {
            SectionTitle("工具")

            GlassPanelSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = RoundedCornerShape(18.dp),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    ReminderSettingsItem(
                        icon = Icons.Default.BugReport,
                        title = "提醒测试",
                        subtitle = "测试提醒功能是否正常",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showDialog = true
                        },
                    )
                }
            }
        }

        if (showDialog) {
            ReminderTestDialog(
                onDismiss = { showDialog = false },
                onTestImmediateReminder = {
                    scheduleTest(
                        kind = CourseReminderKind.START,
                        requireTwoCourses = false,
                        successMessage = "立即提醒测试成功，5秒后收到通知",
                        failMessage = "立即提醒测试失败",
                    )
                },
                onTestNextClassReminder = {
                    scheduleTest(
                        kind = CourseReminderKind.NEXT,
                        requireTwoCourses = true,
                        successMessage = "下节课提醒测试成功，5秒后收到通知",
                        failMessage = "下节课提醒测试失败",
                    )
                },
                onTestCourseStartReminder = {
                    scheduleTest(
                        kind = CourseReminderKind.START,
                        requireTwoCourses = false,
                        successMessage = "上课提醒测试成功，5秒后收到通知",
                        failMessage = "上课提醒测试失败",
                    )
                },
                onTestCourseEndReminder = {
                    scheduleTest(
                        kind = CourseReminderKind.END,
                        requireTwoCourses = false,
                        successMessage = "下课提醒测试成功，5秒后收到通知",
                        failMessage = "下课提醒测试失败",
                    )
                },
                onTestAllReminders = {
                    scope.launch {
                        try {
                            onShowMessage("开始测试所有提醒功能...")
                            delay(1000)
                            runScheduleTest(
                                context,
                                CourseReminderKind.START,
                                false,
                                "立即提醒测试成功，5秒后收到通知",
                                "立即提醒测试失败",
                                onShowMessage,
                            )
                            delay(2000)
                            runScheduleTest(
                                context,
                                CourseReminderKind.NEXT,
                                true,
                                "下节课提醒测试成功，5秒后收到通知",
                                "下节课提醒测试失败",
                                onShowMessage,
                            )
                            delay(2000)
                            runScheduleTest(
                                context,
                                CourseReminderKind.START,
                                false,
                                "上课提醒测试成功，5秒后收到通知",
                                "上课提醒测试失败",
                                onShowMessage,
                            )
                            delay(2000)
                            runScheduleTest(
                                context,
                                CourseReminderKind.END,
                                false,
                                "下课提醒测试成功，5秒后收到通知",
                                "下课提醒测试失败",
                                onShowMessage,
                            )
                            delay(2000)
                            onShowMessage("所有提醒测试完成")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            onShowMessage("批量测试失败: ${e.message}")
                        }
                    }
                },
                onRunDiagnostic = {
                    scope.launch {
                        runReminderDiagnostic(context, onShowMessage)
                    }
                },
            )
        }
    }

    private suspend fun runScheduleTest(
        context: Context,
        kind: CourseReminderKind,
        requireTwoCourses: Boolean,
        successMessage: String,
        failMessage: String,
        onShowMessage: (String) -> Unit,
    ) {
        try {
            val entryPoint = EntryPointAccessors.fromApplication(
                context.applicationContext,
                DebugReminderTestEntryPoint::class.java,
            )
            val currentSchedule = entryPoint.scheduleRepository().getCurrentSchedule()
            if (currentSchedule == null) {
                onShowMessage("未找到当前课表，请先导入课表")
                return
            }
            val courses = entryPoint.courseRepository().getAllCoursesBySchedule(currentSchedule.id).first()
            if (courses.isEmpty()) {
                onShowMessage("当前课表没有课程")
                return
            }
            if (requireTwoCourses && courses.size < 2) {
                onShowMessage("至少需要2门课程才能测试下节课提醒")
                return
            }
            val targetCourse = if (requireTwoCourses) courses[1] else courses[0]
            val triggerTime = System.currentTimeMillis() + 5000
            val success = ReminderTestBridge.scheduleTestNotification(
                context = context,
                courseId = targetCourse.id,
                kind = kind,
                triggerTime = triggerTime,
            )
            onShowMessage(if (success) successMessage else failMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onShowMessage("测试失败: ${e.message}")
        }
    }

    private fun runReminderDiagnostic(
        context: Context,
        onShowMessage: (String) -> Unit,
    ) {
        try {
            val results = ReminderDiagnostic.runDiagnostic(context)
            val summary = ReminderDiagnostic.getDiagnosticSummary(results)
            val report = StringBuilder()
            report.appendLine(summary)
            report.appendLine()
            results.forEach { result ->
                val statusIcon = if (result.status) "OK" else "FAIL"
                report.appendLine("[$statusIcon] ${result.item}")
                report.appendLine("   ${result.description}")
                if (result.suggestion.isNotEmpty()) {
                    report.appendLine("   建议：${result.suggestion}")
                }
                report.appendLine()
            }
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("提醒诊断报告", report.toString())
            clipboard.setPrimaryClip(clip)
            onShowMessage("$summary\n详细报告已复制到剪贴板")
        } catch (e: Exception) {
            onShowMessage("诊断失败: ${e.message}")
        }
    }
}

@Composable
private fun ReminderTestDialog(
    onDismiss: () -> Unit,
    onTestImmediateReminder: () -> Unit,
    onTestNextClassReminder: () -> Unit,
    onTestCourseStartReminder: () -> Unit,
    onTestCourseEndReminder: () -> Unit,
    onTestAllReminders: () -> Unit,
    onRunDiagnostic: () -> Unit,
) {
    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.BugReport,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text("课程提醒测试")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "选择要测试的提醒功能：",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = { onTestImmediateReminder(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Notifications, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("立即提醒测试")
                }
                TextButton(
                    onClick = { onTestNextClassReminder(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Filled.NextPlan, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("下节课提醒测试")
                }
                TextButton(
                    onClick = { onTestCourseStartReminder(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("上课提醒测试")
                }
                TextButton(
                    onClick = { onTestCourseEndReminder(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Stop, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("下课提醒测试")
                }

                HorizontalDivider()

                OutlinedButton(
                    onClick = { onRunDiagnostic(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.SettingsSuggest, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("运行诊断")
                }
                Button(
                    onClick = { onTestAllReminders(); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.SelectAll, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("全部测试")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
