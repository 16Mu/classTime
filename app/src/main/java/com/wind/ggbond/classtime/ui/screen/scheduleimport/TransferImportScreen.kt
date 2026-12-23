package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.data.local.entity.Schedule
import com.wind.ggbond.classtime.domain.transfer.TimetableJson
import com.wind.ggbond.classtime.domain.transfer.TimetableTransfer
import com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassDatePickerDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import com.wind.ggbond.classtime.domain.usecase.timetableWeek
import com.wind.ggbond.classtime.util.CourseDisplayFormatter
import com.wind.ggbond.classtime.util.DateUtils
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
internal fun TransferImportScreen(nav: NavController, vm: TransferImportViewModel = hiltViewModel()) {
    val clipboard = LocalClipboardManager.current
    val snackbars = remember { SnackbarHostState() }
    val busy by vm.busy.collectAsState()
    val message by vm.message.collectAsState()
    val preview by vm.preview.collectAsState()
    var showAi by rememberSaveable { mutableStateOf(false) }
    var json by rememberSaveable { mutableStateOf("") }
    val open = rememberLauncherForActivityResult(object : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: Context, input: Array<String>): Intent =
            super.createIntent(context, input).addCategory(Intent.CATEGORY_OPENABLE)
    }) { uri -> uri?.let(vm::openFile) }
    LaunchedEffect(message) { message?.let { snackbars.showSnackbar(it); vm.takeMessage() } }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("JSON / AI 导入") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        },
        snackbarHost = { SnackbarHost(snackbars, modifier = Modifier.navigationBarsPadding()) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    TransferAction("JSON 文件", Icons.Outlined.FolderOpen, !busy) { open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    TransferAction("粘贴 AI 解析结果", Icons.Outlined.ContentPaste, !busy) { showAi = true }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    if (showAi) AppGlassAlertDialog(
        onDismissRequest = { showAi = false },
        title = { Text("粘贴 AI 解析结果") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(TimetableJson.aiPrompt)) }) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("复制提示词到剪贴板")
                }
                Text("将提示词和课表交给你的 AI 软件，再粘贴它返回的 JSON。", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = json,
                    onValueChange = { json = it },
                    minLines = 4,
                    maxLines = 8,
                    label = { Text("JSON 结果") },
                    colors = glassOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(enabled = json.isNotBlank() && !busy, onClick = { showAi = false; vm.paste(json) }) { Text("预览") } },
        dismissButton = { TextButton(onClick = { showAi = false }) { Text("取消") } }
    )
    preview?.let { draft ->
        TransferPreviewDialog(
            timetable = draft.timetable,
            initialNewSchedule = draft.newSchedule,
            busy = busy,
            onDismiss = vm::dismiss,
            onSave = vm::save,
            currentSchedule = draft.current,
        )
    }
}

@Composable
internal fun TransferBack(onBack: () -> Unit) {
    IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
}

@Composable
internal fun TransferAction(label: String, icon: ImageVector, enabled: Boolean = true, state: String? = null, action: () -> Unit) {
    ListItem(
        headlineContent = { Text(label, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) },
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = state?.let { detail -> { Text(detail, style = MaterialTheme.typography.labelMedium) } },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = action)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferPreviewDialog(
    timetable: TimetableTransfer,
    initialNewSchedule: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (TimetableTransferStore.ImportOptions) -> Unit,
    message: String? = null,
    target: TimetableTransferStore.ImportTarget? = null,
    currentSchedule: Schedule? = target?.schedule,
) {
    var create by remember(timetable) { mutableStateOf(initialNewSchedule) }
    var syncSemester by remember(timetable) { mutableStateOf(target?.hasCourses == false) }
    var syncTimes by remember(timetable) { mutableStateOf(target?.hasCourses == false) }
    val today = remember(timetable) { LocalDate.now() }
    var selectedStartDate by rememberSaveable(timetable) {
        mutableStateOf(timetable.schedule?.startDate?.let(LocalDate::parse) ?: DateUtils.getMondayOfWeek(today, 1))
    }
    var showDatePicker by remember(timetable) { mutableStateOf(false) }
    val requiredWeeks = remember(timetable) { timetable.lastRequiredWeek() }
    val baseWeeks = currentSchedule?.totalWeeks ?: 20
    val effectiveTotalWeeks = maxOf(requiredWeeks, if (create) timetable.schedule?.totalWeeks ?: baseWeeks else baseWeeks)
    val effectiveStart = if (create) selectedStartDate else currentSchedule?.startDate ?: selectedStartDate
    val currentWeek = timetableWeek(effectiveStart, today)
    val exams = remember(timetable) { timetable.courses.sumOf { it.extras?.exams?.size ?: 0 } }
    val adjustments = remember(timetable) { timetable.courses.sumOf { it.extras?.adjustments?.size ?: 0 } }
    val replacing = !create && target?.hasCourses == true
    var confirmReplace by remember(timetable, target) { mutableStateOf(false) }
    fun save() {
        onSave(TimetableTransferStore.ImportOptions(
            createSchedule = create,
            syncSemester = create || syncSemester,
            syncTimes = create || syncTimes,
            newScheduleStart = selectedStartDate.takeIf { target == null && create },
        ))
    }
    if (confirmReplace && replacing) {
        AppGlassAlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("覆盖「${target?.schedule?.name}」？") },
            text = { Text("将用本次读取的 ${timetable.courses.size} 条课程替换全部原课程。原课程的调课和考试也会删除，无法撤销。") },
            confirmButton = {
                Button(onClick = { confirmReplace = false; save() }, enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError)) { Text("确认覆盖") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("取消") } }
        )
        return
    }
    AppGlassAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(timetable.schedule?.name ?: "确认导入") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(buildString {
                    append("${timetable.courses.size} 条课程")
                    if (adjustments > 0) append(" · $adjustments 条调课")
                    if (exams > 0) append(" · $exams 场考试")
                }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                if (message != null) Text(message, color = MaterialTheme.colorScheme.error)
                if (target == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (create) "开学日期  $effectiveStart" else "沿用当前课表  $effectiveStart 开学",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (create) TextButton(
                            onClick = { showDatePicker = true },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text("调整")
                        }
                    }
                    if (today < effectiveStart || currentWeek !in 1..effectiveTotalWeeks) {
                        Text(
                            text = if (create) "今天不在这 $effectiveTotalWeeks 周内，请核对开学日期。"
                                else "今天不在当前学期内。新建课表可另选开学日期。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text("本周为第 $currentWeek 周，共 $effectiveTotalWeeks 周", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    timetable.schedule?.startDate?.let { Text("开学日期  $it", style = MaterialTheme.typography.bodyMedium) }
                    timetable.schedule?.totalWeeks?.let { Text("学期周数  $it 周", style = MaterialTheme.typography.bodyMedium) }
                }
                if (timetable.classTimes.isNotEmpty()) Text("作息时间  ${timetable.classTimes.size} 节", style = MaterialTheme.typography.bodyMedium)
                if (timetable.datedTimeSlots.isNotEmpty()) Text("分日期作息  ${timetable.datedTimeSlots.size} 套", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.fillMaxWidth().height(180.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(timetable.courses) { course ->
                        val slot = course.slot
                        val time = slot.startTime?.let { "$it–${slot.endTime}" }
                            ?: slot.startSection?.let { start ->
                                CourseDisplayFormatter.formatSectionSpan(start, slot.endSection ?: start)
                            }.orEmpty()
                        val weeksText = CourseDisplayFormatter.formatCourseWeeks(course.weeks)
                        Text(course.name, style = MaterialTheme.typography.titleSmall)
                        Text(listOfNotNull(
                            "${DateUtils.getDayOfWeekName(slot.day)} $time".trim(),
                            weeksText.takeIf(String::isNotBlank),
                            course.details?.location
                        ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
                if (target != null) {
                    val currentLabel = if (target.hasCourses) "覆盖当前课表" else "导入到当前课表"
                    listOf(true to "新建课表", false to currentLabel).forEach { (newSchedule, label) ->
                        val enabled = !busy && (newSchedule || target.schedule != null)
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = create == newSchedule,
                            enabled = enabled, role = Role.RadioButton, onClick = { create = newSchedule }),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            RadioButton(create == newSchedule, null, enabled = enabled, modifier = Modifier.padding(horizontal = 12.dp))
                            Text(label)
                            if (!newSchedule && target.schedule != null) Text(target.schedule.name,
                                modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (!create) {
                        if (timetable.schedule?.startDate != null || timetable.schedule?.totalWeeks != null) {
                            Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { syncSemester = !syncSemester }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Checkbox(syncSemester, { syncSemester = it }, enabled = !busy)
                                Text("同步开学日期与周数")
                            }
                            target.schedule?.let { Text("当前：${it.startDate} · ${it.totalWeeks} 周", style = MaterialTheme.typography.bodySmall) }
                        }
                        if (timetable.classTimes.isNotEmpty() || timetable.datedTimeSlots.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { syncTimes = !syncTimes }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Checkbox(syncTimes, { syncTimes = it }, enabled = !busy)
                                Text("同步作息时间")
                            }
                            timetable.classTimes.filter { slot -> target.times.firstOrNull { it.number == slot.number } != slot }.forEach { slot ->
                                val before = target.times.firstOrNull { it.number == slot.number }
                                Text("第${slot.number}节：${before?.let { "${it.startTime}–${it.endTime}" } ?: "未配置"} → ${slot.startTime}–${slot.endTime}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (syncSemester || syncTimes) Text("所选配置将应用于当前课表的全部课程和提醒。", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (currentSchedule != null) {
                    Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { create = !create }, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Checkbox(create, { create = it }, enabled = !busy)
                        Text("导入为新课表")
                    }
                    if (!create && (timetable.classTimes.isNotEmpty() || timetable.datedTimeSlots.isNotEmpty())) {
                        Text("合并到当前课表会沿用当前作息。", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { if (replacing) confirmReplace = true else save() },
            enabled = !busy && timetable.courses.isNotEmpty()) { Text(if (replacing) "覆盖导入" else "导入") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("取消") } }
    )
    if (showDatePicker) {
        val isGlassEnabled = LocalGlassMaterial.current != GlassMaterial.NONE
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedStartDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        AppGlassDatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        selectedStartDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(
                state = datePickerState,
                colors = if (isGlassEnabled) {
                    DatePickerDefaults.colors(containerColor = Color.Transparent)
                } else {
                    DatePickerDefaults.colors()
                },
            )
        }
    }
}
