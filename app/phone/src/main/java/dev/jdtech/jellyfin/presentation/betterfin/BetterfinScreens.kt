package dev.jdtech.jellyfin.presentation.betterfin

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.BuildConfig
import dev.jdtech.jellyfin.betterfin.BetterfinConstants
import dev.jdtech.jellyfin.betterfin.BetterfinLibraryService
import dev.jdtech.jellyfin.betterfin.api.BetterfinApiClient
import dev.jdtech.jellyfin.betterfin.home.HomeRowCatalog
import dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore
import dev.jdtech.jellyfin.betterfin.trial.TrialAccess
import dev.jdtech.jellyfin.betterfin.trial.UnlockCode
import dev.jdtech.jellyfin.core.R as CoreR
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(
    api: BetterfinApiClient,
    localStore: BetterfinLocalStore,
    navigateBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf("bug") }
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreR.string.feedback)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            painterResource(CoreR.drawable.ic_arrow_left),
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier.fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(CoreR.string.feedback_privacy))
            if (sent) {
                androidx.compose.material3.Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors =
                        androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                ) {
                    Text(
                        text = stringResource(CoreR.string.feedback_sent_thanks),
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = type == "bug",
                    onClick = { type = "bug" },
                    label = { Text("Problem") },
                    leadingIcon =
                        if (type == "bug") {
                            {
                                Icon(
                                    painterResource(CoreR.drawable.ic_check),
                                    contentDescription = null,
                                )
                            }
                        } else {
                            null
                        },
                )
                FilterChip(
                    selected = type == "feature",
                    onClick = { type = "feature" },
                    label = { Text("Feature") },
                    leadingIcon =
                        if (type == "feature") {
                            {
                                Icon(
                                    painterResource(CoreR.drawable.ic_check),
                                    contentDescription = null,
                                )
                            }
                        } else {
                            null
                        },
                )
            }
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                label = { Text("Message") },
            )
            localStore.lastCrashSummary()?.let { crash ->
                Text("Last crash: $crash", style = MaterialTheme.typography.bodySmall)
            }
            Button(
                enabled = message.isNotBlank() && !sending,
                onClick = {
                    sending = true
                    scope.launch {
                        val payload =
                            JSONObject()
                                .put("type", type)
                                .put("platform", BetterfinConstants.PLATFORM)
                                .put("message", message.trim())
                                .put("version", BetterfinConstants.VERSION_NAME)
                                .put("appVersion", "v${BuildConfig.VERSION_NAME}")
                        localStore.lastCrashSummary()?.let { payload.put("errorCode", it.take(80)) }
                        val ok = api.submitFeedback(payload)
                        sending = false
                        if (ok) {
                            message = ""
                            sent = true
                        } else {
                            Toast.makeText(context, "Unable to send feedback", Toast.LENGTH_LONG)
                                .show()
                        }
                    }
                },
            ) {
                Text("Send")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeRowsScreen(
    localStore: BetterfinLocalStore,
    navigateBack: () -> Unit,
    onRebuildSearchCache: (() -> Unit)? = null,
) {
    var rows by remember { mutableStateOf(localStore.homeRows()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreR.string.customize_home_rows)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            painterResource(CoreR.drawable.ic_arrow_left),
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(row.id.replace('_', ' '))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                rows = HomeRowCatalog.move(rows, row.id, -1)
                                localStore.setHomeRows(rows)
                            },
                        ) {
                            Text("↑")
                        }
                        IconButton(
                            onClick = {
                                rows = HomeRowCatalog.move(rows, row.id, 1)
                                localStore.setHomeRows(rows)
                            },
                        ) {
                            Text("↓")
                        }
                        Switch(
                            checked = row.visible,
                            onCheckedChange = { visible ->
                                rows = rows.map {
                                    if (it.id == row.id) it.copy(visible = visible) else it
                                }
                                localStore.setHomeRows(rows)
                            },
                        )
                    }
                }
            }
            onRebuildSearchCache?.let { rebuild ->
                Spacer(Modifier.height(16.dp))
                Button(onClick = rebuild) {
                    Text(stringResource(CoreR.string.rebuild_search_cache))
                }
                Text(
                    stringResource(CoreR.string.rebuild_search_cache_summary),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnlockScreen(
    api: BetterfinApiClient,
    localStore: BetterfinLocalStore,
    access: TrialAccess,
    onUnlocked: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(access) }

    LaunchedEffect(true) {
        localStore.firstLaunchEpochMs()
        if (localStore.isLocallyUnlocked()) {
            status = TrialAccess.Unlocked
            onUnlocked()
            return@LaunchedEffect
        }
        val remote = api.trialStatus(localStore.deviceHash(), "v${BetterfinConstants.VERSION_NAME}")
        status =
            when {
                remote?.unlocked == true || remote?.status == "unlocked" -> {
                    localStore.markUnlocked()
                    TrialAccess.Unlocked
                }
                remote?.status == "trial_expired" -> TrialAccess.Expired
                remote != null ->
                    TrialAccess.Active(remote.daysRemaining ?: localStore.localDaysRemaining())
                localStore.localTrialActive() -> TrialAccess.Active(localStore.localDaysRemaining())
                else -> TrialAccess.Expired
            }
        if (status is TrialAccess.Unlocked || status is TrialAccess.Active) onUnlocked()
    }

    if (status is TrialAccess.Unlocked || status is TrialAccess.Active) return

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(CoreR.string.unlock_betterfin)) }) },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(CoreR.string.trial_expired))
            Text("Google Play Billing unlock is reserved for v1.0.0.")
            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text(stringResource(CoreR.string.friends_family_code)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = {
                    scope.launch {
                        val normalized = UnlockCode.normalize(code)
                        if (!UnlockCode.isWellFormed(normalized)) {
                            Toast.makeText(
                                    context,
                                    "Enter a code like BF-XXXX-XXXX",
                                    Toast.LENGTH_LONG,
                                )
                                .show()
                            return@launch
                        }
                        val result = api.redeem(localStore.deviceHash(), normalized)
                        if (result.ok) {
                            localStore.markUnlocked()
                            onUnlocked()
                        } else {
                            Toast.makeText(
                                    context,
                                    result.message ?: "Unable to redeem code",
                                    Toast.LENGTH_LONG,
                                )
                                .show()
                        }
                    }
                },
            ) {
                Text(stringResource(CoreR.string.redeem_code))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    service: BetterfinLibraryService,
    onShuffle: (java.util.UUID, List<java.util.UUID>) -> Unit,
    navigateBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var playlists by remember {
        mutableStateOf(emptyList<dev.jdtech.jellyfin.betterfin.BetterfinPlaylist>())
    }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(true) { playlists = service.listPlaylists() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreR.string.playlists)) },
                navigationIcon = {
                    IconButton(onClick = navigateBack) {
                        Icon(
                            painterResource(CoreR.drawable.ic_arrow_left),
                            contentDescription = null,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("New playlist") },
            )
            Button(
                onClick = {
                    scope.launch {
                        service.createPlaylist(name.ifBlank { "Show playlist" })
                        playlists = service.listPlaylists()
                    }
                },
            ) {
                Text("Create")
            }
            playlists.forEach { playlist ->
                PlaylistCard(
                    playlist = playlist,
                    service = service,
                    onShuffle = onShuffle,
                )
            }
        }
    }
}

@Composable
private fun PlaylistCard(
    playlist: dev.jdtech.jellyfin.betterfin.BetterfinPlaylist,
    service: BetterfinLibraryService,
    onShuffle: (java.util.UUID, List<java.util.UUID>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var posterUrls by remember(playlist.id) { mutableStateOf(emptyList<String>()) }
    var postersLoaded by remember(playlist.id) { mutableStateOf(false) }
    LaunchedEffect(playlist.id) {
        posterUrls = service.playlistPosterUrls(playlist.id)
        postersLoaded = true
    }
    Column {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (postersLoaded) {
                PlaylistCollage(posterUrls)
            } else {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.size(width = 72.dp, height = 108.dp),
                )
            }
            Text(playlist.name, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            stringResource(CoreR.string.shuffle_shows_subtitle),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        val queue = service.buildPlaylistShuffleQueue(playlist.id)
                        onShuffle(playlist.id, queue.map { it.id })
                    }
                },
            ) {
                Text(stringResource(CoreR.string.shuffle_shows))
            }
            OutlinedButton(onClick = { scope.launch { service.pinPlaylist(playlist.id) } }) {
                Text(stringResource(CoreR.string.pin_to_home))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
