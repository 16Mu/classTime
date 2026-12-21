// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.wind.ggbond.classtime.ui.theme.Spacing
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog

/**
 * 全仓通用弹窗封装：
 * 底层直接委托给应用内同 Window 真玻璃 [AppGlassAlertDialog]，
 * 在 API 31+ 下自动享受毛玻璃柔焦、磨砂颗粒与液态 AGSL 折射（精确圆角裁剪，无跨窗黑边/溢边），
 * 保持原有函数签名 100% 向后兼容。
 */
@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    content: @Composable () -> Unit,
    actions: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    AppGlassAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        containerColor = containerColor,
        title = title,
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.md),
            ) {
                content()
            }
        },
        confirmButton = actions ?: {},
        dismissButton = null,
    )
}
