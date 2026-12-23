package com.wind.ggbond.classtime.ui.screen.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.ui.screen.main.components.*
import com.wind.ggbond.classtime.ui.screen.settings.SettingsViewModel
import com.wind.ggbond.classtime.ui.screen.settings.CourseCardStyleViewModel
import com.wind.ggbond.classtime.ui.viewmodel.UpdateViewModel
import com.wind.ggbond.classtime.ui.components.UpdateDialog
import com.wind.ggbond.classtime.ui.components.AnnouncementDialog
import com.wind.ggbond.classtime.ui.components.CourseDetailBottomSheet
import com.wind.ggbond.classtime.ui.components.ScheduleQuickEditDialog
import com.wind.ggbond.classtime.ui.components.rememberAppHapticFeedback
import com.wind.ggbond.classtime.util.AnnouncementInfo
import com.wind.ggbond.classtime.util.AppLogger
import com.wind.ggbond.classtime.ui.theme.timetableCourseColors
import com.wind.ggbond.classtime.ui.theme.glass.LocalBottomBarClearance
import kotlinx.coroutines.launch
import android.content.Intent
import android.net.Uri

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MainScreen(
    navController: NavController,
    viewModel: MainViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
    cardStyleViewModel: CourseCardStyleViewModel = hiltViewModel(),
    updateViewModel: UpdateViewModel = hiltViewModel(),
    forceRefresh: Boolean = false
) {
    val currentSchedule by viewModel.currentSchedule.collectAsState()
    val now by rememberTimetableNow()
    val actualWeekNumber = currentSchedule?.let { com.wind.ggbond.classtime.domain.usecase.timetableWeek(it.startDate, now.toLocalDate()) } ?: 1
    val viewMode by viewModel.viewMode.collectAsState()
    val classTimes by viewModel.classTimes.collectAsState()
    val displayMode by viewModel.displayMode.collectAsState()
    val compactModeEnabled by settingsViewModel.compactModeEnabled.collectAsState()
    val showWeekendEnabled by settingsViewModel.showWeekendEnabled.collectAsState()
    val cardStyles by cardStyleViewModel.styles.collectAsState()
    val clipboard by viewModel.clipboard.collectAsState()

    val isWallpaperEnabled = com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled.current
    val bottomClearance = LocalBottomBarClearance.current

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val haptic = rememberAppHapticFeedback()

    LaunchedEffect(Unit) {
        settingsViewModel.messageEvent.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    val savedMessage = navController.currentBackStackEntry?.savedStateHandle
    LaunchedEffect(savedMessage) {
        savedMessage?.getStateFlow<String?>("course_saved", null)?.collect { message ->
            if (message != null) {
                savedMessage["course_saved"] = null
                viewModel.clearCache()
                snackbarHostState.showSnackbar(message)
            }
        }
    }
    var selectedCourseId by remember { mutableLongStateOf(0L).also { it.value = 0; } }
    var showWeekPicker by remember { mutableStateOf(false) }
    var showScheduleQuickEdit by remember { mutableStateOf(false) }
    var adjustmentCourseId by remember { mutableLongStateOf(0L).also { it.value = 0; } }
    var currentAnnouncementIndex by remember { mutableIntStateOf(0) }

    val totalWeeks = currentSchedule?.totalWeeks ?: 20
    val allCourses by viewModel.courses.collectAsState()
    val adjustments by viewModel.adjustments.collectAsState()
    val scheduleId = currentSchedule?.id ?: 0L
    val effectiveCourseColors = timetableCourseColors(viewMode == 0, allCourses, scheduleId)
    val isDataReady = currentSchedule != null

    val initialPage = remember(currentSchedule?.id, totalWeeks) {
        val seedWeek = viewModel.currentWeekNumber.value.takeIf { it > 0 } ?: actualWeekNumber
        (seedWeek - 1).coerceIn(0, (totalWeeks - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { totalWeeks }
    )
    val coroutineScope = rememberCoroutineScope()
    var positionedSchedule by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(currentSchedule?.id, currentSchedule?.startDate, totalWeeks) {
        currentSchedule?.let { schedule ->
            val identity = "${schedule.id}:${schedule.startDate}:$totalWeeks"
            if (positionedSchedule != identity) {
                pagerState.scrollToPage((actualWeekNumber - 1).coerceIn(0, totalWeeks - 1))
                positionedSchedule = identity
            }
        }
    }
    LaunchedEffect(pagerState, currentSchedule?.id) {
        snapshotFlow { pagerState.settledPage }.collect { viewModel.changeWeek(it + 1) }
    }
    LaunchedEffect(forceRefresh) { if (forceRefresh) viewModel.clearCache() }
    LaunchedEffect(Unit) {
        updateViewModel.autoCheckIfNeeded(); updateViewModel.fetchAnnouncements()
    }

    CompositionLocalProvider(LocalTimetableNow provides now) {
    Box(modifier = Modifier.fillMaxSize()) {
        ActionPanelProvider(currentSchedule = currentSchedule, currentWeekNumber = actualWeekNumber,
            pagerState = pagerState, viewMode = viewMode, compactModeEnabled = compactModeEnabled,
            showWeekendEnabled = showWeekendEnabled,
            settingsViewModel = settingsViewModel, navController = navController,
            onScheduleQuickEditRequest = { showScheduleQuickEdit = true },
            onWeekPickerRequest = { showWeekPicker = true },
            onViewModeSelected = viewModel::switchViewMode,
            todayWeek = actualWeekNumber, todayDay = now.dayOfWeek.value,
            isWallpaperEnabled = isWallpaperEnabled, modifier = Modifier.matchParentSize()) { paddingValues ->
            if (currentSchedule == null) EmptyScheduleGuide(navController = navController, modifier = Modifier.padding(paddingValues))
            else WeekViewContainer(pagerState = pagerState, currentSchedule = currentSchedule,
                currentWeekNumber = actualWeekNumber, actualWeekNumber = actualWeekNumber,
                viewMode = viewMode, classTimes = classTimes, compactModeEnabled = compactModeEnabled,
                showWeekendEnabled = showWeekendEnabled,
                allCourses = allCourses, adjustments = adjustments, clipboard = clipboard,
                viewModel = viewModel, navController = navController, snackbarHostState = snackbarHostState,
                coroutineScope = coroutineScope, isDataReady = isDataReady,
                onCourseSelected = { selectedCourseId = it }, onAdjustmentRequest = { adjustmentCourseId = it },
                onScheduleQuickEditRequest = { showScheduleQuickEdit = true },
                isWallpaperEnabled = isWallpaperEnabled, courseColorMap = effectiveCourseColors,
                displayMode = displayMode,
                cardStyles = cardStyles,
                modifier = Modifier.padding(paddingValues))
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomClearance)
        )
    }
    }

    if (showWeekPicker) WeekPickerDialog(currentWeek = pagerState.currentPage + 1, totalWeeks = totalWeeks,
        actualCurrentWeek = actualWeekNumber, onWeekSelected = { week ->
            haptic.tick()
            coroutineScope.launch { pagerState.animateScrollToPage((week - 1).coerceIn(0, (totalWeeks - 1).coerceAtLeast(0))) }; showWeekPicker = false
        }, onDismiss = { showWeekPicker = false },
        onEditSchedule = { showWeekPicker = false; showScheduleQuickEdit = true })

    selectedCourseId.takeIf { it > 0 }?.let { courseId ->
        CourseDetailBottomSheet(courseId = courseId, onDismiss = { selectedCourseId = 0L },
            onDelete = { _ -> selectedCourseId = 0L },
            onRequestAdjustment = { id -> selectedCourseId = 0L; adjustmentCourseId = id })
    }

    adjustmentCourseId.takeIf { it > 0 }?.let { courseId ->
        val adjustmentViewModel: com.wind.ggbond.classtime.ui.screen.course.CourseAdjustmentViewModel = hiltViewModel()
        val viewingWeekNumber = if (viewMode == 2) actualWeekNumber else pagerState.currentPage + 1
        LaunchedEffect(courseId, viewingWeekNumber) {
            val displayed = adjustments.firstOrNull { it.originalCourseId == courseId && it.newWeekNumber == viewingWeekNumber }
            adjustmentViewModel.loadCourse(courseId, viewingWeekNumber, totalWeeks, displayed)
        }
        val course by adjustmentViewModel.course.collectAsState()
        val adjustmentSaveState by adjustmentViewModel.saveState.collectAsState()
        LaunchedEffect(adjustmentSaveState) {
            when (val state = adjustmentSaveState) {
                is com.wind.ggbond.classtime.ui.screen.course.CourseAdjustmentViewModel.SaveState.Success -> {
                    haptic.confirm()
                    adjustmentCourseId = 0L; adjustmentViewModel.resetSaveState(); viewModel.clearCache(); snackbarHostState.showSnackbar(state.message)
                }
                is com.wind.ggbond.classtime.ui.screen.course.CourseAdjustmentViewModel.SaveState.Error -> {
                    haptic.reject()
                    snackbarHostState.showSnackbar(state.message); adjustmentViewModel.resetSaveState()
                }
                else -> {}
            }
        }
        course?.let { c ->
            com.wind.ggbond.classtime.ui.screen.course.components.CourseAdjustmentDialog(course = c,
                currentWeekNumber = adjustmentViewModel.originalWeekNumber.collectAsState().value,
                totalWeeks = currentSchedule?.totalWeeks ?: 20,
                newWeekNumber = adjustmentViewModel.newWeekNumber.collectAsState().value,
                newDayOfWeek = adjustmentViewModel.newDayOfWeek.collectAsState().value,
                newStartSection = adjustmentViewModel.newStartSection.collectAsState().value,
                newSectionCount = adjustmentViewModel.newSectionCount.collectAsState().value,
                newClassroom = adjustmentViewModel.newClassroom.collectAsState().value,
                reason = adjustmentViewModel.reason.collectAsState().value,
                hasConflict = adjustmentViewModel.hasConflict.collectAsState().value,
                conflictMessage = adjustmentViewModel.conflictMessage.collectAsState().value,
                isSaving = adjustmentSaveState is com.wind.ggbond.classtime.ui.screen.course.CourseAdjustmentViewModel.SaveState.Saving,
                onNewWeekNumberChange = { adjustmentViewModel.setNewWeekNumber(it) },
                onNewDayOfWeekChange = { adjustmentViewModel.setNewDayOfWeek(it) },
                onNewStartSectionChange = { adjustmentViewModel.setNewStartSection(it) },
                onNewSectionCountChange = { adjustmentViewModel.setNewSectionCount(it) },
                onNewClassroomChange = { adjustmentViewModel.setNewClassroom(it) },
                onReasonChange = { adjustmentViewModel.setReason(it) },
                onConfirm = { adjustmentViewModel.saveAdjustment() },
                onDismiss = { adjustmentCourseId = 0L })
        }
    }

    currentSchedule?.takeIf { showScheduleQuickEdit }?.let { scheduleVal ->
        ScheduleQuickEditDialog(schedule = scheduleVal,
            onConfirm = { name, startDate, totalWeeks ->
                haptic.confirm()
                viewModel.updateCurrentSchedule(name, startDate, totalWeeks); showScheduleQuickEdit = false
            }, onDismiss = { showScheduleQuickEdit = false })
    }

    when (val state = updateViewModel.updateState.collectAsState().value) {
        is UpdateViewModel.UpdateState.UpdateAvailable -> UpdateDialog(versionInfo = state.versionInfo,
            currentVersion = updateViewModel.currentVersion.collectAsState().value,
            onDismiss = { updateViewModel.dismissUpdate() },
            onDownload = { url -> updateViewModel.dismissUpdate(); safeOpenUrl(context, url) })
        else -> {}
    }

    updateViewModel.announcements.collectAsState().value?.let { list ->
        list.getOrNull(currentAnnouncementIndex)?.let { announcement ->
            AnnouncementDialog(announcement = announcement,
                currentVersion = updateViewModel.currentVersion.collectAsState().value,
                onDismiss = {
                    currentAnnouncementIndex++
                    if (currentAnnouncementIndex >= list.size) {
                        updateViewModel.markAnnouncementAsRead(); updateViewModel.dismissAnnouncements(); currentAnnouncementIndex = 0
                    }
                }, onUrlClick = { safeOpenUrl(context, it) })
        }
    }
}

private fun safeOpenUrl(context: android.content.Context, url: String) {
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) { AppLogger.e("Safety", "操作异常", e) }
}
