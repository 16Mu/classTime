package com.wind.ggbond.classtime.ui.screen.scheduleimport

import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.wind.ggbond.classtime.service.shiguang.ShiguangWebSession
import com.wind.ggbond.classtime.service.shiguang.ShiguangWebSessionIsolation
import com.wind.ggbond.classtime.service.shiguang.ShiguangWebViewConfig
import com.wind.ggbond.classtime.service.shiguang.WarehouseSchool
import com.wind.ggbond.classtime.ui.theme.LocalAppDarkTheme
import com.wind.ggbond.classtime.ui.theme.LocalWallpaperEnabled
import com.wind.ggbond.classtime.ui.theme.glass.AppGlassAlertDialog
import com.wind.ggbond.classtime.ui.theme.glass.GlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassSurfaceRole
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import com.wind.ggbond.classtime.ui.theme.glass.LocalGlassMaterial
import com.wind.ggbond.classtime.ui.theme.glass.glassOutlinedTextFieldColors
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun ShiguangImportScreen(nav: NavController, vm: ShiguangImportViewModel = hiltViewModel()) {
    val catalog by vm.catalog.collectAsState()
    val selection by vm.selection.collectAsState()
    val busy by vm.busy.collectAsState()
    val status by vm.status.collectAsState()
    val preview by vm.preview.collectAsState()
    val saveError by vm.saveError.collectAsState()
    val target by vm.target.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    var selectSchool by remember { mutableStateOf<WarehouseSchool?>(null) }
    val selected = selection
    if (selected != null) {
        key(selected.school.id, selected.adapter.id) {
            SchoolBrowser(selected, vm)
        }
    } else {
        SchoolDirectory(
            schools = catalog?.index?.schools,
            query = query,
            onQueryChange = {
                query = it
                listState.requestScrollToItem(0)
            },
            listState = listState,
            busy = busy,
            status = status,
            onBack = nav::navigateUp,
            onRefresh = vm::update,
            onSchoolClick = { school ->
                val adapter = school.adapters.singleOrNull()
                if (adapter != null) vm.select(school, adapter) else selectSchool = school
            }
        )
    }
    selectSchool?.let { school ->
        AppGlassAlertDialog(
            onDismissRequest = { selectSchool = null },
            title = { Text(school.name) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    school.adapters.forEach { adapter ->
                        val categoryLabel = if (adapter.category == 3) "研究生" else "本科／专科"
                        val maintainer = adapter.maintainer.trim()
                        val subtitle = if (maintainer.isNotEmpty()) "$categoryLabel · 贡献者：$maintainer" else categoryLabel
                        ListItem(
                            headlineContent = { Text(adapter.name) },
                            supportingContent = { Text(subtitle) },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable { selectSchool = null; vm.select(school, adapter) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectSchool = null }) { Text("取消") } },
        )
    }
    preview?.let { draft ->
        TransferPreviewDialog(draft, target?.hasCourses == true || target?.schedule == null, busy, vm::dismissPreview,
            { create -> vm.save(com.wind.ggbond.classtime.domain.transfer.TimetableTransferStore.ImportOptions(create)) }, saveError,
            target = target, onSaveOptions = vm::save)
    }
}

@Composable
private fun SchoolDirectory(
    schools: List<WarehouseSchool>?,
    query: String,
    onQueryChange: (String) -> Unit,
    listState: LazyListState,
    busy: Boolean,
    status: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSchoolClick: (WarehouseSchool) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var showIndex by rememberSaveable { mutableStateOf(false) }
    val sortedSchools = remember(schools) {
        schools.orEmpty().sortedWith(compareBy({ it.initial.ifBlank { "#" } }, { it.name }))
    }
    val input = query.trim()
    val browsing = input.isEmpty()
    val matches = remember(sortedSchools, input) {
        if (browsing) sortedSchools else sortedSchools.filter { school ->
            school.name.contains(input, ignoreCase = true) ||
                school.id.contains(input, ignoreCase = true) ||
                school.adapters.any { it.name.contains(input, ignoreCase = true) }
        }
    }
    val sections = remember(matches, browsing) {
        if (browsing) matches.groupBy { it.initial.ifBlank { "#" } } else mapOf("" to matches)
    }
    val index = remember(sections) {
        buildMap {
            var offset = 0
            sections.forEach { (letter, entries) ->
                put(letter, offset)
                offset += entries.size
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val isGlass = LocalGlassMaterial.current != GlassMaterial.NONE
    val isWallpaper = LocalWallpaperEnabled.current
    val isDark = LocalAppDarkTheme.current
    val useTranslucentSearch = isGlass || isWallpaper
    val focusedSearchBg = if (useTranslucentSearch) {
        if (isDark) lerp(colors.surfaceContainerHigh, Color.White, 0.08f).copy(alpha = 0.62f)
        else lerp(colors.surface, Color.White, 0.45f).copy(alpha = 0.72f)
    } else {
        colors.surfaceContainerHigh
    }
    val unfocusedSearchBg = if (useTranslucentSearch) {
        if (isDark) lerp(colors.surfaceContainerHigh, Color.White, 0.04f).copy(alpha = 0.48f)
        else lerp(colors.surface, Color.White, 0.30f).copy(alpha = 0.58f)
    } else {
        colors.surfaceContainerLow
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("选择学校") },
                navigationIcon = { TransferBack(onBack) },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !busy) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "更新拾光适配库")
                    }
                }
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 8.dp)) {
                TextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("搜索学校") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Outlined.Close, contentDescription = "清空搜索")
                            }
                        }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); keyboard?.hide() }),
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = focusedSearchBg,
                        unfocusedContainerColor = unfocusedSearchBg,
                        focusedIndicatorColor = colors.onSurfaceVariant,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                Box(Modifier.fillMaxWidth().height(4.dp), contentAlignment = Alignment.BottomCenter) {
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                val summary = status.ifBlank {
                    when {
                        schools == null && busy -> "正在加载学校"
                        schools == null -> ""
                        browsing -> "${matches.size} 所学校"
                        else -> "${matches.size} 个结果"
                    }
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                    if (browsing && index.size > 1) {
                        TextButton(
                            onClick = { focus.clearFocus(); showIndex = true },
                            modifier = Modifier.semantics { contentDescription = "按首字母跳转" },
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.onSecondaryContainer)
                        ) { Text("A–Z") }
                    }
                }
                HorizontalDivider(color = colors.outlineVariant)
                if (schools != null && matches.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(), contentAlignment = Alignment.Center) {
                        Text("没有匹配的学校", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                    }
                } else {
                    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        state = listState,
                        contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp + navBarBottom)
                    ) {
                        sections.forEach { (initial, entries) ->
                            itemsIndexed(entries, key = { _, school -> "school:${school.id}" }, contentType = { _, _ -> "school" }) { position, school ->
                                SchoolDirectoryRow(
                                    name = school.name,
                                    contributor = school.contributorSummary(),
                                    showIndex = browsing,
                                    letter = initial.takeIf { browsing && position == 0 },
                                    endsSection = position == entries.lastIndex
                                ) {
                                    focus.clearFocus()
                                    keyboard?.hide()
                                    onSchoolClick(school)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showIndex && browsing && index.size > 1) {
        SchoolAlphabetIndex(index.keys, onDismiss = { showIndex = false }) { letter ->
            showIndex = false
            listState.requestScrollToItem(index.getValue(letter))
        }
    }
}

@Composable
internal fun SchoolDirectoryRow(
    name: String,
    contributor: String = "",
    showIndex: Boolean,
    letter: String?,
    endsSection: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(bottom = if (showIndex && endsSection) 8.dp else 0.dp)) {
        if (showIndex) {
            Box(Modifier.width(42.dp).padding(top = 9.dp), contentAlignment = Alignment.TopStart) {
                if (letter != null) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = colors.secondaryContainer,
                        contentColor = colors.onSecondaryContainer
                    ) {
                        Text(
                            letter,
                            modifier = Modifier.semantics { heading() }.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClick = onClick)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                    if (contributor.isNotBlank()) {
                        Text(
                            "贡献者：$contributor",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariant
                )
            }
            if (!showIndex || !endsSection) HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SchoolAlphabetIndex(letters: Set<String>, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    AppGlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("按首字母跳转") },
        text = {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                letters.forEach { letter ->
                    TextButton(
                        onClick = { onSelect(letter) },
                        modifier = Modifier.width(48.dp).heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) { Text(letter, style = MaterialTheme.typography.titleSmall) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}


@Composable
private fun SchoolBrowser(selection: ShiguangImportViewModel.Selection, vm: ShiguangImportViewModel) {
    val context = LocalContext.current
    var webView by remember(selection) { mutableStateOf<WebView?>(null) }
    var ask by remember(selection) { mutableStateOf<ShiguangWebSession.Prompt?>(null) }
    var jsDialog by remember(selection) { mutableStateOf<ShiguangWebViewConfig.JsDialogRequest?>(null) }
    var desktopMode by remember(selection) { mutableStateOf(false) }
    var running by remember(selection) { mutableStateOf(false) }
    var loading by remember(selection) { mutableStateOf(true) }
    var readRequest by remember(selection) { mutableIntStateOf(0) }
    var handledRequest by remember(selection) { mutableIntStateOf(0) }
    var host by remember(selection) { mutableStateOf(selection.adapter.loginUrl.toHttpUrlOrNull()?.host.orEmpty()) }
    val status by vm.status.collectAsState()
    val busy by vm.busy.collectAsState()
    val script by vm.script.collectAsState()
    val dismissJsDialog: () -> Unit = {
        jsDialog?.let { pending ->
            runCatching { pending.result.cancel() }
        }
        jsDialog = null
    }
    val session = remember(selection) {
        ShiguangWebSession(
            selection.school.name,
            { ask = it },
            { result ->
                ShiguangWebSessionIsolation.flushCookies(webView)
                vm.showPreview(result, webView?.url.orEmpty())
            },
            vm::message,
            { running = it },
            replayAnswers = selection.binding?.promptAnswers.orEmpty(),
            onAnswers = vm::rememberAnswers
        )
    }
    val chromeClient = remember(selection) {
        ShiguangWebViewConfig.InteractiveChromeClient(
            onJsDialog = { request ->
                jsDialog?.let { pending -> runCatching { pending.result.cancel() } }
                jsDialog = request
            }
        )
    }
    val client = remember(selection, session) {
        object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme !in setOf("http", "https")

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                if (webView !== view) return
                loading = true
                handledRequest = readRequest
                dismissJsDialog()
                session.clear()
                url?.toHttpUrlOrNull()?.host?.takeIf { it.isNotBlank() }?.let { host = it }
            }

            override fun onPageFinished(view: WebView, url: String?) {
                if (webView !== view) return
                loading = false
                ShiguangWebSessionIsolation.flushCookies(view)
                url?.toHttpUrlOrNull()?.host?.takeIf { it.isNotBlank() }?.let { host = it }
            }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (webView !== view) return
                if (request.isForMainFrame) {
                    loading = false
                    vm.message("教务系统页面加载失败（${error.errorCode}）")
                }
            }
        }
    }
    val goBack: () -> Unit = { if (webView?.canGoBack() == true) { webView?.goBack() } else vm.back() }
    BackHandler(onBack = goBack)
    LaunchedEffect(script, readRequest) {
        if (readRequest <= handledRequest) return@LaunchedEffect
        val source = script ?: return@LaunchedEffect
        val currentView = webView ?: return@LaunchedEffect
        handledRequest = readRequest
        try { session.run(currentView, source) }
        catch (e: Exception) { vm.message(e.message ?: "无法启动教务适配") }
    }
    DisposableEffect(session, chromeClient) {
        onDispose {
            dismissJsDialog()
            chromeClient.close()
            session.clear()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = {
                    Column {
                        Text(selection.school.name, style = MaterialTheme.typography.titleMedium)
                        val maintainer = selection.adapter.maintainer.trim()
                        val subtitle = listOfNotNull(
                            host.takeIf { it.isNotBlank() },
                            maintainer.takeIf { it.isNotEmpty() }?.let { "贡献者：$it" }
                        ).joinToString(" · ")
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                },
                navigationIcon = { TransferBack(goBack) },
                actions = {
                    if (running) {
                        TextButton(onClick = { session.clear() }) { Text("停止") }
                    } else {
                        IconButton(
                            onClick = {
                                val nextMode = !desktopMode
                                desktopMode = nextMode
                                webView?.let { view ->
                                    ShiguangWebViewConfig.applyUserAgent(view, nextMode)
                                    view.reload()
                                }
                                vm.message(if (nextMode) "已切换为桌面版视图" else "已切换为移动版视图")
                            },
                            enabled = webView != null
                        ) {
                            Icon(
                                imageVector = if (desktopMode) Icons.Outlined.PhoneAndroid else Icons.Outlined.DesktopWindows,
                                contentDescription = if (desktopMode) "切换移动版页面" else "切换桌面版页面"
                            )
                        }
                        IconButton(
                            onClick = { webView?.reload() },
                            enabled = webView != null
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "刷新页面")
                        }
                    }
                }
            )
        },
        bottomBar = {
            GlassPanelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = RectangleShape,
                tier = GlassPanelTier.REAL_GLASS,
                role = GlassSurfaceRole.BOTTOM_NAV_BAR,
                symmetricLens = false,
                tonalFallbackColor = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = {
                            vm.message("")
                            readRequest++
                            if (script == null) vm.prepare()
                        },
                        enabled = !running && !busy && !loading && webView != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (running) "正在读取课表" else "读取课表") }
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy || loading || running) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth().weight(1f)) {
                key(selection.school.id, selection.adapter.id) {
                    var released by remember { mutableStateOf(false) }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            WebView(context).apply {
                                ShiguangWebSessionIsolation.attachAndPrepare(
                                    webView = this,
                                    schoolId = selection.school.id,
                                    adapterId = selection.adapter.id,
                                    onConfigured = {
                                        ShiguangWebViewConfig.configure(this, interactive = true, desktopMode = desktopMode)
                                        webChromeClient = chromeClient
                                        webViewClient = client
                                        webView = this
                                    },
                                    onReadyToLoad = {
                                        if (!released && webView === this) {
                                            loadUrl(selection.adapter.loginUrl)
                                        }
                                    }
                                )
                            }
                        },
                        onRelease = { web ->
                            released = true
                            dismissJsDialog()
                            chromeClient.close()
                            if (webView === web) webView = null
                            session.clear()
                            ShiguangWebSessionIsolation.flushCookies(web)
                            web.webChromeClient = null
                            web.webViewClient = WebViewClient()
                            web.stopLoading()
                            web.destroy()
                        },
                        update = {}
                    )
                }
            }
        }
    }
    jsDialog?.let { dialog ->
        key(dialog.id) {
            AppGlassAlertDialog(
                onDismissRequest = {
                    runCatching { dialog.result.cancel() }
                    if (jsDialog?.id == dialog.id) jsDialog = null
                },
                title = { Text(if (dialog.isConfirm) "页面确认" else "页面提示") },
                text = { Text(dialog.message) },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching { dialog.result.confirm() }
                        if (jsDialog?.id == dialog.id) jsDialog = null
                    }) { Text("确定") }
                },
                dismissButton = if (dialog.isConfirm) {
                    {
                        TextButton(onClick = {
                            runCatching { dialog.result.cancel() }
                            if (jsDialog?.id == dialog.id) jsDialog = null
                        }) { Text("取消") }
                    }
                } else null
            )
        }
    }
    ask?.let { prompt ->
        key(prompt.id) {
            var value by remember { mutableStateOf(prompt.value) }
            var selected by remember { mutableIntStateOf(prompt.selected) }
            var error by remember { mutableStateOf<String?>(null) }
            val cancel = { session.answer(if (prompt.kind == ShiguangWebSession.Kind.Alert) false else null) }
            AppGlassAlertDialog(
                onDismissRequest = cancel,
                title = { Text(prompt.title) },
                text = {
                    Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
                        if (prompt.message.isNotBlank()) Text(prompt.message)
                        when (prompt.kind) {
                            ShiguangWebSession.Kind.Alert -> Unit
                            ShiguangWebSession.Kind.Input -> OutlinedTextField(
                                value = value,
                                onValueChange = { value = it; error = null },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("输入内容") },
                                isError = error != null,
                                supportingText = error?.let { message -> { Text(message) } },
                                colors = glassOutlinedTextFieldColors(),
                            )
                            ShiguangWebSession.Kind.Select -> prompt.options.forEachIndexed { index, text ->
                                Row(Modifier.fillMaxWidth().clickable { selected = index }, verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(index == selected, { selected = index }); Text(text)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = prompt.kind != ShiguangWebSession.Kind.Select || selected in prompt.options.indices,
                        onClick = {
                            session.answer(when (prompt.kind) {
                                ShiguangWebSession.Kind.Alert -> true
                                ShiguangWebSession.Kind.Input -> value
                                ShiguangWebSession.Kind.Select -> selected
                            }) { error = it }
                        },
                    ) { Text(if (prompt.kind == ShiguangWebSession.Kind.Alert) prompt.value.ifBlank { "确定" } else "确定") }
                },
                dismissButton = { TextButton(onClick = cancel) { Text("取消") } },
            )
        }
    }
}
