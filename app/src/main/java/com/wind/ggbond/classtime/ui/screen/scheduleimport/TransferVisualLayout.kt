package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 横屏并排放置画面与操作，避免二维码或取景框高于可视区域。 */
@Composable
internal fun TransferVisualLayout(
    modifier: Modifier = Modifier,
    visual: @Composable (Modifier) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            val side = minOf(360.dp, maxHeight - 32.dp, (maxWidth - 56.dp) / 2).coerceAtLeast(1.dp)
            Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically) {
                visual(Modifier.size(side))
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically), content = content)
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) {
                visual(Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f))
                content()
            }
        }
    }
}
