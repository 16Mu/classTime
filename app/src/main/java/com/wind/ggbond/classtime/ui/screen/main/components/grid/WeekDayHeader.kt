package com.wind.ggbond.classtime.ui.screen.main.components.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wind.ggbond.classtime.ui.screen.main.components.LocalTimetableNow
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalScheduleColors
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.wallpaperAwareBackground
import com.wind.ggbond.classtime.util.DateUtils
import java.time.LocalDate

@Composable
fun WeekDayHeaderAdaptive(
    dayOfWeek: Int,
    date: LocalDate? = null,
    isCompact: Boolean = false,
    compactProgress: Float = 0f,
    modifier: Modifier = Modifier,
    ink: Int? = null,
    hideDates: Boolean = false,
    today: LocalDate = LocalTimetableNow.current.toLocalDate(),
) {
    val isToday = date != null && date == today
    val isDark = LocalAppDarkTheme.current
    val isWallpaper = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val useTodayCapsule = isToday && (isWallpaper || isGlass)

    val scheduleColors = LocalScheduleColors.current
    val sectionBackground = scheduleColors.sectionBackground
    val textPrimary = ink?.let { androidx.compose.ui.graphics.Color(it) } ?: scheduleColors.textPrimary
    val todayHighlight = scheduleColors.todayHighlight

    val showFull = compactProgress < 0.999f
    val showCompact = compactProgress > 0.001f
    val isCrossFading = showFull && showCompact
    val todayPillShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .wallpaperAwareBackground(
                if (isToday && !useTodayCapsule) todayHighlight.copy(alpha = 0.5f)
                else sectionBackground,
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = if (useTodayCapsule) {
                val primary = MaterialTheme.colorScheme.primary
                Modifier
                    .padding(horizontal = if (showFull) 3.dp else 1.dp, vertical = 4.dp)
                    .fillMaxSize()
                    .clip(todayPillShape)
                    .background(primary.copy(alpha = if (isDark) 0.24f else 0.16f))
                    .border(0.75.dp, primary.copy(alpha = 0.35f), todayPillShape)
            } else {
                Modifier.fillMaxSize()
            },
            contentAlignment = Alignment.Center,
        ) {
            if (showFull) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = if (isCrossFading) Modifier.alpha(1f - compactProgress) else Modifier
                ) {
                    Text(
                        text = DateUtils.getDayOfWeekShortName(dayOfWeek),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isToday) MaterialTheme.colorScheme.primary else textPrimary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center
                    )

                    if (date != null && !hideDates) {
                        Text(
                            text = "${date.monthValue}/${date.dayOfMonth.toString().padStart(2, '0')}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) MaterialTheme.colorScheme.primary
                                else textPrimary.copy(alpha = 0.7f),
                            fontSize = 9.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }

            if (showCompact) {
                Text(
                    text = DateUtils.getDayOfWeekShortName(dayOfWeek).take(1),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Light,
                    color = if (isToday) MaterialTheme.colorScheme.primary
                        else textPrimary.copy(alpha = 0.5f),
                    fontSize = 7.sp,
                    textAlign = TextAlign.Center,
                    modifier = if (isCrossFading) Modifier.alpha(compactProgress) else Modifier
                )
            }
        }
    }
}

@Composable
fun WeekDayHeaderFixed(dayOfWeek: Int) {
    val isToday = LocalTimetableNow.current.toLocalDate().dayOfWeek.value == dayOfWeek
    val isDark = LocalAppDarkTheme.current
    val isWallpaper = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val useTodayCapsule = isToday && (isWallpaper || isGlass)
    val todayPillShape = RoundedCornerShape(12.dp)

    Box(
        modifier = Modifier
            .size(width = 110.dp, height = 50.dp)
            .wallpaperAwareBackground(
                if (isToday && !useTodayCapsule) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = if (useTodayCapsule) {
                val primary = MaterialTheme.colorScheme.primary
                Modifier
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .fillMaxSize()
                    .clip(todayPillShape)
                    .background(primary.copy(alpha = if (isDark) 0.24f else 0.16f))
                    .border(0.75.dp, primary.copy(alpha = 0.35f), todayPillShape)
            } else {
                Modifier.fillMaxSize()
            },
            contentAlignment = Alignment.Center,
        ) {
            val todayPrimaryColor = if (useTodayCapsule) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = DateUtils.getDayOfWeekShortName(dayOfWeek),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) todayPrimaryColor
                        else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = DateUtils.getDayOfWeekName(dayOfWeek),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = if (isToday) todayPrimaryColor.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
