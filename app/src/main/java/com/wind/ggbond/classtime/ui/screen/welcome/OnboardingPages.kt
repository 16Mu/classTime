package com.wind.ggbond.classtime.ui.screen.welcome

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

// ==================== 第1页：欢迎 ====================

/**
 * 欢迎页 - 大标题 + 简洁品牌介绍
 * 视觉焦点：App名称、用途与三个核心标签
 */
@Composable
fun WelcomePage(
    primaryColor: Color,
    textColor: Color,
    surfaceColor: Color
) {
    // 入场动画控制
    var animStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        animStarted = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Logo圆形容器（弹性缩放动画）
        val logoScale by animateFloatAsState(
            targetValue = if (animStarted) 1f else 0.5f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "logoScale"
        )
        val logoAlpha by animateFloatAsState(
            targetValue = if (animStarted) 1f else 0f,
            animationSpec = tween(600),
            label = "logoAlpha"
        )

        Surface(
            modifier = Modifier
                .size(100.dp)
                .graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                    alpha = logoAlpha
                },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.height(32.dp))

        // 主标题（从下方滑入）
        AnimatedVisibility(
            visible = animStarted,
            enter = fadeIn(tween(700)) + slideInVertically(
                tween(700, easing = FastOutSlowInEasing),
                initialOffsetY = { 60 }
            )
        ) {
            Text(
                text = "时课",
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.ExtraBold,
                color = textColor,
                letterSpacing = 2.sp
            )
        }

        Spacer(Modifier.height(8.dp))

        // 副标题（延迟滑入）
        AnimatedVisibility(
            visible = animStarted,
            enter = fadeIn(tween(700, delayMillis = 200)) + slideInVertically(
                tween(700, delayMillis = 200, easing = FastOutSlowInEasing),
                initialOffsetY = { 40 }
            )
        ) {
            Text(
                text = "课表管理与课程提醒",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(48.dp))

        // 三个核心标签（横排淡入）
        AnimatedVisibility(
            visible = animStarted,
            enter = fadeIn(tween(600, delayMillis = 500))
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OnboardingTag(Icons.Outlined.Lock, "本地存储", surfaceColor)
                OnboardingTag(Icons.Outlined.School, "教务导入", surfaceColor)
                OnboardingTag(Icons.Outlined.Notifications, "课前提醒", surfaceColor)
            }
        }
    }
}

/**
 * 小标签组件（圆角药丸形状）
 */
@Composable
private fun OnboardingTag(
    icon: ImageVector,
    text: String,
    surfaceColor: Color
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = surfaceColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(icon, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

// ==================== 第2页：核心亮点 ====================

/**
 * 核心功能页 - 3个纵向卡片，说明导入、分享和调课能力
 */
@Composable
fun HighlightsPage(
    primaryColor: Color,
    textColor: Color,
    surfaceColor: Color
) {
    var animStarted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(150)
        animStarted = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 页面标题
        AnimatedVisibility(
            visible = animStarted,
            enter = fadeIn(tween(600)) + slideInVertically(
                tween(600, easing = FastOutSlowInEasing),
                initialOffsetY = { -30 }
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "课表管理",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        // 三个特性卡片（依次滑入）
        val features = listOf(
            Triple(Icons.Outlined.CloudDownload, "教务导入", "登录教务网页，确认后导入课程"),
            Triple(Icons.Outlined.Sync, "课表传输", "从文件导入，或扫码接收分享的课表"),
            Triple(Icons.Outlined.EditCalendar, "临时调课", "记录调整，课表随之更新")
        )

        features.forEachIndexed { index, (icon, title, desc) ->
            AnimatedVisibility(
                visible = animStarted,
                enter = fadeIn(
                    tween(500, delayMillis = 300 + index * 180)
                ) + slideInVertically(
                    tween(500, delayMillis = 300 + index * 180, easing = FastOutSlowInEasing),
                    initialOffsetY = { 60 }
                )
            ) {
                FeatureCard(
                    icon = icon,
                    title = title,
                    description = desc,
                    primaryColor = primaryColor,
                    textColor = textColor,
                    surfaceColor = surfaceColor
                )
            }
            if (index < features.size - 1) {
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

/**
 * 特性卡片组件（图标在左，文字在右）
 */
@Composable
private fun FeatureCard(
    icon: ImageVector,
    title: String,
    description: String,
    primaryColor: Color,
    textColor: Color,
    surfaceColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = surfaceColor,
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧图标容器
            Surface(
                modifier = Modifier.size(48.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(Modifier.width(14.dp))

            // 右侧文字
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// ==================== 第3页：开始使用与条款确认 ====================

/**
 * 开始使用页 - 展示实际操作路径、完整条款入口和独立的同意选择
 */
@Composable
fun GetStartedPage(
    primaryColor: Color,
    textColor: Color,
    surfaceColor: Color,
    disclaimerChecked: Boolean,
    onDisclaimerCheckedChange: (Boolean) -> Unit,
    context: Context
) {
    val disclaimerContent = remember(context) {
        context.assets.open("disclaimer.txt").bufferedReader().use { it.readText() }
    }
    var showDisclaimer by rememberSaveable { mutableStateOf(false) }

    if (showDisclaimer) {
        DisclaimerDialog(
            content = disclaimerContent,
            onDismiss = { showDisclaimer = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = "开始使用",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "先导入课表；提醒可以稍后设置。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))

        val steps = listOf(
            Triple(Icons.Outlined.CloudDownload, "导入课表", "教务网页、文件或扫码都可以"),
            Triple(Icons.Outlined.CalendarMonth, "核对学期与作息", "确认课程周次和上课时间"),
            Triple(Icons.Outlined.Notifications, "按需开启提醒", "可稍后调整通知时间")
        )

        steps.forEachIndexed { index, (icon, title, description) ->
            StepItem(
                stepNumber = index + 1,
                icon = icon,
                title = title,
                description = description,
                primaryColor = primaryColor,
                textColor = textColor
            )
            if (index < steps.size - 1) Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(20.dp))

        Card(
            onClick = { showDisclaimer = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = surfaceColor)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = primaryColor
                )
                Text(
                    text = "阅读免责声明与用户协议",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .toggleable(
                    value = disclaimerChecked,
                    role = Role.Checkbox,
                    onValueChange = onDisclaimerCheckedChange
                )
                .semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = disclaimerChecked,
                onCheckedChange = null
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "我已阅读并同意《免责声明与用户协议》",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DisclaimerDialog(
    content: String,
    onDismiss: () -> Unit
) {
    val scrollState = rememberScrollState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "免责声明与用户协议",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                }

                HorizontalDivider()

                Text(
                    text = content,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 24.sp
                )

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("返回引导")
                }
            }
        }
    }
}

/**
 * 步骤项组件（序号圆圈 + 图标 + 文字）
 */
@Composable
private fun StepItem(
    stepNumber: Int,
    icon: ImageVector,
    title: String,
    description: String,
    primaryColor: Color,
    textColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 序号圆圈
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "$stepNumber",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(Modifier.width(14.dp))

        // 文字区域
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = textColor
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }

        // 右侧图标
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = primaryColor
        )
    }
}
