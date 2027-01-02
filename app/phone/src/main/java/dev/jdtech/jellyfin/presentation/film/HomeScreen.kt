package dev.jdtech.jellyfin.presentation.film

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeSection
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeSuggestions
import dev.jdtech.jellyfin.core.presentation.dummy.dummyHomeView
import dev.jdtech.jellyfin.core.presentation.dummy.dummyServer
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.film.presentation.home.HomeEvent
import dev.jdtech.jellyfin.film.presentation.home.HomeState
import dev.jdtech.jellyfin.film.presentation.home.HomeViewModel
import dev.jdtech.jellyfin.models.FindroidCollection
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.film.components.Direction
import dev.jdtech.jellyfin.presentation.film.components.HomeCarousel
import dev.jdtech.jellyfin.presentation.film.components.HomeHeader
import dev.jdtech.jellyfin.presentation.film.components.HomeSection
import dev.jdtech.jellyfin.presentation.film.components.HomeView
import dev.jdtech.jellyfin.presentation.film.components.ServerSelectionBottomSheet
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onLibraryClick: (library: FindroidCollection) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onManageServers: () -> Unit,
    onItemClick: (item: FindroidItem) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val removeFailedMessage = stringResource(CoreR.string.remove_from_continue_watching_failed)
    val markWatchedFailedMessage = stringResource(CoreR.string.mark_watched_failed)

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            HomeEvent.RemoveFromContinueWatchingFailed -> {
                Toast.makeText(context, removeFailedMessage, Toast.LENGTH_LONG).show()
            }
            HomeEvent.MarkWatchedFailed -> {
                Toast.makeText(context, markWatchedFailedMessage, Toast.LENGTH_LONG).show()
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.loadData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    HomeScreenLayout(
        state = state,
        onAction = { action ->
            when (action) {
                is HomeAction.OnItemClick -> onItemClick(action.item)
                is HomeAction.OnLibraryClick -> onLibraryClick(action.library)
                is HomeAction.OnSearchClick -> onSearchClick()
                is HomeAction.OnSettingsClick -> onSettingsClick()
                is HomeAction.OnManageServers -> onManageServers()
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreenLayout(state: HomeState, onAction: (HomeAction) -> Unit) {
    val scope = rememberCoroutineScope()
    val safePadding = rememberSafePadding(handleStartInsets = false)

    val paddingStart = safePadding.start + MaterialTheme.spacings.default
    val paddingTop = safePadding.top + MaterialTheme.spacings.small
    val paddingEnd = safePadding.end + MaterialTheme.spacings.default
    val paddingBottom = safePadding.bottom + MaterialTheme.spacings.default

    val itemsPadding = PaddingValues(start = paddingStart, end = paddingEnd)

    val contentPaddingTop = safePadding.top + 88.dp

    val showServerSelectionSheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    var showServerSelectionBottomSheet by remember { mutableStateOf(false) }
    var pendingRemove by remember { mutableStateOf<Pair<FindroidItem, Boolean>?>(null) }
    val loadStatus by
        dev.jdtech.jellyfin.betterfin.status.LoadStatus.state.collectAsStateWithLifecycle()
    var spinnerNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(state.isLoading, loadStatus.busy) {
        while (state.isLoading || loadStatus.busy) {
            spinnerNowMs = System.currentTimeMillis()
            kotlinx.coroutines.delay(500)
        }
        spinnerNowMs = System.currentTimeMillis()
    }
    val loadingActive = state.isLoading || loadStatus.busy
    var loadingStartedMs by remember { mutableStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(loadingActive) {
        if (loadingActive && loadingStartedMs == 0L) {
            loadingStartedMs = System.currentTimeMillis()
        } else if (!loadingActive) {
            loadingStartedMs = 0L
        }
    }
    val spinnerVisible =
        loadingActive &&
            (loadingStartedMs == 0L ||
                spinnerNowMs - loadingStartedMs <
                    dev.jdtech.jellyfin.betterfin.status.LoadStatusState.SPINNER_CAP_MS)
    var bannerVisible by remember { mutableStateOf(false) }
    var showLoadStatus by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(loadStatus.libraryBannerGeneration) {
        if (
            loadStatus.libraryBannerGeneration >
                dev.jdtech.jellyfin.betterfin.status.LoadStatus.shownLibraryBannerGeneration
        ) {
            dev.jdtech.jellyfin.betterfin.status.LoadStatus.markLibraryBannerShown(
                loadStatus.libraryBannerGeneration,
            )
            bannerVisible = true
            kotlinx.coroutines.delay(4_000)
            bannerVisible = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().semantics { isTraversalGroup = true }) {
        PullToRefreshBox(isRefreshing = false, onRefresh = { onAction(HomeAction.OnRetryClick) }) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().semantics { traversalIndex = 1f },
                contentPadding = PaddingValues(top = contentPaddingTop, bottom = paddingBottom),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
            ) {
                if (state.error != null) {
                    item(key = "home-error") {
                        Surface(
                            modifier =
                                Modifier.fillMaxWidth()
                                    .padding(horizontal = paddingStart, vertical = 4.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            onClick = { onAction(HomeAction.OnRetryClick) },
                        ) {
                            Text(
                                text = stringResource(CoreR.string.home_load_failed),
                                modifier = Modifier.padding(MaterialTheme.spacings.default),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
                state.suggestionsSection?.let { section ->
                    item(key = section.id) {
                        HomeCarousel(
                            items = section.items,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                        )
                    }
                }
                state.recommendedSection?.let { section ->
                    item(key = section.id) {
                        HomeSection(
                            section = section.homeSection,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                            onMarkPlayed = { onAction(HomeAction.OnMarkPlayed(it)) },
                            onMarkUnplayed = { onAction(HomeAction.OnMarkUnplayed(it)) },
                            onToggleFavorite = { onAction(HomeAction.OnToggleFavorite(it)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                state.resumeSection?.let { section ->
                    item(key = section.id) {
                        HomeSection(
                            section = section.homeSection,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                            onRemove = { onAction(HomeAction.OnRemoveFromContinueWatching(it)) },
                            onLongPressRemove = { pendingRemove = it to false },
                            direction = Direction.VERTICAL,
                            preferSeriesPoster = true,
                            onMarkPlayed = { onAction(HomeAction.OnMarkPlayed(it)) },
                            onMarkUnplayed = { onAction(HomeAction.OnMarkUnplayed(it)) },
                            onToggleFavorite = { onAction(HomeAction.OnToggleFavorite(it)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                state.watchLaterSection?.let { section ->
                    item(key = section.id) {
                        HomeSection(
                            section = section.homeSection,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                            onMarkPlayed = { onAction(HomeAction.OnMarkPlayed(it)) },
                            onMarkUnplayed = { onAction(HomeAction.OnMarkUnplayed(it)) },
                            onToggleFavorite = { onAction(HomeAction.OnToggleFavorite(it)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                state.pinnedSection?.let { section ->
                    item(key = section.id) {
                        HomeSection(
                            section = section.homeSection,
                            itemsPadding = itemsPadding,
                            onAction = onAction,
                            onMarkPlayed = { onAction(HomeAction.OnMarkPlayed(it)) },
                            onMarkUnplayed = { onAction(HomeAction.OnMarkUnplayed(it)) },
                            onToggleFavorite = { onAction(HomeAction.OnToggleFavorite(it)) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
                items(state.views, key = { it.id }) { view ->
                    HomeView(
                        view = view,
                        itemsPadding = itemsPadding,
                        onAction = onAction,
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = bannerVisible,
            modifier =
                Modifier.align(androidx.compose.ui.Alignment.TopCenter)
                    .padding(top = contentPaddingTop),
        ) {
            Surface(
                modifier = Modifier.padding(horizontal = paddingStart).fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = "Setting up your library. This may take a minute the first time.",
                    modifier = Modifier.padding(MaterialTheme.spacings.medium),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }

    HomeHeader(
        serverName = state.server?.name ?: "",
        serverCaption = state.serverCaption,
        isLoading = spinnerVisible,
        isError = state.error != null,
        onServerClick = { showServerSelectionBottomSheet = true },
        onErrorClick = { onAction(HomeAction.OnRetryClick) },
        onRetryClick = { onAction(HomeAction.OnRetryClick) },
        onLoadingClick = { showLoadStatus = true },
        onSearchClick = { onAction(HomeAction.OnSearchClick) },
        onUserClick = { onAction(HomeAction.OnSettingsClick) },
        modifier = Modifier.padding(start = paddingStart, top = paddingTop, end = paddingEnd),
        userName = state.userName,
        userId = state.userId,
    )

    if (showLoadStatus) {
        AlertDialog(
            onDismissRequest = { showLoadStatus = false },
            title = { Text("Loading") },
            text = {
                Text(
                    dev.jdtech.jellyfin.betterfin.status.LoadStatusText.lines(
                            loadStatus,
                            System.currentTimeMillis(),
                        )
                        .joinToString("\n"),
                )
            },
            confirmButton = {
                TextButton(onClick = { showLoadStatus = false }) { Text("Close") }
            },
        )
    }

    pendingRemove?.let { (item, nextUp) ->
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(stringResource(CoreR.string.remove_from_continue_watching_title)) },
            text = { Text(stringResource(CoreR.string.remove_from_continue_watching_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAction(HomeAction.OnRemoveFromContinueWatching(item))
                        if (nextUp) {
                            onAction(HomeAction.OnRemoveFromNextUp(item))
                        }
                        pendingRemove = null
                    },
                ) {
                    Text(stringResource(CoreR.string.remove_from_continue_watching))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    if (showServerSelectionBottomSheet) {
        ServerSelectionBottomSheet(
            currentServerId = state.server?.id ?: "",
            onUpdate = {
                onAction(HomeAction.OnRetryClick)
                scope
                    .launch { showServerSelectionSheetState.hide() }
                    .invokeOnCompletion {
                        if (!showServerSelectionSheetState.isVisible) {
                            showServerSelectionBottomSheet = false
                        }
                    }
            },
            onManage = {
                onAction(HomeAction.OnManageServers)
                scope.launch { showServerSelectionSheetState.hide() }
            },
            onDismissRequest = { showServerSelectionBottomSheet = false },
            sheetState = showServerSelectionSheetState,
        )
    }
}

@PreviewScreenSizes
@Composable
private fun HomeScreenLayoutPreview() {
    FindroidTheme {
        HomeScreenLayout(
            state =
                HomeState(
                    server = dummyServer,
                    suggestionsSection = dummyHomeSuggestions,
                    resumeSection = dummyHomeSection,
                    views = listOf(dummyHomeView),
                    error = Exception("Failed to load data"),
                ),
            onAction = {},
        )
    }
}
