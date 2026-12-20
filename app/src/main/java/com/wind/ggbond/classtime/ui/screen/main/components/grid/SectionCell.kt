package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.ui.theme.LocalScheduleColors
import com.wind.ggbond.classtime.ui.theme.wallpaperAwareBackground

@Composable
fun SectionCellAdaptive(
    section: Int,
    classTime: ClassTime? = null,
    isCompact: Boolean = false,
    compactProgress: Float = 0f,
    modifier: Modifier = Modifier,
    ink: Int? = null,
    hideDates: Boolean = false,
    preformattedTime: String? = null,
) {
    val scheduleColors = LocalScheduleColors.current
    val sectionBackground = scheduleColors.sectionBackground
    val textSecondary = ink?.let { androidx.compose.ui.graphics.Color(it) } ?: scheduleColors.textSecondary
    val gridLine = scheduleColors.gridLine

    val targetBackground = if (isCompact) gridLine else sectionBackground
    val backgroundColor = if (compactProgress == 0f) {
        sectionBackground
    } else if (compactProgress == 1f) {
        targetBackground
    } else {
        lerpColor(sectionBackground, targetBackground, compactProgress)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .wallpaperAwareBackground(backgroundColor.copy(alpha = 0.65f))
            .padding(horizontal = 2.dp, vertical = 2.dp)
    ) {
        Text(
            text = "$section",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = textSecondary,
            fontSize = if (isCompact) 10.sp else 11.sp,
            textAlign = TextAlign.Center
        )

        val timeText = if (!isCompact) {
            preformattedTime ?: classTime?.let { "${it.startTime}\n${it.endTime}" }
        } else null
        if (timeText != null) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall,
                color = textSecondary,
                fontSize = 7.sp,
                textAlign = TextAlign.Center,
                lineHeight = 8.sp,
                modifier = Modifier.padding(top = 1.dp)
            )
        }
    }
}

@Composable
fun SectionCellFixed(section: Int) {
    Box(
        modifier = Modifier
            .size(width = 50.dp, height = 90.dp)
            .wallpaperAwareBackground(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$section",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
