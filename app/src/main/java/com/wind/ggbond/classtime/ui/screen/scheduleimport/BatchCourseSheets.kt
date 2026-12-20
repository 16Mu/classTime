package com.wind.ggbond.classtime.ui.screen.scheduleimport

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wind.ggbond.classtime.data.local.entity.ClassTime
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.ui.components.AppHapticFeedback
import com.wind.ggbond.classtime.ui.screen.course.components.WeekSelectorDialog
import com.wind.ggbond.classtime.ui.screen.settings.TimeRangePicker
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.wallpaperDialogColor
import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import com.wind.ggbond.classtime.util.DateUtils
import com.wind.ggbond.classtime.util.WeekParser
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 轻量弹窗：添加或编辑课程基础信息（不含单门课程提醒配置，提醒由全局统一管理）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseBasicInfoDialog(
    initialCourse: BatchCourseItem?,
    haptic: AppHapticFeedback,
    onDismiss: () -> Unit,
    onConfirm: (
        courseName: String,
        teacher: String,
        defaultClassroom: String,
        credit: Float?,
        courseType: String?,
        note: String
    ) -> Unit
) {
    val isEdit = initialCourse != null
    val colors = MaterialTheme.colorScheme
    val fieldColors = batchFieldColors()
    val fieldShape = RoundedCornerShape(12.dp)

    var courseName by remember(initialCourse?.id) { mutableStateOf(initialCourse?.courseName.orEmpty()) }
    var teacher by remember(initialCourse?.id) { mutableStateOf(initialCourse?.teacher.orEmpty()) }
    var defaultClassroom by remember(initialCourse?.id) { mutableStateOf(initialCourse?.defaultClassroom.orEmpty()) }
    var creditText by remember(initialCourse?.id) {
        mutableStateOf(
            initialCourse?.credit?.let { CourseDisplayFormatter.formatCredit(it, withUnit = false) }.orEmpty()
        )
    }
    var courseType by remember(initialCourse?.id) { mutableStateOf(initialCourse?.courseType) }
    var note by remember(initialCourse?.id) { mutableStateOf(initialCourse?.note.orEmpty()) }
    var showMore by remember(initialCourse?.id) {
        mutableStateOf(
            initialCourse?.credit != null ||
                !initialCourse?.courseType.isNullOrBlank() ||
                !initialCourse?.note.isNullOrBlank()
        )
    }
    var attemptedSubmit by remember { mutableStateOf(false) }

    val nameFocusRequester = remember { FocusRequester() }
    LaunchedEffect(isEdit) {
        if (!isEdit) {
            runCatching { nameFocusRequester.requestFocus() }
        }
    }

    val nameMissing = attemptedSubmit && courseName.isBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = wallpaperDialogColor(),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isEdit) "编辑课程信息" else "添加课程",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = courseName,
                        onValueChange = {
                            courseName = it
                            if (attemptedSubmit && it.isNotBlank()) attemptedSubmit = false
                        },
                        label = { Text("课程名称（必填）") },
                        placeholder = { Text("例如：高等数学") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(nameFocusRequester),
                        singleLine = true,
                        isError = nameMissing,
                        supportingText = if (nameMissing) ({ Text("请填写课程名称") }) else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        shape = fieldShape,
                        colors = fieldColors
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val narrow = maxWidth < 290.dp || LocalDensity.current.fontScale > 1.3f
                        if (narrow) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = teacher,
                                    onValueChange = { teacher = it },
                                    label = { Text("授课教师") },
                                    placeholder = { Text("可选") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    shape = fieldShape,
                                    colors = fieldColors
                                )
                                OutlinedTextField(
                                    value = defaultClassroom,
                                    onValueChange = { defaultClassroom = it },
                                    label = { Text("默认教室") },
                                    placeholder = { Text("可选，时段可单独覆盖") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    shape = fieldShape,
                                    colors = fieldColors
                                )
                            }
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = teacher,
                                    onValueChange = { teacher = it },
                                    label = { Text("授课教师") },
                                    placeholder = { Text("可选") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    shape = fieldShape,
                                    colors = fieldColors
                                )
                                OutlinedTextField(
                                    value = defaultClassroom,
                                    onValueChange = { defaultClassroom = it },
                                    label = { Text("默认教室") },
                                    placeholder = { Text("可选") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    shape = fieldShape,
                                    colors = fieldColors
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = {
                            haptic.tick()
                            showMore = !showMore
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                    ) {
                        Text("学分、类型与备注（可选）", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (showMore) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = showMore,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = creditText,
                                onValueChange = { next ->
                                    if (next.matches(Regex("[0-9]{0,5}(\\.[0-9]{0,2})?"))) {
                                        creditText = next
                                    }
                                },
                                label = { Text("学分") },
                                placeholder = { Text("例如：3 或 2.5") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                shape = fieldShape,
                                colors = fieldColors
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "课程类型",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.onSurfaceVariant
                                )
                                listOf("必修", "选修").forEach { type ->
                                    FilterChip(
                                        selected = courseType == type,
                                        onClick = {
                                            haptic.tick()
                                            courseType = if (courseType == type) null else type
                                        },
                                        label = { Text(type) }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("课程备注") },
                                placeholder = { Text("例如：需自带电脑、实验课注意安全") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 4,
                                shape = fieldShape,
                                colors = fieldColors
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            haptic.click()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                    ) {
                        Text("取消")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (courseName.isBlank()) {
                                attemptedSubmit = true
                                haptic.reject()
                            } else {
                                haptic.confirm()
                                onConfirm(
                                    courseName,
                                    teacher,
                                    defaultClassroom,
                                    creditText.toFloatOrNull(),
                                    courseType,
                                    note
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isEdit) "保存" else "添加")
                    }
                }
            }
        }
    }
}

/**
 * 底部半屏弹窗（ModalBottomSheet）：添加或编辑单个时间段。
 * 修复暖色主题星期反白问题、对齐壁纸透明与输入框配色，并按两级冲突区分强警告与旧课表重叠提示。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TimeSlotEditorBottomSheet(
    courseName: String,
    defaultClassroom: String,
    initialSlot: TimeSlot?,
    defaultWeeks: List<Int>,
    totalWeeks: Int,
    maxSectionCount: Int,
    classTimeMap: Map<Int, ClassTime>,
    haptic: AppHapticFeedback,
    onCheckConflict: (TimeSlot) -> ConflictInfo?,
    onDismiss: () -> Unit,
    onConfirm: (TimeSlot) -> Unit
) {
    val isEdit = initialSlot != null
    val colors = MaterialTheme.colorScheme
    val fieldColors = batchFieldColors()
    val immersive = LocalWallpaperEnabled.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val safeMaxSection = maxSectionCount.coerceAtLeast(1)
    val safeTotalWeeks = totalWeeks.coerceAtLeast(1)

    var dayOfWeek by remember(initialSlot?.id) { mutableIntStateOf(initialSlot?.dayOfWeek?.coerceIn(1, 7) ?: 1) }
    var startSection by remember(initialSlot?.id) {
        mutableIntStateOf((initialSlot?.startSection ?: 1).coerceIn(1, safeMaxSection))
    }
    var endSection by remember(initialSlot?.id) {
        val initStart = (initialSlot?.startSection ?: 1).coerceIn(1, safeMaxSection)
        val initEnd = initialSlot?.let { it.startSection + it.sectionCount - 1 } ?: (initStart + 1)
        mutableIntStateOf(initEnd.coerceIn(initStart, safeMaxSection))
    }
    var classroom by remember(initialSlot?.id) { mutableStateOf(initialSlot?.classroom.orEmpty()) }
    var selectedWeeks by remember(initialSlot?.id) {
        mutableStateOf(
            initialSlot?.customWeeks?.takeIf { it.isNotEmpty() } ?: defaultWeeks
        )
    }

    val initialHasCustomClock = initialSlot?.hasCustomClock == true
    var useCustomClock by remember(initialSlot?.id) { mutableStateOf(initialHasCustomClock) }

    val mappedStart = classTimeMap[startSection]?.startTime
    val mappedEnd = classTimeMap[endSection]?.endTime

    var startHour by remember(initialSlot?.id) {
        mutableIntStateOf((initialSlot?.customStartTime ?: mappedStart ?: LocalTime.of(8, 0)).hour)
    }
    var startMinute by remember(initialSlot?.id) {
        mutableIntStateOf((initialSlot?.customStartTime ?: mappedStart ?: LocalTime.of(8, 0)).minute)
    }
    var endHour by remember(initialSlot?.id) {
        mutableIntStateOf((initialSlot?.customEndTime ?: mappedEnd ?: LocalTime.of(9, 40)).hour)
    }
    var endMinute by remember(initialSlot?.id) {
        mutableIntStateOf((initialSlot?.customEndTime ?: mappedEnd ?: LocalTime.of(9, 40)).minute)
    }
    var pickerResetNonce by remember { mutableIntStateOf(0) }
    var showWeekDialog by remember { mutableStateOf(false) }

    val customStartTime = remember(startHour, startMinute) { LocalTime.of(startHour, startMinute) }
    val customEndTime = remember(endHour, endMinute) { LocalTime.of(endHour, endMinute) }
    val customClockValid = !useCustomClock || customEndTime.isAfter(customStartTime)

    val candidateSlot = remember(
        initialSlot?.id,
        dayOfWeek,
        startSection,
        endSection,
        classroom,
        selectedWeeks,
        useCustomClock,
        customStartTime,
        customEndTime
    ) {
        TimeSlot(
            id = initialSlot?.id ?: -1L,
            dayOfWeek = dayOfWeek,
            startSection = startSection,
            sectionCount = (endSection - startSection + 1).coerceAtLeast(1),
            classroom = classroom,
            customWeeks = selectedWeeks,
            customStartTime = if (useCustomClock) customStartTime else null,
            customEndTime = if (useCustomClock) customEndTime else null
        )
    }

    val liveConflict = remember(candidateSlot) {
        if (candidateSlot.customWeeks.isNotEmpty() && customClockValid) {
            onCheckConflict(candidateSlot)
        } else null
    }

    val allWeeks = remember(safeTotalWeeks) { (1..safeTotalWeeks).toList() }
    val oddWeeks = remember(safeTotalWeeks) { (1..safeTotalWeeks).filter { it % 2 == 1 } }
    val evenWeeks = remember(safeTotalWeeks) { (1..safeTotalWeeks).filter { it % 2 == 0 } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (immersive) wallpaperDialogColor() else colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier
                        .width(40.dp)
                        .height(4.dp),
                    shape = RoundedCornerShape(2.dp),
                    color = colors.onSurfaceVariant.copy(alpha = 0.35f)
                ) {}
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // 简洁标题行（去除了冗余右上角 X 按钮，底部取消与下拉均可退出）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isEdit) "编辑时间段" else "添加时间段",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Text(
                    text = "· ${courseName.ifBlank { "未命名课程" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 8.dp),
                thickness = 0.5.dp,
                color = colors.outlineVariant.copy(alpha = 0.5f)
            )

            // 表单主体
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. 上课星期：选中态用 primary/onPrimary，未选态用 surfaceContainerHigh，在暖浅/深色/动态主题均清晰
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "上课星期",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (1..7).forEach { day ->
                            val selected = dayOfWeek == day
                            Surface(
                                onClick = {
                                    haptic.tick()
                                    dayOfWeek = day
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) colors.primary else colors.surfaceContainerHigh,
                                border = if (selected) null else BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.45f))
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = DateUtils.getDayOfWeekShortName(day),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. 起止节次 + 对应作息预览
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "上课节次",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = colors.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionDropdownField(
                            label = "开始节次",
                            selectedSection = startSection,
                            options = (1..safeMaxSection).toList(),
                            modifier = Modifier.weight(1f),
                            onSelect = { nextStart ->
                                haptic.tick()
                                val previousSpan = (endSection - startSection + 1).coerceAtLeast(1)
                                startSection = nextStart
                                endSection = (nextStart + previousSpan - 1).coerceIn(nextStart, safeMaxSection)
                            }
                        )
                        Text(
                            text = "–",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurfaceVariant
                        )
                        SectionDropdownField(
                            label = "结束节次",
                            selectedSection = endSection,
                            options = (startSection..safeMaxSection).toList(),
                            modifier = Modifier.weight(1f),
                            onSelect = { nextEnd ->
                                haptic.tick()
                                endSection = nextEnd
                            }
                        )
                    }

                    val mappedPreview = CourseDisplayFormatter.formatClockRange(mappedStart, mappedEnd)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = if (mappedPreview != null) {
                                "${CourseDisplayFormatter.formatSectionSpan(startSection, endSection)} · 对应作息 $mappedPreview"
                            } else {
                                CourseDisplayFormatter.formatSectionSpan(startSection, endSection)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                // 3. 自定义具体起止时间（按需切换）
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.surfaceContainerLow,
                    border = BorderStroke(
                        width = if (!customClockValid) 1.dp else 0.5.dp,
                        color = if (!customClockValid) colors.error else colors.outlineVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "自定义具体起止时间",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = if (useCustomClock) {
                                        "当前：${CourseDisplayFormatter.formatClockRange(customStartTime, customEndTime)}"
                                    } else {
                                        "默认沿用课表作息，开启后可精确指定上下课时间"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (!customClockValid) colors.error else colors.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = useCustomClock,
                                onCheckedChange = { enabled ->
                                    haptic.tick()
                                    if (enabled && !useCustomClock) {
                                        val s = mappedStart ?: LocalTime.of(8, 0)
                                        val e = mappedEnd ?: s.plusMinutes(90)
                                        startHour = s.hour
                                        startMinute = s.minute
                                        endHour = e.hour
                                        endMinute = e.minute
                                        pickerResetNonce++
                                    }
                                    useCustomClock = enabled
                                }
                            )
                        }

                        AnimatedVisibility(
                            visible = useCustomClock,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                TimeRangePicker(
                                    startHour = startHour,
                                    startMinute = startMinute,
                                    endHour = endHour,
                                    endMinute = endMinute,
                                    onStartHourChange = { startHour = it },
                                    onStartMinuteChange = { startMinute = it },
                                    onEndHourChange = { endHour = it },
                                    onEndMinuteChange = { endMinute = it },
                                    resetKey = pickerResetNonce
                                )
                                if (!customClockValid) {
                                    Text(
                                        text = "结束时间必须晚于开始时间",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.error
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. 上课周次
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "上课周次",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (selectedWeeks.isEmpty()) {
                                "请至少选择 1 周"
                            } else {
                                WeekParser.formatWeekList(selectedWeeks)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedWeeks.isEmpty()) colors.error else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedWeeks == allWeeks,
                            onClick = {
                                haptic.tick()
                                selectedWeeks = allWeeks
                            },
                            label = { Text("全周 (1-$safeTotalWeeks)") }
                        )
                        FilterChip(
                            selected = selectedWeeks == oddWeeks,
                            onClick = {
                                haptic.tick()
                                selectedWeeks = oddWeeks
                            },
                            label = { Text("单周") }
                        )
                        FilterChip(
                            selected = selectedWeeks == evenWeeks,
                            onClick = {
                                haptic.tick()
                                selectedWeeks = evenWeeks
                            },
                            label = { Text("双周") }
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptic.click()
                                showWeekDialog = true
                            },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (selectedWeeks.isEmpty()) 1.dp else 0.5.dp,
                            color = if (selectedWeeks.isEmpty()) colors.error else colors.outlineVariant.copy(alpha = 0.45f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "自定义选择 / 粘贴周次表达式",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.onSurfaceVariant
                            )
                        }
                    }
                }

                // 5. 上课教室（可选）
                OutlinedTextField(
                    value = classroom,
                    onValueChange = { classroom = it },
                    label = { Text("上课教室（可选）") },
                    placeholder = {
                        Text(
                            if (defaultClassroom.isNotBlank()) "留空沿用默认教室：$defaultClassroom"
                            else "例如：A101"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = fieldColors
                )

                // 6. 实时冲突提示：批次内冲突红框，与当前课表重叠温和提示（不阻塞新建课表）
                AnimatedVisibility(
                    visible = liveConflict != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    liveConflict?.let { conflict ->
                        val isHard = conflict.conflictType.isBatchInternal
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isHard) colors.errorContainer else colors.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isHard) Icons.Outlined.WarningAmber else Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = if (isHard) colors.onErrorContainer else colors.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isHard) {
                                        conflict.message
                                    } else {
                                        "${conflict.message}（若保存时选择新建课表则不受影响）"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isHard) colors.onErrorContainer else colors.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = colors.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        haptic.click()
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        haptic.confirm()
                        onConfirm(candidateSlot)
                    },
                    enabled = selectedWeeks.isNotEmpty() && customClockValid,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isEdit) "保存" else "添加")
                }
            }
        }
    }

    if (showWeekDialog) {
        WeekSelectorDialog(
            selectedWeeks = selectedWeeks,
            maxWeeks = safeTotalWeeks,
            onDismiss = {
                haptic.click()
                showWeekDialog = false
            },
            onConfirm = { weeks ->
                haptic.confirm()
                selectedWeeks = weeks
                showWeekDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionDropdownField(
    label: String,
    selectedSection: Int,
    options: List<Int>,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = "第${selectedSection}节",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(12.dp),
            colors = batchFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { sec ->
                DropdownMenuItem(
                    text = { Text("第${sec}节") },
                    onClick = {
                        onSelect(sec)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 批量保存确认与目标课表选择弹窗。
 * - 当前课表为空时：直接确认保存到当前课表；
 * - 当前课表已有课程时：默认推荐「新建课表」（避免误混/影响上学期课表），
 *   也可一键选择「添加到当前课表」（若存在与当前课表的时段重叠，提供定位冲突或改用新建课表）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BatchSaveConfirmDialog(
    courses: List<BatchCourseItem>,
    currentSchedule: Schedule?,
    existingCourseCount: Int,
    scheduleConflicts: Map<Long, ConflictInfo>,
    haptic: AppHapticFeedback,
    onLocateConflict: (Long) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (BatchSaveTarget) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val fieldColors = batchFieldColors()
    val totalSlots = courses.sumOf { it.timeSlots.size }
    val hasExistingCourses = existingCourseCount > 0 || currentSchedule == null
    val maxBatchWeek = remember(courses) {
        courses.asSequence()
            .flatMap { it.timeSlots.asSequence() }
            .flatMap { it.customWeeks.asSequence() }
            .maxOrNull() ?: 1
    }
    val suggested = remember(currentSchedule?.id, currentSchedule?.name) {
        suggestNextScheduleDefaults(currentSchedule)
    }

    var createNewSchedule by remember(hasExistingCourses) {
        mutableStateOf(hasExistingCourses)
    }
    var newScheduleName by remember(suggested.name) { mutableStateOf(suggested.name) }
    var newStartDate by remember(suggested.startDate) { mutableStateOf(suggested.startDate) }
    var newTotalWeeks by remember(currentSchedule?.totalWeeks, maxBatchWeek) {
        mutableIntStateOf(maxOf(currentSchedule?.totalWeeks ?: 20, maxBatchWeek).coerceIn(1, 30))
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }
    val mergeBlockedByConflict = !createNewSchedule && scheduleConflicts.isNotEmpty()
    val firstConflictCourseId = remember(courses, scheduleConflicts) {
        courses.firstOrNull { course ->
            course.timeSlots.any { it.id in scheduleConflicts }
        }?.id
    }

    val confirmEnabled = if (createNewSchedule) {
        newScheduleName.isNotBlank()
    } else {
        currentSchedule != null && !mergeBlockedByConflict
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .imePadding(),
            shape = RoundedCornerShape(20.dp),
            color = wallpaperDialogColor(),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "保存到课表",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface
                    )
                    Text(
                        text = "共 ${courses.size} 门课程 · $totalSlots 个时间段",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 课程清单（扁平排版 + 细分割线，避免在对话框里嵌套亮色小盒子）
                    courses.forEachIndexed { idx, course ->
                        if (idx > 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = colors.outlineVariant.copy(alpha = 0.45f)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = course.courseName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            course.timeSlots.forEach { slot ->
                                val timePart = CourseDisplayFormatter.formatClockRange(
                                    slot.customStartTime,
                                    slot.customEndTime
                                )?.let { "${CourseDisplayFormatter.formatSectionRange(slot.startSection, slot.sectionCount)} ($it)" }
                                    ?: CourseDisplayFormatter.formatSectionRange(slot.startSection, slot.sectionCount)
                                val line = listOf(
                                    "${DateUtils.getDayOfWeekName(slot.dayOfWeek)} $timePart",
                                    WeekParser.formatWeekList(slot.customWeeks),
                                    slot.classroom.ifBlank { course.defaultClassroom }
                                ).filter { it.isNotBlank() }.joinToString(" · ")
                                Text(
                                    text = line,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.outlineVariant.copy(alpha = 0.6f)
                    )

                    if (hasExistingCourses) {
                        Text(
                            text = "保存位置",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant
                        )

                        // 选项 1：新建课表（默认，安全保护现有学期课表）
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = createNewSchedule,
                                    role = Role.RadioButton,
                                    onClick = {
                                        haptic.tick()
                                        createNewSchedule = true
                                    }
                                )
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = createNewSchedule, onClick = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "新建课表（推荐）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface
                                )
                                Text(
                                    text = "设为当前课表并沿用当前作息，不影响原有课表",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        // 选项 2：添加到当前课表（非破坏性合并）
                        if (currentSchedule != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .selectable(
                                        selected = !createNewSchedule,
                                        role = Role.RadioButton,
                                        onClick = {
                                            haptic.tick()
                                            createNewSchedule = false
                                        }
                                    )
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = !createNewSchedule, onClick = null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "添加到当前课表",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        text = "${currentSchedule.name} · 已有 $existingCourseCount 门课程",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // 新建课表内嵌配置
                        AnimatedVisibility(
                            visible = createNewSchedule,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = newScheduleName,
                                    onValueChange = { newScheduleName = it },
                                    label = { Text("新课表名称") },
                                    singleLine = true,
                                    isError = newScheduleName.isBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors
                                )

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    suggested.quickNames.forEach { preset ->
                                        FilterChip(
                                            selected = newScheduleName == preset,
                                            onClick = {
                                                haptic.tick()
                                                newScheduleName = preset
                                            },
                                            label = {
                                                Text(
                                                    text = preset,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        onClick = {
                                            haptic.click()
                                            showDatePicker = true
                                        },
                                        modifier = Modifier.weight(1.25f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.surfaceContainerLow,
                                        border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.6f))
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CalendarToday,
                                                contentDescription = null,
                                                tint = colors.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = "开学日期",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.onSurfaceVariant
                                                )
                                                Text(
                                                    text = newStartDate.format(dateFormatter),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.onSurface
                                                )
                                            }
                                        }
                                    }

                                    WeeksDropdownField(
                                        selectedWeeks = newTotalWeeks,
                                        minWeeks = maxBatchWeek,
                                        modifier = Modifier.weight(0.95f),
                                        onSelect = { weeks ->
                                            haptic.tick()
                                            newTotalWeeks = weeks
                                        }
                                    )
                                }

                                val endDate = newStartDate.plusWeeks(newTotalWeeks.toLong()).minusDays(1)
                                Text(
                                    text = "学期范围：${newStartDate.format(dateFormatter)} 至 ${endDate.format(dateFormatter)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        // 选择合并当前课表但存在时段重叠时的清晰指引
                        AnimatedVisibility(
                            visible = mergeBlockedByConflict,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = colors.errorContainer
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.WarningAmber,
                                            contentDescription = null,
                                            tint = colors.onErrorContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "有 ${scheduleConflicts.size} 个时段与当前课表重叠，无法直接合并",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onErrorContainer
                                        )
                                    }
                                    scheduleConflicts.values.take(2).forEach { conflict ->
                                        Text(
                                            text = "• ${conflict.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onErrorContainer,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (firstConflictCourseId != null) {
                                            TextButton(
                                                onClick = {
                                                    haptic.click()
                                                    onLocateConflict(firstConflictCourseId)
                                                },
                                                colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
                                            ) {
                                                Text("定位调整")
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                haptic.tick()
                                                createNewSchedule = true
                                            },
                                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onErrorContainer)
                                        ) {
                                            Text("改用新建课表", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (currentSchedule != null) {
                        Text(
                            text = "将保存到当前课表「${currentSchedule.name}」",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "课程提醒将统一沿用「提醒设置」中的全局配置",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            haptic.click()
                            onDismiss()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                    ) {
                        Text("返回")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        enabled = confirmEnabled,
                        onClick = {
                            val target = if (createNewSchedule) {
                                BatchSaveTarget.CreateNew(
                                    name = newScheduleName.trim(),
                                    startDate = newStartDate,
                                    totalWeeks = newTotalWeeks
                                )
                            } else {
                                BatchSaveTarget.MergeCurrent
                            }
                            onConfirm(target)
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (createNewSchedule) "新建并保存" else "确认保存")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(newStartDate) {
            newStartDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            newStartDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneId.systemDefault())
                                .toLocalDate()
                        }
                        showDatePicker = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
                ) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeeksDropdownField(
    selectedWeeks: Int,
    minWeeks: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(minWeeks, selectedWeeks) {
        (listOf(16, 18, 20, 22, 24, selectedWeeks) + if (minWeeks > 24) listOf(minWeeks) else emptyList())
            .filter { it >= minWeeks.coerceAtLeast(1) && it <= 30 }
            .distinct()
            .sorted()
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = "${selectedWeeks}周",
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text("总周数") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(12.dp),
            colors = batchFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { w ->
                DropdownMenuItem(
                    text = { Text("${w}周") },
                    onClick = {
                        onSelect(w)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * 剪贴板导入课程弹窗。
 */
@Composable
internal fun BatchClipboardImportDialog(
    clipboardManager: ClipboardManager,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var text by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        clipboardManager.getText()?.let { text = it.toString() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = wallpaperDialogColor(),
        tonalElevation = 0.dp,
        shape = MaterialTheme.shapes.large,
        title = { Text("从剪贴板导入") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("粘贴课程信息") },
                placeholder = { Text("在此粘贴从教务系统或其他应用复制的课程文本…") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                maxLines = 8,
                shape = RoundedCornerShape(12.dp),
                colors = batchFieldColors()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (text.isNotBlank()) onConfirm(text) },
                enabled = text.isNotBlank(),
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
            ) {
                Text("导入", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurfaceVariant)
            ) {
                Text("取消")
            }
        }
    )
}
