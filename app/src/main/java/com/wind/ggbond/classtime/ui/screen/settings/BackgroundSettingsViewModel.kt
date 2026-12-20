package com.wind.ggbond.classtime.ui.screen.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wind.ggbond.classtime.data.repository.AppearanceRepository
import com.wind.ggbond.classtime.ui.theme.ThemeMode
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import com.wind.ggbond.classtime.ui.theme.BackgroundScheme
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.WallpaperLibrary
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferencesRepository
import com.wind.ggbond.classtime.util.WallpaperImageStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import java.time.LocalTime

@HiltViewModel
class BackgroundSettingsViewModel @Inject constructor(
    private val themes: BackgroundThemeManager,
    private val appearanceRepository: AppearanceRepository,
    private val glassPreferencesRepository: GlassPreferencesRepository,
    @ApplicationContext context: Context,
) : ViewModel() {
    private val images = WallpaperImageStore(context)
    internal val library = themes.wallpapers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WallpaperLibrary())
    val appearance = appearanceRepository.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreferences())
    val glassPreferences = glassPreferencesRepository.livePreferences.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        GlassPreferences(),
    )
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    fun clearError() { _error.value = null }

    private fun change(action: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _error.value = e.message ?: "保存失败，请重试" }
            finally { _busy.value = false }
        }
    }

    fun add(uri: Uri, seedColor: Int, timetableOnly: Boolean) = change {
        val saved = images.save(uri)
        var added = false
        try {
            added = themes.addWallpaper(BackgroundScheme(uri = saved.toString(), seedColor = seedColor,
                name = "壁纸 ${library.value.images.size + 1}", timetableOnly = timetableOnly))
            check(added) { "最多保存 10 张壁纸，请先删除不需要的壁纸" }
        } finally { if (!added) images.delete(saved.toString()) }
    }
    fun select(id: String) = change { themes.selectWallpaper(id) }
    fun setThemeMode(mode: ThemeMode) = change { appearanceRepository.setMode(mode) }
    fun selectManualTheme(dark: Boolean) = change { appearanceRepository.selectManualTheme(dark) }
    fun setDarkPeriod(start: LocalTime, end: LocalTime) = change { appearanceRepository.setDarkPeriod(start, end) }
    fun setEnabled(enabled: Boolean) = change { themes.setWallpaperEnabled(enabled) }
    fun setScope(id: String, timetableOnly: Boolean) = change { themes.updateWallpaper(id) { it.copy(timetableOnly = timetableOnly) } }
    fun previewTransparency(id: String, dark: Boolean, value: Float) = themes.previewTransparency(id, dark, value)
    fun previewBlur(id: String, radius: Int) = themes.previewBlur(id, radius)
    fun savePreview() {
        viewModelScope.launch {
            try { themes.savePreview() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _error.value = e.message ?: "壁纸设置保存失败" }
        }
    }
    fun setColor(id: String, seedColor: Int) = change { themes.updateWallpaper(id) { it.copy(seedColor = seedColor) } }
    fun resetEffects(id: String, dark: Boolean) = change {
        themes.updateWallpaper(id) {
            if (dark) it.copy(blurRadius = 0, darkScrimTransparency = 0.25f)
            else it.copy(blurRadius = 0, lightScrimTransparency = 0.40f)
        }
    }
    fun rename(id: String, name: String) = change { themes.updateWallpaper(id) { it.copy(name = name.trim().ifEmpty { "壁纸" }) } }
    fun delete(scheme: BackgroundScheme) = change {
        themes.removeWallpaper(scheme.id)
        com.wind.ggbond.classtime.ui.theme.WallpaperSurfaceCache.evictUri(scheme.uri)
        images.delete(scheme.uri)
    }

    private fun updateGlass(
        fallbackError: String = "玻璃设置保存失败，请重试",
        action: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: fallbackError
            }
        }
    }

    fun selectGlassMaterial(material: GlassMaterial) = updateGlass {
        glassPreferencesRepository.update { it.copy(material = material) }
    }

    fun previewGlassIntensity(intensity: Float) {
        glassPreferencesRepository.preview(glassPreferences.value.copy(intensity = intensity))
    }

    fun commitGlassPreview() {
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    glassPreferencesRepository.commitPreview()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "玻璃强度保存失败"
            }
        }
    }

    fun setGlassApplyToCourseCards(enabled: Boolean) = updateGlass {
        glassPreferencesRepository.update { it.copy(applyToCourseCards = enabled) }
    }

    fun setGlassApplyToDialogs(enabled: Boolean) = updateGlass {
        glassPreferencesRepository.update { it.copy(applyToDialogs = enabled) }
    }

    fun setGlassReduceOnLowPower(enabled: Boolean) = updateGlass {
        glassPreferencesRepository.update { it.copy(reduceEffectsOnLowPower = enabled) }
    }

    fun resetGlassPreferences() = updateGlass {
        glassPreferencesRepository.reset()
    }
}
