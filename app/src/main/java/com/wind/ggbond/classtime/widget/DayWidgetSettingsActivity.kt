package com.wind.ggbond.classtime.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import com.wind.ggbond.classtime.widget.preferences.WidgetPreferencesManager
import com.wind.ggbond.classtime.data.repository.AppearanceRepository
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.appDarkTheme
import com.wind.ggbond.classtime.ui.theme.SystemBarAppearance
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DayWidgetSettingsActivity : ComponentActivity() {
    @Inject lateinit var appearance: AppearanceRepository
    @Inject lateinit var themes: BackgroundThemeManager
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val legacy = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className?.endsWith("TomorrowCourseWidgetReceiver") == true
        lifecycleScope.launch {
            val initial = WidgetPreferencesManager.showTomorrow(this@DayWidgetSettingsActivity, id, legacy)
            val initialAppearance = appearance.preferences.first()
            val initialWallpapers = themes.wallpapers.first()
            setContent {
                val preferences by appearance.preferences.collectAsStateWithLifecycle(initialAppearance)
                val wallpapers by themes.wallpapers.collectAsStateWithLifecycle(initialWallpapers)
                val dark = appDarkTheme(preferences)
                val colors = remember(wallpapers.active?.seedColor, dark) {
                    wallpapers.active?.let { themes.generateColorScheme(it.seedColor, dark) }
                }
                SystemBarAppearance(dark)
                CourseScheduleTheme(darkTheme = dark, customDynamicColorScheme = colors) {
                    var enabled by remember { mutableStateOf(initial) }
                    var saving by remember { mutableStateOf(false) }
                    var error by remember { mutableStateOf<String?>(null) }
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Text("日课表", style = MaterialTheme.typography.headlineSmall)
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("课后显示明日", Modifier.weight(1f))
                                Switch(enabled, { enabled = it }, enabled = !saving)
                            }
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { finish() }) { Text("取消") }
                                Button(enabled = !saving, onClick = {
                                    saving = true
                                    lifecycleScope.launch {
                                        try {
                                            WidgetPreferencesManager.setShowTomorrow(this@DayWidgetSettingsActivity, id, enabled)
                                            TodayCourseWidget().update(this@DayWidgetSettingsActivity, GlanceAppWidgetManager(this@DayWidgetSettingsActivity).getGlanceIdBy(id))
                                            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                                            finish()
                                        } catch (e: CancellationException) { throw e }
                                        catch (e: Exception) { error = e.message ?: "保存失败"; saving = false }
                                    }
                                }) { Text("保存") }
                            }
                        }
                    }
                }
            }
        }
    }
}
