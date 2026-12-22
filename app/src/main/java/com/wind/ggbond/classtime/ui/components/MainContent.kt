package com.wind.ggbond.classtime.ui.components

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.wind.ggbond.classtime.InitializationState
import com.wind.ggbond.classtime.ui.navigation.BottomNavItem
import com.wind.ggbond.classtime.ui.navigation.NavGraph
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.welcome.UnifiedOnboardingScreen
import com.wind.ggbond.classtime.ui.theme.BackgroundThemeManager
import com.wind.ggbond.classtime.ui.theme.CourseScheduleTheme
import com.wind.ggbond.classtime.ui.theme.LocalPaletteCourses
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperLibrary
import com.wind.ggbond.classtime.ui.theme.SystemBarAppearance
import com.wind.ggbond.classtime.ui.theme.systemBarDarkBackground
import com.wind.ggbond.classtime.ui.theme.WallpaperLibrary
import com.wind.ggbond.classtime.ui.theme.ThemePreferences
import com.wind.ggbond.classtime.ui.theme.appDarkTheme
import com.wind.ggbond.classtime.ui.theme.WallpaperLayer
import com.wind.ggbond.classtime.ui.theme.glass.GlassAppShell
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferences
import com.wind.ggbond.classtime.ui.theme.glass.GlassPreferencesRepository
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.viewmodel.MainViewModel
import com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel
import java.util.Calendar

@Composable
fun MainContent(
    initState: InitializationState,
    themePreferences: ThemePreferences,
    backgroundThemeManager: BackgroundThemeManager,
    intent: Intent?,
    onRetry: () -> Unit,
    mainViewModel: MainViewModel = hiltViewModel(),
    glassPreferencesRepository: GlassPreferencesRepository? = null,
    initialGlassPreferences: GlassPreferences = GlassPreferences(),
) {
    val darkTheme = appDarkTheme(themePreferences)
    if (initState is InitializationState.Success) {
        SuccessContent(
            backgroundThemeManager = backgroundThemeManager,
            intent = intent,
            mainViewModel = mainViewModel,
            darkTheme = darkTheme,
            glassPreferencesRepository = glassPreferencesRepository,
            initialGlassPreferences = initialGlassPreferences,
        )
    } else {
        SystemBarAppearance(darkTheme)
        CourseScheduleTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                when (initState) {
                    InitializationState.Loading -> LoadingScreen()
                    is InitializationState.Error -> ErrorScreen(initState.message, onRetry)
                    is InitializationState.Success -> Unit
                }
            }
        }
    }
}

@Composable
private fun SuccessContent(
    backgroundThemeManager: BackgroundThemeManager,
    intent: Intent?,
    mainViewModel: MainViewModel,
    darkTheme: Boolean,
    glassPreferencesRepository: GlassPreferencesRepository?,
    initialGlassPreferences: GlassPreferences,
    updateViewModel: UpdateViewModel = hiltViewModel(),
    appearance: com.wind.ggbond.classtime.ui.theme.AppearanceViewModel = hiltViewModel(),
) {
    val uiState by mainViewModel.uiState.collectAsState()
    val library by backgroundThemeManager.wallpapers.collectAsState(initial = WallpaperLibrary())
    val isPreviewing by backgroundThemeManager.isPreviewing.collectAsState()
    val courses by appearance.courses.collectAsState()
    val courseTheme = library.courseTheme(courses.firstOrNull()?.scheduleId ?: 0L)
    val courseColors = remember(courses, courseTheme) {
        com.wind.ggbond.classtime.ui.theme.WallpaperCoursePalette.colors(courses, courseTheme)
    }

    LaunchedEffect(Unit) {
        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val checkPoints = listOf(8, 12, 16, 18)
        val shouldCheck = checkPoints.any { checkHour ->
            hour == checkHour && minute < 30
        }
        if (shouldCheck) {
            updateViewModel.silentCheckUpdate()
        }
    }

    // 处理引导页状态
    when (val state = uiState) {
        is MainViewModel.UiState.OnboardingRequired -> {
            SystemBarAppearance(darkTheme)
            CourseScheduleTheme(darkTheme = darkTheme) {
            UnifiedOnboardingScreen(
                onComplete = {
                    mainViewModel.markOnboardingComplete(true)
                },
                disclaimerAccepted = state.disclaimerAccepted ?: false
            )
            }
            return
        }
        is MainViewModel.UiState.Loading -> {
            // 仍在加载中，显示加载界面或返回
            return
        }
        is MainViewModel.UiState.Error -> {
            // 错误状态，由外层处理
            return
        }
        is MainViewModel.UiState.Success -> {
            // 继续显示主内容
        }
    }

    val navController = rememberNavController()

    // 深链消费：以 Intent 实例为 key（onNewIntent 会产生新实例），
    // 并用 rememberSaveable 标记启动 Intent 已消费，避免 Activity 重建后重复导航。
    val activity = LocalContext.current as? Activity
    val isLaunchIntent = intent != null && intent === activity?.intent
    var launchIntentConsumed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(intent) {
        val currentIntent = intent ?: return@LaunchedEffect
        if (isLaunchIntent) {
            if (launchIntentConsumed) return@LaunchedEffect
            launchIntentConsumed = true
        }
        val openAdjustmentManagement = currentIntent.getBooleanExtra("openAdjustmentManagement", false)
        if (openAdjustmentManagement) {
            navController.navigate(Screen.AdjustmentManagement.route)
        }
        val courseIdFromExtra = currentIntent.getLongExtra("courseId", 0L)
        if (courseIdFromExtra > 0L) {
            navController.navigate(Screen.CourseDetail.createRoute(courseIdFromExtra))
        } else {
            val data = currentIntent.data
            if (data != null && data.scheme == "classtime" && data.host == "course") {
                val courseIdFromUri = data.lastPathSegment?.toLongOrNull() ?: 0L
                if (courseIdFromUri > 0L) {
                    navController.navigate(Screen.CourseDetail.createRoute(courseIdFromUri))
                }
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in BottomNavItem.routes

    val isSchedule = currentRoute == BottomNavItem.Schedule.route || currentRoute == Screen.Main.route
    val visibleWallpaper = library.active?.takeIf { !it.timetableOnly || isSchedule }
    val immersive = visibleWallpaper != null
    val seed = library.active?.seedColor
    val theme = remember(seed, darkTheme) {
        seed?.let { backgroundThemeManager.generateColorScheme(it, darkTheme) }
    }
    CourseScheduleTheme(darkTheme = darkTheme, customDynamicColorScheme = theme) {
        val colors = MaterialTheme.colorScheme
        SystemBarAppearance(systemBarDarkBackground(darkTheme, colors.surface, visibleWallpaper))
        CompositionLocalProvider(
            LocalWallpaperEnabled provides immersive,
            LocalWallpaperLibrary provides library,
            LocalPaletteCourses provides courses,
            com.wind.ggbond.classtime.ui.theme.LocalCourseColors provides courseColors,
            LocalContentColor provides colors.onSurface,
        ) {
            // 始终在最底层铺设不透明主题底色，防止壁纸首帧异步加载或玻璃采样边界露出透明黑
            val rootModifier = Modifier.fillMaxSize().background(colors.background)
            GlassAppShell(
                glassPreferencesRepository = glassPreferencesRepository,
                initialGlassPreferences = initialGlassPreferences,
                showBottomBar = showBottomBar,
                navController = navController,
                currentRoute = currentRoute,
                backgroundContent = {
                    Box(rootModifier) {
                        if (visibleWallpaper != null) {
                            WallpaperLayer(visibleWallpaper, livePreview = isPreviewing)
                        }
                    }
                },
            ) {
                val glassMaterial = LocalGlassMaterial.current
                val isGlassEnabled = glassMaterial != GlassMaterial.NONE
                val effectiveColors = remember(colors, immersive, glassMaterial) {
                    if (immersive || isGlassEnabled) colors.copy(background = Color.Transparent) else colors
                }
                MaterialTheme(colorScheme = effectiveColors) {
                    // 全应用边到边布局：外层不再硬扣 statusBars / navigationBars，由各页 GlassTopAppBar
                    // 统一融合状态栏与顶栏，并由内层页面列表/操作栏各自精准处理 navigationBars insets；
                    // 仅在关闭玻璃并展示传统 BottomNavigationBar 时由外层 Scaffold 预留底栏高度并消费 insets。
                    Scaffold(
                        containerColor = if (isGlassEnabled) Color.Transparent else MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (!isGlassEnabled && showBottomBar) {
                                BottomNavigationBar(navController, currentRoute)
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .consumeWindowInsets(innerPadding),
                        ) {
                            NavGraph(navController)
                        }
                    }
                }
            }
        }
    }
}
