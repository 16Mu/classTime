// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.screen.welcome

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import kotlinx.coroutines.launch

/**
 * 全屏沉浸式引导页 - 3页精简设计
 * 在 MainActivity 顶层渲染，Scaffold/底部Tab 之前拦截，防止用户绕过
 *
 * 第1页：欢迎（品牌展示 + 核心标签）
 * 第2页：核心功能（教务导入、课表传输、调课）
 * 第3页：开始使用（操作步骤 + 可完整阅读的免责声明）
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun UnifiedOnboardingScreen(
    onComplete: () -> Unit,
    disclaimerAccepted: Boolean
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val haptic = rememberAppHapticFeedback()

    // 主题色
    val bgColor = MaterialTheme.colorScheme.background
    val primaryColor = MaterialTheme.colorScheme.primary
    val textColor = MaterialTheme.colorScheme.onBackground
    val surfaceColor = MaterialTheme.colorScheme.surfaceVariant

    // 已接受过的用户保留勾选；新用户的勾选只在本地生效，最终确认后才提交。
    var disclaimerChecked by rememberSaveable(disclaimerAccepted) {
        mutableStateOf(disclaimerAccepted)
    }

    // 固定3页
    val pageCount = 3
    val pagerState = rememberPagerState(pageCount = { pageCount })

    // 全屏沉浸式布局
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ==================== 顶部进度条 ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 32.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pageCount) { index ->
                    // 宽度弹性动画
                    val width by animateDpAsState(
                        targetValue = if (index == pagerState.currentPage) 40.dp else 16.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "indicatorWidth"
                    )
                    // 透明度动画（已经过的页面保持高亮）
                    val alpha by animateFloatAsState(
                        targetValue = if (index <= pagerState.currentPage) 1f else 0.3f,
                        animationSpec = tween(300),
                        label = "indicatorAlpha"
                    )
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(width)
                            .clip(RoundedCornerShape(2.dp))
                            .background(primaryColor.copy(alpha = alpha))
                    )
                    if (index < pageCount - 1) {
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }

            // ==================== 页面内容 ====================
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
                userScrollEnabled = true
            ) { page ->
                when (page) {
                    0 -> WelcomePage(primaryColor, textColor, surfaceColor)
                    1 -> HighlightsPage(primaryColor, textColor, surfaceColor)
                    2 -> GetStartedPage(
                        primaryColor = primaryColor,
                        textColor = textColor,
                        surfaceColor = surfaceColor,
                        disclaimerChecked = disclaimerChecked,
                        onDisclaimerCheckedChange = { checked ->
                            haptic.tick()
                            disclaimerChecked = checked
                        },
                        context = context
                    )
                }
            }

            // ==================== 底部按钮 ====================
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isLastPage = pagerState.currentPage == pageCount - 1

                if (isLastPage) {
                    OutlinedButton(
                        onClick = {
                            haptic.tick()
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("上一步", fontSize = 16.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            haptic.tick()
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(pageCount - 1)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text("跳过", fontSize = 16.sp)
                    }
                }

                val canProceed = !isLastPage || disclaimerChecked

                Button(
                    onClick = {
                        coroutineScope.launch {
                            if (!isLastPage) {
                                haptic.tick()
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            } else {
                                haptic.confirm()
                                onComplete()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    enabled = canProceed,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp)
                ) {
                    Text(
                        text = when {
                            !isLastPage -> "继续"
                            disclaimerAccepted -> "进入时课"
                            else -> "同意并开始"
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!isLastPage) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward, null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// 旧的OnboardingPageContent/InfoCard/DisclaimerPageContent/CardInfo已废弃
// 新的页面组件定义在 OnboardingPages.kt 中：WelcomePage/HighlightsPage/GetStartedPage












