package com.wind.ggbond.classtime.ui.theme.glass

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class GlassFoundationTest {

    // ==================== GlassPreferences.normalized() ====================

    @Test
    fun normalized_clampsOutOfBoundsAndHandlesNonFinite() {
        assertEquals(0.20f, GlassPreferences(intensity = -1.0f).normalized().intensity, 0.0001f)
        assertEquals(0.20f, GlassPreferences(intensity = 0.0f).normalized().intensity, 0.0001f)
        assertEquals(0.20f, GlassPreferences(intensity = 0.19f).normalized().intensity, 0.0001f)
        assertEquals(1.00f, GlassPreferences(intensity = 1.05f).normalized().intensity, 0.0001f)
        assertEquals(1.00f, GlassPreferences(intensity = 99.0f).normalized().intensity, 0.0001f)
        assertEquals(
            GlassPreferences.DEFAULT_INTENSITY,
            GlassPreferences(intensity = Float.NaN).normalized().intensity,
            0.0001f,
        )
        assertEquals(
            GlassPreferences.DEFAULT_INTENSITY,
            GlassPreferences(intensity = Float.POSITIVE_INFINITY).normalized().intensity,
            0.0001f,
        )
    }

    @Test
    fun normalized_quantizesTo002StepsProtecting50EntryLruCache() {
        val observedDistinctValues = mutableSetOf<Int>()
        for (i in 0..1000) {
            val raw = i / 1000f
            val normalized = GlassPreferences(intensity = raw).normalized().intensity
            assertTrue("Expected $normalized in 0.20..1.00", normalized in 0.20f..1.00f)
            val scaled = normalized * 50f
            assertEquals(
                "Expected $normalized to sit on exact 0.02 step",
                scaled.roundToInt().toFloat(),
                scaled,
                0.001f,
            )
            observedDistinctValues += scaled.roundToInt()
        }
        // 0.20..1.00 以 0.02 步进共 41 档（<= 50 档 LRU 缓存上限）
        assertEquals(41, observedDistinctValues.size)

        assertEquals(0.70f, GlassPreferences(intensity = 0.704f).normalized().intensity, 0.0001f)
        assertEquals(0.72f, GlassPreferences(intensity = 0.711f).normalized().intensity, 0.0001f)
        assertEquals(0.22f, GlassPreferences(intensity = 0.215f).normalized().intensity, 0.0001f)
    }

    // ==================== Serialization Round-Trip & Resilience ====================

    @Test
    fun encodeAndDecode_roundTripsAllFieldsWithNormalization() {
        val input = GlassPreferences(
            material = GlassMaterial.LIQUID,
            intensity = 0.833f,
            applyToCourseCards = false,
            applyToDialogs = true,
            reduceEffectsOnLowPower = false,
        )
        val encoded = encodeGlassPreferences(input)
        val decoded = decodeGlassPreferences(encoded)

        assertEquals(GlassMaterial.LIQUID, decoded.material)
        assertEquals(0.84f, decoded.intensity, 0.0001f)
        assertFalse(decoded.applyToCourseCards)
        assertTrue(decoded.applyToDialogs)
        assertFalse(decoded.reduceEffectsOnLowPower)
    }

    @Test
    fun decode_missingFieldsPreservesKotlinDefaults() {
        val partialJson = """{"material":"FROSTED"}"""
        val decoded = decodeGlassPreferences(partialJson)

        assertEquals(GlassMaterial.FROSTED, decoded.material)
        assertEquals(GlassPreferences.DEFAULT_INTENSITY, decoded.intensity, 0.0001f)
        assertTrue(decoded.applyToCourseCards)
        assertTrue(decoded.applyToDialogs)
        assertTrue(decoded.reduceEffectsOnLowPower)
    }

    @Test
    fun decode_unknownEnumNameFallsBackToNoneWhilePreservingValidFields() {
        val futureJson = """{"material":"CRYSTAL_V9","intensity":0.56,"applyToDialogs":false}"""
        val decoded = decodeGlassPreferences(futureJson)

        assertEquals(GlassMaterial.NONE, decoded.material)
        assertEquals(0.56f, decoded.intensity, 0.0001f)
        assertTrue(decoded.applyToCourseCards)
        assertFalse(decoded.applyToDialogs)
        assertTrue(decoded.reduceEffectsOnLowPower)
    }

    @Test
    fun decode_corruptOrBlankJsonSafelyFallsBackToDefaults() {
        val defaults = GlassPreferences()
        assertEquals(defaults, decodeGlassPreferences(null))
        assertEquals(defaults, decodeGlassPreferences(""))
        assertEquals(defaults, decodeGlassPreferences("   "))
        assertEquals(defaults, decodeGlassPreferences("{not valid json"))
        assertEquals(defaults, decodeGlassPreferences("""{"intensity":"bad_number"}"""))
        assertEquals(defaults, decodeGlassPreferences("[]"))
    }

    // ==================== resolveGlassCapability Matrix ====================

    @Test
    fun resolveGlassCapability_sdkBaselineWithoutDowngrade() {
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 26, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 30, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = false),
        )
        assertEquals(
            GlassCapabilityLevel.HARDWARE_BLUR,
            resolveGlassCapability(sdkInt = 31, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.HARDWARE_BLUR,
            resolveGlassCapability(sdkInt = 32, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.FULL_LIQUID_AGSL,
            resolveGlassCapability(sdkInt = 33, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.FULL_LIQUID_AGSL,
            resolveGlassCapability(sdkInt = 36, animatorsEnabled = true, isLowRam = false, reduceOnLowPower = true),
        )
    }

    @Test
    fun resolveGlassCapability_lowPowerAndLowRamDowngradeCleanly() {
        // API 33/36 + reduceOnLowPower=true + animators disabled -> SCRIM_FALLBACK
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 33, animatorsEnabled = false, isLowRam = false, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 36, animatorsEnabled = false, isLowRam = true, reduceOnLowPower = true),
        )
        // API 33/36 + reduceOnLowPower=true + lowRam (animators on) -> HARDWARE_BLUR
        assertEquals(
            GlassCapabilityLevel.HARDWARE_BLUR,
            resolveGlassCapability(sdkInt = 33, animatorsEnabled = true, isLowRam = true, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.HARDWARE_BLUR,
            resolveGlassCapability(sdkInt = 36, animatorsEnabled = true, isLowRam = true, reduceOnLowPower = true),
        )
        // API 31/32 + reduceOnLowPower=true + (lowRam or animators off) -> SCRIM_FALLBACK
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 31, animatorsEnabled = true, isLowRam = true, reduceOnLowPower = true),
        )
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 32, animatorsEnabled = false, isLowRam = false, reduceOnLowPower = true),
        )
        // reduceOnLowPower=false honors hardware capability regardless of lowRam/animators
        assertEquals(
            GlassCapabilityLevel.FULL_LIQUID_AGSL,
            resolveGlassCapability(sdkInt = 33, animatorsEnabled = false, isLowRam = true, reduceOnLowPower = false),
        )
        assertEquals(
            GlassCapabilityLevel.HARDWARE_BLUR,
            resolveGlassCapability(sdkInt = 31, animatorsEnabled = false, isLowRam = true, reduceOnLowPower = false),
        )
        assertEquals(
            GlassCapabilityLevel.SCRIM_FALLBACK,
            resolveGlassCapability(sdkInt = 26, animatorsEnabled = false, isLowRam = true, reduceOnLowPower = false),
        )
    }

    // ==================== GlassTokens Optical Invariants ====================

    @Test
    fun glassTokens_hazeRecipesSatisfyOpticalAndAlphaInvariants() {
        val lightSurface = Color(0xFFFBF8F3)
        // 同时覆盖 MaterialKolor 动态暗色 Tone 6 (#141312) 与默认暖炭主题 (#211B18)
        val darkSurfaces = listOf(Color(0xFF141312), Color(0xFF211B18))
        val intensities = listOf(0.20f, 0.50f, 0.70f, 1.00f)

        for (material in listOf(GlassMaterial.FROSTED, GlassMaterial.MATTE)) {
            for (role in GlassSurfaceRole.entries) {
                for (isDark in listOf(false, true)) {
                    val surfaces = if (isDark) darkSurfaces else listOf(lightSurface)
                    for (surface in surfaces) {
                        for (intensity in intensities) {
                            val noWallpaperRecipe = GlassTokens.hazeRecipe(
                                material = material,
                                role = role,
                                intensity = intensity,
                                isDark = isDark,
                                isWallpaperEnabled = false,
                                surfaceColor = surface,
                            )
                            val wallpaperRecipe = GlassTokens.hazeRecipe(
                                material = material,
                                role = role,
                                intensity = intensity,
                                isDark = isDark,
                                isWallpaperEnabled = true,
                                surfaceColor = surface,
                            )

                            // 深色 + 壁纸模式不得比无壁纸更厚重（防止壁纸 75% 暗遮罩与玻璃层双重压黑）
                            if (isDark) {
                                assertTrue(
                                    "Dark+wallpaper primary tint alpha (${wallpaperRecipe.tints.first().color.alpha}) " +
                                        "must stay lighter than dark-only (${noWallpaperRecipe.tints.first().color.alpha}) for $material/$role",
                                    wallpaperRecipe.tints.first().color.alpha <= noWallpaperRecipe.tints.first().color.alpha,
                                )
                                assertTrue(
                                    "Dark smoky glass base luminance must exceed raw surface luminance to prevent pitch-black bands",
                                    wallpaperRecipe.tints.first().color.copy(alpha = 1f).luminance() > surface.luminance(),
                                )
                            }

                            for (recipe in listOf(noWallpaperRecipe, wallpaperRecipe)) {
                                assertTrue(recipe.blurRadius >= 0.dp)
                                assertTrue(recipe.tints.isNotEmpty())
                                recipe.tints.forEach { tint ->
                                    assertTrue(
                                        "Tint alpha out of bounds: ${tint.color.alpha}",
                                        tint.color.alpha in 0f..1f,
                                    )
                                }
                                assertTrue(
                                    "Fallback tint alpha must be >= 0.80f, got ${recipe.fallbackTint.color.alpha}",
                                    recipe.fallbackTint.color.alpha in 0.80f..1.0f,
                                )
                                assertTrue(recipe.topHighlightColor.alpha in 0f..1f)
                                assertTrue(recipe.bottomShadeColor.alpha in 0f..1f)
                                assertTrue(recipe.outerEdgeColor.alpha in 0f..1f)

                                if (material == GlassMaterial.FROSTED) {
                                    assertEquals(0f, recipe.noiseFactor, 0.0001f)
                                    assertTrue(
                                        "Frosted blur ${recipe.blurRadius} expected in 16..28dp",
                                        recipe.blurRadius in 16.dp..28.dp,
                                    )
                                } else {
                                    assertTrue(
                                        "Matte noise ${recipe.noiseFactor} expected in 0.025..0.042",
                                        recipe.noiseFactor in 0.025f..0.042f,
                                    )
                                    assertTrue(
                                        "Matte blur ${recipe.blurRadius} expected in 28..40dp",
                                        recipe.blurRadius in 28.dp..40.dp,
                                    )
                                    assertTrue(recipe.tints.any { it.blendMode == BlendMode.Luminosity })
                                    assertTrue(recipe.tints.any { it.blendMode == BlendMode.Color })
                                    if (isDark) {
                                        assertTrue(
                                            "Dark matte must include soft Plus lift channel to avoid dead matte black",
                                            recipe.tints.any { it.blendMode == BlendMode.Plus },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun glassTokens_liquidRecipesSatisfyOpticalAndDarkContrastInvariants() {
        val lightSurface = Color(0xFFFBF8F3)
        val darkSurfaces = listOf(Color(0xFF141312), Color(0xFF211B18))
        val intensities = listOf(0.20f, 0.70f, 1.00f)

        for (role in GlassSurfaceRole.entries) {
            for (isDark in listOf(false, true)) {
                val surfaces = if (isDark) darkSurfaces else listOf(lightSurface)
                for (surface in surfaces) {
                    for (intensity in intensities) {
                        val noWallpaperRecipe = GlassTokens.liquidRecipe(
                            role = role,
                            intensity = intensity,
                            isDark = isDark,
                            isWallpaperEnabled = false,
                            surfaceColor = surface,
                        )
                        val wallpaperRecipe = GlassTokens.liquidRecipe(
                            role = role,
                            intensity = intensity,
                            isDark = isDark,
                            isWallpaperEnabled = true,
                            surfaceColor = surface,
                        )

                        if (isDark) {
                            assertTrue(
                                "Dark+wallpaper liquid tint alpha (${wallpaperRecipe.surfaceTintColor.alpha}) " +
                                    "must stay lighter than dark-only (${noWallpaperRecipe.surfaceTintColor.alpha}) for $role",
                                wallpaperRecipe.surfaceTintColor.alpha <= noWallpaperRecipe.surfaceTintColor.alpha,
                            )
                        }

                        for (recipe in listOf(noWallpaperRecipe, wallpaperRecipe)) {
                            val expectedBlurRange = if (role == GlassSurfaceRole.DIALOG_PANEL) {
                                8.dp..14.dp
                            } else {
                                5.dp..8.dp
                            }
                            assertTrue(
                                "Liquid blur ${recipe.blurRadius} expected in $expectedBlurRange for $role",
                                recipe.blurRadius in expectedBlurRange,
                            )
                            assertTrue(recipe.vibrancySaturation >= 1.20f)
                            assertTrue(recipe.surfaceTintColor.alpha in 0f..1f)
                            assertTrue(recipe.refractionHeight > 0.dp)
                            assertTrue(recipe.refractionAmount > 0.dp)
                            assertTrue(recipe.highlightAlpha in 0f..1f)
                            assertEquals(45f, recipe.highlightAngleDegrees, 0.01f)
                            assertEquals(0.7.dp, recipe.outerContrastWidth)
                            assertTrue(recipe.shadowAlpha in 0f..1f)
                            assertTrue(
                                "Liquid fallback scrim must be >= 0.80f, got ${recipe.fallbackScrimColor.alpha}",
                                recipe.fallbackScrimColor.alpha in 0.80f..1.0f,
                            )

                            if (isDark) {
                                // 深色液态玻璃绝不使用负 brightnessOffset，杜绝在已暗化壁纸上发生纯黑截断
                                assertTrue(
                                    "Dark liquid brightness must be non-negative to avoid black crush, got ${recipe.brightnessOffset}",
                                    recipe.brightnessOffset in 0f..0.08f,
                                )
                                assertTrue(
                                    "Dark liquid contrast must stay >= 1.0f, got ${recipe.contrast}",
                                    recipe.contrast >= 1.0f,
                                )
                                val tintLum = recipe.surfaceTintColor.copy(alpha = 1f).luminance()
                                assertTrue(
                                    "Dark smoky liquid surface tint luminance ($tintLum) should lift above raw surface (${surface.luminance()}) yet stay dark (< 0.22f)",
                                    tintLum > surface.luminance() && tintLum < 0.22f,
                                )
                            } else {
                                assertTrue(
                                    "Light liquid surface tint should stay bright for dark text readability",
                                    recipe.surfaceTintColor.copy(alpha = 1f).luminance() > 0.75f,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun glassTokens_scrimFallbackMaintainsHighReadabilityAndThemeContrast() {
        val lightSurface = Color(0xFFFBF8F3)
        val darkSurfaces = listOf(Color(0xFF141312), Color(0xFF211B18))

        for (material in listOf(GlassMaterial.FROSTED, GlassMaterial.MATTE, GlassMaterial.LIQUID)) {
            for (role in GlassSurfaceRole.entries) {
                for (wallpaper in listOf(false, true)) {
                    for (darkSurface in darkSurfaces) {
                        val lightFallback = GlassTokens.scrimFallbackRecipe(
                            material = material,
                            role = role,
                            intensity = 0.70f,
                            isDark = false,
                            isWallpaperEnabled = wallpaper,
                            surfaceColor = lightSurface,
                        )
                        val darkFallback = GlassTokens.scrimFallbackRecipe(
                            material = material,
                            role = role,
                            intensity = 0.70f,
                            isDark = true,
                            isWallpaperEnabled = wallpaper,
                            surfaceColor = darkSurface,
                        )

                        assertTrue(lightFallback.containerColor.alpha in 0.84f..0.92f)
                        assertTrue(darkFallback.containerColor.alpha in 0.84f..0.92f)
                        assertTrue(
                            "Dark scrim fallback must elevate above raw dark surface rather than darkening further",
                            darkFallback.containerColor.copy(alpha = 1f).luminance() > darkSurface.luminance(),
                        )
                        assertTrue(
                            "Light scrim luminance must exceed dark scrim luminance",
                            lightFallback.containerColor.copy(alpha = 1f).luminance() >
                                darkFallback.containerColor.copy(alpha = 1f).luminance(),
                        )
                        assertTrue(
                            "Contrast gap between light and dark scrims must be substantial",
                            abs(
                                lightFallback.containerColor.copy(alpha = 1f).luminance() -
                                    darkFallback.containerColor.copy(alpha = 1f).luminance(),
                            ) > 0.50f,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun matteNoiseCache_generatesDeterministicNonEmptyTile() {
        val first = MatteNoiseCache.generateNoisePixels()
        val second = MatteNoiseCache.generateNoisePixels()
        assertEquals(MatteNoiseCache.TILE_SIZE * MatteNoiseCache.TILE_SIZE, first.size)
        assertTrue(first.contentEquals(second))
        assertTrue("Noise tile must contain non-zero speckles", first.any { it != 0 })
    }

    // ==================== GlassPreferencesRepository Live Preview & Persistence ====================

    @Test
    fun repository_livePreviewDoesNotWriteDiskUntilCommittedAndResetClears() = runTest {
        val fakeStore = InMemoryPreferencesDataStore()
        val repo = GlassPreferencesRepository(fakeStore)

        assertEquals(GlassPreferences(), repo.preferences.first())
        assertEquals(GlassPreferences(), repo.livePreferences.first())

        // 实时预览仅更新内存态，不写 DataStore
        repo.preview(GlassPreferences(material = GlassMaterial.MATTE, intensity = 0.813f))
        assertEquals(0, fakeStore.writeCount)
        assertEquals(GlassPreferences(), repo.preferences.first())
        val previewed = repo.livePreferences.first()
        assertEquals(GlassMaterial.MATTE, previewed.material)
        assertEquals(0.82f, previewed.intensity, 0.0001f)

        // clearPreview 恢复持久化值
        repo.clearPreview()
        assertEquals(GlassPreferences(), repo.livePreferences.first())

        // 再次预览并 commitPreview -> 写入一次 DataStore 并同步持久化流
        repo.preview(GlassPreferences(material = GlassMaterial.LIQUID, intensity = 0.64f))
        repo.commitPreview()
        assertEquals(1, fakeStore.writeCount)
        assertEquals(GlassMaterial.LIQUID, repo.preferences.first().material)
        assertEquals(0.64f, repo.preferences.first().intensity, 0.0001f)

        // update 原子更新
        repo.update { it.copy(applyToDialogs = false) }
        assertFalse(repo.preferences.first().applyToDialogs)
        assertEquals(GlassMaterial.LIQUID, repo.preferences.first().material)

        // reset 恢复默认值
        repo.reset()
        assertEquals(GlassPreferences(), repo.preferences.first())
        assertEquals(GlassPreferences(), repo.livePreferences.first())
    }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        var writeCount: Int = 0
            private set

        override val data: Flow<Preferences> = state

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            writeCount += 1
            state.value = updated
            return updated
        }
    }
}
