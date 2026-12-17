package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wind.ggbond.classtime.util.DateUtils
import java.time.LocalDate

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EmptyCell(
    dayOfWeek: Int,
    section: Int,
    isSelected: Boolean,
    isCompact: Boolean = false,
    onEmptyCellClick: (Int, Int) -> Unit,
    onEmptyCellLongClick: ((Int, Int, Float, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    date: LocalDate? = null
) {
    val isToday = date != null && date == LocalDate.now()
    val haptic = LocalHapticFeedback.current
    var cellPositionY by remember { mutableStateOf(0f) }
    var cellCenterX by remember { mutableStateOf(0f) }

    // 空格只处理手势和读屏，统一透出周课表底色和网格线。
    Box(modifier.fillMaxSize().clip(RectangleShape)
        .onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInRoot()
            cellPositionY = bounds.top
            cellCenterX = bounds.center.x
        }
        .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = androidx.compose.material3.ripple(),
            onClick = { onEmptyCellClick(dayOfWeek, section) },
            onLongClick = onEmptyCellLongClick?.let { {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                it(dayOfWeek, section, cellPositionY, cellCenterX)
            } }
        )
        .semantics {
            contentDescription = "${DateUtils.getDayOfWeekName(dayOfWeek)}，第${section}节，空闲" +
                if (isToday) "，今天" else ""
        })
}
