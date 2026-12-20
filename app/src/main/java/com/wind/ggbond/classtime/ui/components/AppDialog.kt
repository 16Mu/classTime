// [Monet] 已排查：该文件不涉及课程颜色渲染，无需适配
package com.wind.ggbond.classtime.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.Spacing
import com.wind.ggbond.classtime.ui.theme.glass.ApplyGlassWindowBlur
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTokens
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassLiveParams
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.drawGlassDirectionalRim
import com.wind.ggbond.classtime.ui.theme.glass.glassDialogContainerColor
import com.wind.ggbond.classtime.ui.theme.glass.rememberCrossWindowBlurSupported

@Composable
fun AppDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    content: @Composable () -> Unit,
    actions: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val glassMaterial = LocalGlassMaterial.current
    val applyGlass: Boolean
    val glassIntensity: Float
    if (glassMaterial == GlassMaterial.NONE) {
        applyGlass = false
        glassIntensity = GlassPreferences.DEFAULT_INTENSITY
    } else {
        val liveParams = LocalGlassLiveParams.current
        val applyToDialogs by remember(liveParams) {
            derivedStateOf { liveParams.value.applyToDialogs }
        }
        applyGlass = applyToDialogs
        glassIntensity = if (applyToDialogs) liveParams.value.intensity else GlassPreferences.DEFAULT_INTENSITY
    }

    val dialogShape = MaterialTheme.shapes.large
    val effectiveContainerColor: Color
    val dialogBlurRadius: Dp
    val dialogModifier: Modifier
    if (applyGlass) {
        val isDark = LocalAppDarkTheme.current
        val isWallpaperEnabled = LocalWallpaperEnabled.current
        val surfaceColor = MaterialTheme.colorScheme.surface
        val crossWindowBlurSupported = rememberCrossWindowBlurSupported()
        effectiveContainerColor = glassDialogContainerColor(
            defaultColor = containerColor,
            applyToDialogs = true,
            material = glassMaterial,
            isDark = isDark,
            crossWindowBlurSupported = crossWindowBlurSupported,
        )
        val rimTopColor: Color
        val rimBottomColor: Color
        val rimWidth: Dp
        val outerEdgeColor: Color
        val outerEdgeWidth: Dp
        when (glassMaterial) {
            GlassMaterial.FROSTED,
            GlassMaterial.MATTE -> {
                val recipe = GlassTokens.hazeRecipe(
                    material = glassMaterial,
                    role = GlassSurfaceRole.DIALOG_PANEL,
                    intensity = glassIntensity,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                    surfaceColor = surfaceColor,
                )
                dialogBlurRadius = recipe.blurRadius
                rimTopColor = recipe.topHighlightColor
                rimBottomColor = recipe.bottomShadeColor
                rimWidth = recipe.borderWidth
                outerEdgeColor = recipe.outerEdgeColor
                outerEdgeWidth = recipe.outerEdgeWidth
            }
            GlassMaterial.LIQUID -> {
                val recipe = GlassTokens.liquidRecipe(
                    role = GlassSurfaceRole.DIALOG_PANEL,
                    intensity = glassIntensity,
                    isDark = isDark,
                    isWallpaperEnabled = isWallpaperEnabled,
                    surfaceColor = surfaceColor,
                )
                dialogBlurRadius = recipe.blurRadius
                rimTopColor = Color.White.copy(alpha = recipe.highlightAlpha)
                rimBottomColor = Color.White.copy(alpha = if (isDark) 0.16f else 0.28f)
                rimWidth = 0.95.dp
                outerEdgeColor = recipe.outerContrastColor
                outerEdgeWidth = recipe.outerContrastWidth
            }
            GlassMaterial.NONE -> {
                dialogBlurRadius = 0.dp
                rimTopColor = Color.Transparent
                rimBottomColor = Color.Transparent
                rimWidth = 0.dp
                outerEdgeColor = Color.Transparent
                outerEdgeWidth = 0.dp
            }
        }
        dialogModifier = modifier.drawWithContent {
            drawContent()
            drawGlassDirectionalRim(
                shape = dialogShape,
                topHighlightColor = rimTopColor,
                bottomShadeColor = rimBottomColor,
                borderWidth = rimWidth,
                outerEdgeColor = outerEdgeColor,
                outerEdgeWidth = outerEdgeWidth,
            )
        }
    } else {
        effectiveContainerColor = containerColor
        dialogBlurRadius = 0.dp
        dialogModifier = modifier
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = dialogModifier,
        shape = dialogShape,
        containerColor = effectiveContainerColor,
        tonalElevation = 0.dp,
        title = title,
        text = {
            if (applyGlass) {
                ApplyGlassWindowBlur(
                    enabled = true,
                    blurRadiusDp = dialogBlurRadius,
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = Spacing.md)
            ) {
                content()
            }
        },
        confirmButton = actions ?: {},
        dismissButton = null
    )
}
