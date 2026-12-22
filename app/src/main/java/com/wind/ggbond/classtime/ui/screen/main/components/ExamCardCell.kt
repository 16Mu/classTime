package com.wind.ggbond.classtime.ui.screen.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.data.local.entity.Exam
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.GlassCardSpec
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.lightweightGlassCard

@Composable
fun ExamCardCell(
    exam: Exam,
    onExamClick: (Exam) -> Unit,
    modifier: Modifier = Modifier
) {
    val glassMaterial = LocalGlassMaterial.current
    val effectiveCardMaterial: GlassMaterial
    val glassIntensity: Float
    if (glassMaterial == GlassMaterial.NONE) {
        effectiveCardMaterial = GlassMaterial.NONE
        glassIntensity = GlassPreferences.DEFAULT_INTENSITY
    } else {
        val liveParams = LocalGlassLiveParams.current
        val applyToCourseCards by remember(liveParams) {
            derivedStateOf { liveParams.value.applyToCourseCards }
        }
        if (applyToCourseCards) {
            effectiveCardMaterial = glassMaterial
            glassIntensity = liveParams.value.intensity
        } else {
            effectiveCardMaterial = GlassMaterial.NONE
            glassIntensity = GlassPreferences.DEFAULT_INTENSITY
        }
    }

    val cardSurfaceModifier = if (effectiveCardMaterial == GlassMaterial.NONE) {
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
    } else {
        val glassSpec = GlassCardSpec(
            material = effectiveCardMaterial,
            intensity = glassIntensity,
            baseColor = MaterialTheme.colorScheme.errorContainer,
            cornerRadius = 8.dp,
            isDark = LocalAppDarkTheme.current,
            isWallpaperEnabled = LocalWallpaperEnabled.current,
            outlineStyle = 1,
            outlineColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            borderWidth = 1.dp,
        )
        Modifier
            .lightweightGlassCard(glassSpec)
            .drawWithCache {
                val radiusPx = 8.dp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height,
                            cornerRadius = CornerRadius(radiusPx, radiusPx),
                        )
                    )
                }
                onDrawWithContent {
                    clipPath(path) {
                        this@onDrawWithContent.drawContent()
                    }
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .then(cardSurfaceModifier)
            .clickable { onExamClick(exam) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = exam.courseName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = "考试",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (exam.examType.isNotEmpty()) {
                Text(
                    text = "\uD83D\uDCDD ${exam.examType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Medium
                )
            }

            if (exam.location.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "\uD83D\uDCCD ${exam.location}",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (exam.examTime.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "\u23F0 ${exam.examTime}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (exam.seat.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "\uD83D\uDCBA ${exam.seat}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
