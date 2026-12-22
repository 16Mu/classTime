package com.wind.ggbond.classtime.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.wind.ggbond.classtime.data.local.entity.Course
import com.wind.ggbond.classtime.ui.theme.SeedTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette
import com.wind.ggbond.classtime.ui.theme.WallpaperCourseTheme
import com.wind.ggbond.classtime.ui.theme.contentColorForBackground
import androidx.compose.ui.unit.dp

/** 用实际主题生成器展示两种明暗表面与课程色，选色时不写入保存状态。 */
@Composable
internal fun ThemePalettePreview(seedColor: Int, modifier: Modifier = Modifier) {
    val theme = remember(seedColor) { SeedTheme(seedColor) }
    val courseColors = remember(seedColor) {
        val examples = listOf("数学", "英语").map { Course(courseName = it, dayOfWeek = 1, startSection = 1) }
        WallpaperCoursePalette.colors(examples, WallpaperCourseTheme(seedColor, emptyMap(), true))
    }
    Row(modifier.fillMaxWidth().testTag("theme-palette-preview"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("浅色" to theme.light, "深色" to theme.dark).forEach { (label, colors) ->
            Surface(modifier = Modifier.weight(1f), color = colors.surfaceContainer,
                contentColor = colors.onSurface, shape = RoundedCornerShape(12.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        Surface(color = colors.primary, contentColor = colors.onPrimary, shape = CircleShape) {
                            Icon(Icons.Default.Check, null, Modifier.padding(4.dp).size(16.dp))
                        }
                    }
                    courseColors.forEach { (name, hex) ->
                        val color = Color(0xFF000000 or hex.removePrefix("#").toLong(16))
                        Surface(color = color, contentColor = contentColorForBackground(color),
                            shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(name, Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
