package com.wind.ggbond.classtime.ui.screen.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import coil3.compose.SubcomposeAsyncImage
import com.wind.ggbond.classtime.service.contributors.AcknowledgedRepo
import com.wind.ggbond.classtime.service.contributors.AcknowledgementCatalog
import com.wind.ggbond.classtime.service.contributors.RepoContributor
import com.wind.ggbond.classtime.service.contributors.RepoContributorsRepository
import com.wind.ggbond.classtime.ui.navigation.Screen
import com.wind.ggbond.classtime.ui.screen.scheduleimport.TransferBack
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelSurface
import com.wind.ggbond.classtime.ui.theme.glass.GlassPanelTier
import com.wind.ggbond.classtime.ui.theme.glass.GlassTopAppBar
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 二级页面：致谢名单（展示各致谢开源仓库，点击进入对应仓库贡献者列表）。 */
@Composable
internal fun AcknowledgementsScreen(nav: NavController) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GlassTopAppBar(
                title = { Text("开源致谢") },
                navigationIcon = { TransferBack(nav::navigateUp) },
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 16.dp + navBarBottom),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "感谢以下开源项目与每一位贡献者的无私分享，点击仓库查看对应贡献者名单。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
            items(AcknowledgementCatalog.repositories, key = { it.id }) { repo ->
                GlassPanelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
                ) {
                    ListItem(
                        headlineContent = { Text(repo.name, fontWeight = FontWeight.Medium) },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(repo.role)
                                Text(
                                    repo.repoFullName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        trailingContent = {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(role = Role.Button) {
                            nav.navigate(Screen.RepoContributors.createRoute(repo.id))
                        }
                    )
                }
            }
        }
    }
}

@HiltViewModel
internal class RepoContributorsViewModel @Inject constructor(
    private val repository: RepoContributorsRepository
) : ViewModel() {
    sealed interface UiState {
        data object Loading : UiState
        data class Ready(
            val contributors: List<RepoContributor>,
            val source: String,
            val fromCache: Boolean,
            val refreshing: Boolean = false
        ) : UiState
        data class Error(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Loading)
    val state = _state.asStateFlow()

    private var loadedRepoId: String? = null

    fun ensureLoaded(repo: AcknowledgedRepo) {
        if (loadedRepoId == repo.id && _state.value !is UiState.Error) return
        loadedRepoId = repo.id
        load(repo, forceRefresh = false)
    }

    fun refresh(repo: AcknowledgedRepo) {
        loadedRepoId = repo.id
        load(repo, forceRefresh = true)
    }

    private fun load(repo: AcknowledgedRepo, forceRefresh: Boolean) {
        val current = _state.value
        _state.value = if (current is UiState.Ready) current.copy(refreshing = true) else UiState.Loading
        viewModelScope.launch {
            try {
                val result = repository.load(repo, forceRefresh = forceRefresh)
                _state.value = UiState.Ready(
                    contributors = result.contributors,
                    source = result.source,
                    fromCache = result.fromCache,
                    refreshing = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fallback = current as? UiState.Ready
                _state.value = fallback?.copy(refreshing = false)
                    ?: UiState.Error(e.message ?: "无法加载贡献者列表")
            }
        }
    }
}

/** 三级页面：仓库贡献者网格（多行多列展示头像与名称）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RepoContributorsScreen(
    nav: NavController,
    repoId: String,
    viewModel: RepoContributorsViewModel = hiltViewModel()
) {
    val repo = remember(repoId) { AcknowledgementCatalog.findById(repoId) }
    val uiState by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(repo?.id) {
        repo?.let(viewModel::ensureLoaded)
    }

    fun openExternal(url: String) {
        if (url.isBlank()) return
        if (!openExternalUrl(context, url)) {
            scope.launch { snackbar.showSnackbar("此设备没有可打开此链接的应用") }
        }
    }

    if (repo == null) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                GlassTopAppBar(
                    title = { Text("仓库贡献者") },
                    navigationIcon = { TransferBack(nav::navigateUp) },
                )
            }
        ) { padding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Text("未找到对应仓库信息", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    RepoContributorsContent(
        repo = repo,
        uiState = uiState,
        snackbarHostState = snackbar,
        onBack = nav::navigateUp,
        onRefresh = { viewModel.refresh(repo) },
        onOpenRepo = { openExternal(repo.url) },
        onContributorClick = { contributor ->
            openExternal(contributor.profileUrl.ifBlank { repo.url })
        }
    )
}

@Composable
internal fun RepoContributorsContent(
    repo: AcknowledgedRepo,
    uiState: RepoContributorsViewModel.UiState,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenRepo: () -> Unit,
    onContributorClick: (RepoContributor) -> Unit
) {
    val refreshing = uiState is RepoContributorsViewModel.UiState.Loading ||
        (uiState as? RepoContributorsViewModel.UiState.Ready)?.refreshing == true
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding()) },
        topBar = {
            GlassTopAppBar(
                title = {
                    Column {
                        Text(
                            repo.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            repo.repoFullName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = { TransferBack(onBack) },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !refreshing) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新贡献者列表")
                    }
                    IconButton(onClick = onOpenRepo) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = "打开仓库主页")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (refreshing) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            when (uiState) {
                RepoContributorsViewModel.UiState.Loading -> {
                    Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                "正在加载贡献者名单…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is RepoContributorsViewModel.UiState.Error -> {
                    Box(
                        Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                uiState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilledTonalButton(onClick = onRefresh) { Text("重试") }
                                OutlinedButton(onClick = onOpenRepo) { Text("访问仓库") }
                            }
                        }
                    }
                }

                is RepoContributorsViewModel.UiState.Ready -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 84.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp + navBarBottom),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            RepoHeaderCard(
                                repo = repo,
                                count = uiState.contributors.size,
                                source = uiState.source,
                                onOpenRepo = onOpenRepo
                            )
                        }
                        items(
                            items = uiState.contributors,
                            key = { "${repo.id}:${it.name}" }
                        ) { contributor ->
                            ContributorGridTile(
                                contributor = contributor,
                                onClick = { onContributorClick(contributor) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RepoHeaderCard(
    repo: AcknowledgedRepo,
    count: Int,
    source: String,
    onOpenRepo: () -> Unit
) {
    GlassPanelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        tier = GlassPanelTier.LIGHTWEIGHT_GLASS,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "共 $count 位贡献者",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(
                    onClick = onOpenRepo,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("查看仓库")
                }
            }
            Text(
                "${repo.role} · 数据来源：$source",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            repo.communityNotice?.let { notice ->
                Text(
                    notice,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ContributorGridTile(
    contributor: RepoContributor,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ContributorAvatar(name = contributor.name, avatarUrl = contributor.avatarUrl)
        Text(
            text = contributor.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ContributorAvatar(name: String, avatarUrl: String) {
    val initial = remember(name) {
        name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    }
    if (avatarUrl.isBlank()) {
        ContributorAvatarFallback(initial)
    } else {
        SubcomposeAsyncImage(
            model = avatarUrl,
            contentDescription = "$name 的头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp).clip(CircleShape),
            loading = { ContributorAvatarFallback(initial) },
            error = { ContributorAvatarFallback(initial) }
        )
    }
}

@Composable
private fun ContributorAvatarFallback(initial: String) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

private fun openExternalUrl(context: Context, uri: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
    true
} catch (_: android.content.ActivityNotFoundException) {
    false
}
