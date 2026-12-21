package com.wind.ggbond.classtime.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial

/** 「我的」与「工具」共用的分组、行间距和主题颜色。 */
@Composable
internal fun PreferenceSectionTitle(text: String, isFirst: Boolean = false) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp,
            top = if (isFirst) 8.dp else 20.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
internal fun PreferenceIcon(icon: ImageVector, containerColor: Color, tint: Color) {
    val isWallpaper = LocalWallpaperEnabled.current
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isDark = LocalAppDarkTheme.current
    val resolvedColor = when {
        containerColor == Color.Transparent -> Color.Transparent
        isGlass -> tint.copy(alpha = if (isDark) 0.14f else 0.12f)
        isWallpaper -> Color.Transparent
        else -> containerColor
    }
    Surface(
        Modifier.size(36.dp),
        shape = RoundedCornerShape(8.dp),
        color = resolvedColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, Modifier.size(18.dp), tint = tint)
        }
    }
}

@Composable
internal fun RowScope.PreferenceItemText(title: String, subtitle: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium, color = titleColor)
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PreferenceNavigationItem(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    onClick: () -> Unit,
    showBadge: Boolean = false,
    detail: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick), color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BadgedBox(badge = {
                if (showBadge) Badge(containerColor = colors.error, modifier = Modifier.size(8.dp))
            }) {
                PreferenceIcon(icon, colors.surfaceVariant, colors.primary)
            }
            Spacer(Modifier.width(12.dp))
            PreferenceItemText(title, subtitle, if (showBadge) colors.primary else colors.onSurface)
            if (detail != null) {
                Text(detail, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp),
                tint = colors.onSurfaceVariant.copy(alpha = 0.55f))
        }
    }
}
