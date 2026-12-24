// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDialog
import com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel
import com.wind.ggbond.classtime.util.AnnouncementAction
import com.wind.ggbond.classtime.util.AnnouncementInfo
import com.wind.ggbond.classtime.util.VersionUtils
import java.io.File

@Composable
fun AnnouncementDialog(
    announcement: AnnouncementInfo,
    currentVersion: String,
    onDismiss: () -> Unit,
    onUrlClick: ((String) -> Unit)? = null,
    downloadState: UpdateViewModel.DownloadState = UpdateViewModel.DownloadState.Idle,
    onAction: ((AnnouncementAction) -> Unit)? = null,
    onInstallFile: ((File) -> Unit)? = null
) {
    val isForce = announcement.isForce()
    val isDownloading = downloadState is UpdateViewModel.DownloadState.Downloading
    val scrollState = rememberScrollState()

    AppGlassDialog(
        onDismissRequest = { if (!isForce) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        properties = DialogProperties(
            dismissOnBackPress = !isForce,
            dismissOnClickOutside = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isForce || announcement.kind == AnnouncementInfo.KIND_ALERT -> "重要提醒"
                        announcement.kind == AnnouncementInfo.KIND_UPDATE || announcement.version != null -> "新版本提醒"
                        announcement.kind == AnnouncementInfo.KIND_MIGRATE -> "迁移提示"
                        else -> "公告"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isForce || announcement.kind == AnnouncementInfo.KIND_ALERT) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )

                if (!isForce) {
                    IconButton(onClick = onDismiss, Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "关闭", Modifier.size(18.dp))
                    }
                } else {
                    Spacer(modifier = Modifier.width(28.dp))
                }
            }

            if (announcement.publishTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = announcement.publishTime,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp, max = 380.dp)
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = announcement.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                announcement.version?.let { version ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = VersionUtils.display(version.versionName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (announcement.imageUrl.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    AsyncImage(
                        model = announcement.imageUrl,
                        contentDescription = announcement.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }

                if (announcement.content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (announcement.format == AnnouncementInfo.FORMAT_MARKDOWN) {
                        MarkdownText(text = announcement.content)
                    } else {
                        Text(
                            text = announcement.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                val versionLog = announcement.version?.updateLog.orEmpty()
                if (versionLog.isNotBlank() && versionLog.trim() != announcement.content.trim()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "更新内容",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (announcement.format == AnnouncementInfo.FORMAT_MARKDOWN) {
                        MarkdownText(text = versionLog)
                    } else {
                        Text(
                            text = versionLog,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (announcement.actions.isEmpty() && announcement.url.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "查看详情 >",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable(enabled = onUrlClick != null) {
                            onUrlClick?.invoke(announcement.url)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isDownloading) {
                val progress = (downloadState as UpdateViewModel.DownloadState.Downloading).progress
                Column(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "正在下载... $progress%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (downloadState is UpdateViewModel.DownloadState.Success && onInstallFile != null) {
                Button(
                    onClick = { onInstallFile(downloadState.file) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("安装更新")
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (announcement.actions.isNotEmpty()) {
                val primaryIndex = announcement.actions.indexOfFirst {
                    it.action != AnnouncementAction.ACTION_DISMISS
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    announcement.actions.forEachIndexed { index, action ->
                        when {
                            action.action == AnnouncementAction.ACTION_DISMISS -> {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(action.text) }
                            }
                            index == primaryIndex -> {
                                Button(
                                    onClick = { onAction?.invoke(action) },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(action.text) }
                            }
                            else -> {
                                OutlinedButton(
                                    onClick = {
                                        if (onAction != null) {
                                            onAction(action)
                                        } else if (action.action == AnnouncementAction.ACTION_OPEN_URL) {
                                            onUrlClick?.invoke(action.url.ifBlank { announcement.url })
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(action.text) }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (!isForce) {
                        TextButton(onClick = onDismiss) { Text("知道了") }
                    } else {
                        Button(onClick = onDismiss) { Text("我已了解") }
                    }
                }
            }
        }
    }
}
