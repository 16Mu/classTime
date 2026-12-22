// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.screen.reminder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.service.CourseReminderNotifications
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDropdownMenu
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar

/**
 * 手机品牌枚举
 * 用于品牌切换和品牌专属教程匹配
 */
enum class PhoneBrand(val displayName: String) {
    AUTO("自动检测"),
    XIAOMI("小米 / Redmi"),
    HUAWEI("华为 / 荣耀"),
    OPPO("OPPO"),
    VIVO("vivo / iQOO"),
    ONEPLUS("一加"),
    REALME("真我 realme"),
    BLACKSHARK("黑鲨"),
    SAMSUNG("三星"),
    MEIZU("魅族"),
    OTHER("其他 Android")
}

/**
 * 权限教程页面（三级页面）
 * 针对特定权限展示品牌专属的设置教程和一键跳转
 *
 * @param navController 导航控制器
 * @param permissionTypeName 权限类型名称（PermissionType 枚举的 name）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionTutorialScreen(
    navController: NavController,
    permissionTypeName: String
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // 解析权限类型
    val permissionType = remember {
        try {
            PermissionType.valueOf(permissionTypeName)
        } catch (e: IllegalArgumentException) {
            PermissionType.NOTIFICATION
        }
    }

    // 自动检测当前品牌
    val detectedBrand = remember { detectCurrentBrand() }

    // 当前选中的品牌（默认自动检测）
    var selectedBrand by remember { mutableStateOf(PhoneBrand.AUTO) }

    // 品牌选择菜单展开状态
    var showBrandMenu by remember { mutableStateOf(false) }

    // 实际使用的品牌（AUTO 时使用检测到的品牌）
    val activeBrand = if (selectedBrand == PhoneBrand.AUTO) detectedBrand else selectedBrand

    // 获取该权限在该品牌下的教程数据
    val tutorialData = remember(permissionType, activeBrand) {
        getTutorialData(permissionType, activeBrand)
    }

    // 页面标题
    val pageTitle = remember(permissionType) {
        getPermissionTitle(permissionType)
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text(pageTitle) },
                navigationIcon = {
                    IconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        navController.navigateUp()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    // 右上角品牌切换按钮
                    Box {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showBrandMenu = true
                        }) {
                            Icon(Icons.Default.PhoneAndroid, "切换品牌")
                        }
                        // 品牌选择下拉菜单
                        AppGlassDropdownMenu(
                            expanded = showBrandMenu,
                            onDismissRequest = { showBrandMenu = false }
                        ) {
                            PhoneBrand.entries.forEach { brand ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            // 当前选中标记
                                            if (brand == selectedBrand) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                            } else {
                                                Spacer(modifier = Modifier.width(24.dp))
                                            }
                                            Text(
                                                text = if (brand == PhoneBrand.AUTO) {
                                                    "${brand.displayName}（${detectedBrand.displayName}）"
                                                } else {
                                                    brand.displayName
                                                }
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedBrand = brand
                                        showBrandMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 当前系统信息
            item {
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.PhoneAndroid,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "当前系统: ${activeBrand.displayName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedBrand == PhoneBrand.AUTO) {
                            Text(
                                text = "（自动检测）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            // 权限说明
            item {
                Text(
                    text = tutorialData.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
            }

            // 操作步骤标题
            item {
                Text(
                    text = "操作步骤",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // 步骤列表外框
            item {
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        tutorialData.steps.forEachIndexed { index, step ->
                            TutorialStepItem(
                                stepNumber = index + 1,
                                content = step
                            )
                        }
                    }
                }
            }

            // 一键跳转按钮
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        openPermissionSettings(context, permissionType)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("跳转到系统设置", fontWeight = FontWeight.Bold)
                }
            }

            if (permissionType == PermissionType.LIVE_NOTIFICATION) {
                item {
                    OutlinedButton(
                        onClick = { openPermissionSettings(context, PermissionType.LIVE_BANNER) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("设置实时通知横幅") }
                }
            }
        }
    }
}

/**
 * 教程步骤项
 * 显示序号和步骤内容
 */
@Composable
private fun TutorialStepItem(
    stepNumber: Int,
    content: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 步骤序号圆圈
        Surface(
            modifier = Modifier.size(28.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stepNumber.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        // 步骤描述
        Text(
            text = content,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 22.sp,
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp)
        )
    }
}

// ==================== 数据与工具函数 ====================

/**
 * 教程数据类
 */
data class TutorialData(
    val description: String,    // 权限说明
    val steps: List<String>     // 操作步骤列表
)

/**
 * 获取权限页面标题
 */
private fun getPermissionTitle(type: PermissionType): String {
    return when (type) {
        PermissionType.NOTIFICATION -> "通知权限设置"
        PermissionType.EXACT_ALARM -> "准时提醒设置"
        PermissionType.LIVE_NOTIFICATION -> "实时通知权限设置"
        PermissionType.LIVE_BANNER -> "实时通知横幅设置"
    }
}

/**
 * 自动检测当前手机品牌
 */
private fun detectCurrentBrand(): PhoneBrand {
    val manufacturer = Build.MANUFACTURER.lowercase()
    return when {
        manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco") -> PhoneBrand.XIAOMI
        manufacturer.contains("huawei") || manufacturer.contains("honor") -> PhoneBrand.HUAWEI
        manufacturer.contains("oppo") -> PhoneBrand.OPPO
        manufacturer.contains("vivo") || manufacturer.contains("iqoo") -> PhoneBrand.VIVO
        manufacturer.contains("oneplus") -> PhoneBrand.ONEPLUS
        manufacturer.contains("realme") -> PhoneBrand.REALME
        manufacturer.contains("blackshark") || manufacturer.contains("black shark") -> PhoneBrand.BLACKSHARK
        manufacturer.contains("samsung") -> PhoneBrand.SAMSUNG
        manufacturer.contains("meizu") -> PhoneBrand.MEIZU
        else -> PhoneBrand.OTHER
    }
}

/**
 * 跳转到系统设置页面
 * 根据权限类型跳转到对应的系统设置入口
 */
private fun openPermissionSettings(context: Context, type: PermissionType) {
    try {
        when (type) {
            PermissionType.LIVE_NOTIFICATION -> {
                val intent = CourseReminderNotifications.promotionSettings(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                try { context.startActivity(intent) }
                catch (_: android.content.ActivityNotFoundException) {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            PermissionType.LIVE_BANNER -> {
                CourseReminderNotifications.ensureLiveChannel(context)
                context.startActivity(CourseReminderNotifications.channelSettings(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PermissionType.NOTIFICATION -> {
                // 跳转到应用通知设置
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                    }
                }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }

            PermissionType.EXACT_ALARM -> {
                // 跳转到精确闹钟设置
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            }

        }
    } catch (e: Exception) {
        // 降级方案：打开应用详情页
        openAppDetailsSettings(context)
    }
}

/**
 * 打开应用详情页（降级方案）
 */
private fun openAppDetailsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        AppLogger.e("PermissionTutorial", "打开应用详情页失败", e)
    }
}

/**
 * 获取权限教程数据
 * 根据权限类型和手机品牌返回对应的教程说明和步骤
 */
private fun getTutorialData(type: PermissionType, brand: PhoneBrand): TutorialData {
    return when (type) {
        PermissionType.NOTIFICATION -> getNotificationTutorial(brand)
        PermissionType.EXACT_ALARM -> getExactAlarmTutorial(brand)
        PermissionType.LIVE_NOTIFICATION, PermissionType.LIVE_BANNER -> getLiveNotificationTutorial(brand)
    }
}

// ==================== 各权限的品牌教程数据 ====================

private fun getLiveNotificationTutorial(brand: PhoneBrand): TutorialData {
    val colorOs = brand in setOf(PhoneBrand.OPPO, PhoneBrand.ONEPLUS, PhoneBrand.REALME)
    return TutorialData(
        description = if (colorOs) "需同时开启「横幅通知」和「实时通知」，缺少任意一项都会影响课程实时提醒。" else "实时通知需要系统授权；部分系统还需要单独开启横幅通知。",
        steps = listOf(
            "在系统的「时课」通知设置中开启「允许通知」",
            if (colorOs) "开启「横幅通知」和「实时通知」（部分版本称「流体云」）" else "开启「实时通知」或「允许实时动态」",
            "在「课程实时通知」通知类别中允许横幅或弹出通知",
            "返回时课，课前或上课期间将显示课程、地点和剩余时间"
        )
    )
}

/**
 * 通知权限教程
 */
private fun getNotificationTutorial(brand: PhoneBrand): TutorialData {
    val description = "通知权限是课程提醒的基础，没有此权限将无法收到任何提醒通知。"
    val steps = when (brand) {
        PhoneBrand.XIAOMI -> listOf(
            "打开手机「设置」",
            "进入「应用设置」>「应用管理」",
            "找到「时课」应用",
            "点击「通知管理」",
            "开启「允许通知」总开关",
            "建议同时开启「锁屏通知」和「横幅通知」"
        )
        PhoneBrand.HUAWEI -> listOf(
            "打开手机「设置」",
            "进入「通知」>「应用通知管理」",
            "找到「时课」应用",
            "开启「允许通知」",
            "建议选择「横幅」显示方式"
        )
        PhoneBrand.OPPO -> listOf(
            "打开手机「设置」",
            "进入「通知与状态栏」>「通知管理」",
            "找到「时课」应用",
            "开启「允许通知」",
            "建议开启「允许横幅通知」"
        )
        PhoneBrand.VIVO -> listOf(
            "打开手机「设置」",
            "进入「通知与状态栏」>「应用通知管理」",
            "找到「时课」应用",
            "开启「允许通知」",
            "建议开启「悬浮通知」"
        )
        PhoneBrand.ONEPLUS -> listOf(
            "打开手机「设置」",
            "进入「通知与状态栏」>「通知管理」",
            "找到「时课」应用",
            "开启「允许通知」和「横幅通知」"
        )
        PhoneBrand.REALME -> listOf(
            "打开手机「设置」",
            "进入「通知与状态栏」>「通知管理」",
            "找到「时课」应用",
            "开启「允许通知」",
            "建议开启「横幅通知」"
        )
        PhoneBrand.SAMSUNG -> listOf(
            "打开手机「设置」",
            "进入「通知」",
            "找到「时课」应用",
            "开启通知开关",
            "建议设置为「简要弹出」或「详细弹出」"
        )
        PhoneBrand.MEIZU -> listOf(
            "打开手机「设置」",
            "进入「通知和状态栏」>「通知管理」",
            "找到「时课」应用",
            "开启「允许通知」和「悬浮通知」"
        )
        PhoneBrand.BLACKSHARK -> listOf(
            "打开手机「设置」",
            "进入「应用设置」>「应用管理」",
            "找到「时课」应用",
            "点击「通知管理」，开启通知"
        )
        else -> listOf(
            "打开手机「设置」",
            "进入「应用」或「应用管理」",
            "找到「时课」应用",
            "开启「通知」权限",
            "建议同时开启横幅/悬浮通知"
        )
    }
    return TutorialData(description, steps)
}

/**
 * 准时提醒权限教程
 */
private fun getExactAlarmTutorial(brand: PhoneBrand): TutorialData {
    val description = "准时提醒权限（系统设置中称为「闹钟和提醒」）仅用于让课程通知在设定时间准时送达，不会弹出闹钟界面或播放闹铃。" +
            "例如课程 9:00 开始，设置提前 10 分钟提醒，通知会在 8:50 准时送达。" +
            "如果没有此权限，通知可能延迟数分钟。"
    val steps = when (brand) {
        PhoneBrand.XIAOMI -> listOf(
            "打开手机「设置」",
            "进入「应用设置」>「应用管理」",
            "找到「时课」应用",
            "点击「权限管理」>「其他权限」",
            "找到「闹钟和提醒」并开启"
        )
        PhoneBrand.HUAWEI -> listOf(
            "打开手机「设置」",
            "进入「应用」>「应用管理」",
            "找到「时课」应用",
            "点击「权限」",
            "找到「闹钟和提醒」并开启"
        )
        PhoneBrand.OPPO -> listOf(
            "打开手机「设置」",
            "进入「应用管理」>「应用列表」",
            "找到「时课」应用",
            "点击「应用权限」",
            "找到「闹钟和提醒」并开启"
        )
        PhoneBrand.VIVO -> listOf(
            "打开手机「设置」",
            "进入「应用与权限」>「应用管理」",
            "找到「时课」应用",
            "点击「权限」",
            "找到「闹钟和提醒」并开启"
        )
        else -> listOf(
            "打开手机「设置」",
            "进入「应用」或「应用管理」",
            "找到「时课」应用",
            "进入「权限」设置",
            "找到「闹钟和提醒」或「精确闹钟」并开启"
        )
    }
    return TutorialData(description, steps)
}
