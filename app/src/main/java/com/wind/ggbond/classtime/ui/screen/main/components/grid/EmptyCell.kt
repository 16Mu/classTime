package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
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
    val today = LocalTimetableNow.current.toLocalDate()
    val isToday = date != null && date == today
    val gestureModifier = if (onEmptyCellLongClick != null) {
        val haptic = LocalHapticFeedback.current
        val coords = remember { FloatArray(2) }
        Modifier
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInRoot()
                coords[0] = bounds.top
                coords[1] = bounds.center.x
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = androidx.compose.material3.ripple(),
                onClick = { onEmptyCellClick(dayOfWeek, section) },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onEmptyCellLongClick(dayOfWeek, section, coords[0], coords[1])
                }
            )
    } else {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = androidx.compose.material3.ripple(),
            onClick = { onEmptyCellClick(dayOfWeek, section) },
            onLongClick = null
        )
    }

    // 空格无子内容，不挂载冗余 clip(RectangleShape) RenderNode，统一透出周课表底色和网格线。
    Box(
        modifier
            .fillMaxSize()
            .then(gestureModifier)
            .semantics {
                contentDescription = "${DateUtils.getDayOfWeekName(dayOfWeek)}，第${section}节，空闲" +
                    if (isToday) "，今天" else ""
            }
    )
}
