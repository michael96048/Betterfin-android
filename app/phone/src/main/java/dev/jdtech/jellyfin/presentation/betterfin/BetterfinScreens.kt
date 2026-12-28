package dev.jdtech.jellyfin.presentation.betterfin

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
    val voiceLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result
            ->
            if (result.resultCode == Activity.RESULT_OK) {
                val spoken =
                    result.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                if (!spoken.isNullOrBlank()) message = spoken
            }
        }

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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { type = "bug" }) { Text("Problem") }
                OutlinedButton(onClick = { type = "feature" }) { Text("Feature") }
            }
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                modifier = Modifier.fillMaxWidth().height(160.dp),
                label = { Text("Message") },
            )
            OutlinedButton(
                onClick = {
                    val intent =
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                            )
                        }
                    voiceLauncher.launch(intent)
                },
            ) {
                Text(stringResource(CoreR.string.voice_search))
            }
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
                        Toast.makeText(
                                context,
                                if (ok) "Feedback sent" else "Unable to send feedback",
                                Toast.LENGTH_LONG,
                            )
                            .show()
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
fun HomeRowsScreen(localStore: BetterfinLocalStore, navigateBack: () -> Unit) {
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
    onShuffle: (List<java.util.UUID>) -> Unit,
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
                Column {
                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(CoreR.string.shuffle_shows_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val queue = service.buildPlaylistShuffleQueue(playlist.id)
                                    onShuffle(queue.map { it.id })
                                }
                            },
                        ) {
                            Text(stringResource(CoreR.string.shuffle_shows))
                        }
                        OutlinedButton(
                            onClick = { scope.launch { service.pinPlaylist(playlist.id) } },
                        ) {
                            Text(stringResource(CoreR.string.pin_to_home))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}
