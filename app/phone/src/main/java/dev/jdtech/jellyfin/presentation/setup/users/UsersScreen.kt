package dev.jdtech.jellyfin.presentation.setup.users

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.betterfin.profile.ProfilePinHasher
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.presentation.betterfin.BetterfinViewModel
import dev.jdtech.jellyfin.presentation.setup.components.RootLayout
import dev.jdtech.jellyfin.presentation.setup.components.UserItem
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.setup.R as SetupR
import dev.jdtech.jellyfin.setup.presentation.users.UsersAction
import dev.jdtech.jellyfin.setup.presentation.users.UsersEvent
import dev.jdtech.jellyfin.setup.presentation.users.UsersState
import dev.jdtech.jellyfin.setup.presentation.users.UsersViewModel
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import java.util.UUID

@Composable
fun UsersScreen(
    navigateToHome: () -> Unit,
    navigateToLogin: (String) -> Unit,
    onChangeServerClick: () -> Unit,
    onAddClick: () -> Unit,
    onBackClick: () -> Unit,
    onPublicUserClick: (String) -> Unit,
    showBack: Boolean = true,
    viewModel: UsersViewModel = hiltViewModel(),
    betterfinViewModel: BetterfinViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LaunchedEffect(true) { viewModel.loadUsers() }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is UsersEvent.NavigateToHome -> navigateToHome()
            is UsersEvent.NavigateToLogin -> navigateToLogin(event.username)
        }
    }

    UsersScreenLayout(
        state = state,
        showBack = showBack,
        pinStore = betterfinViewModel.localStore,
        onAction = { action ->
            when (action) {
                is UsersAction.OnChangeServerClick -> onChangeServerClick()
                is UsersAction.OnAddClick -> onAddClick()
                is UsersAction.OnBackClick -> onBackClick()
                is UsersAction.OnPublicUserClick -> onPublicUserClick(action.username)
                else -> Unit
            }
            viewModel.onAction(action)
        },
    )
}

@Composable
private fun UsersScreenLayout(
    state: UsersState,
    showBack: Boolean = true,
    pinStore: dev.jdtech.jellyfin.betterfin.prefs.BetterfinLocalStore? = null,
    onAction: (UsersAction) -> Unit,
) {
    var openDeleteDialog by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<User?>(null) }
    var pinUser by remember { mutableStateOf<User?>(null) }
    var pin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    RootLayout {
        Column(
            modifier =
                Modifier.padding(horizontal = 24.dp)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .align(Alignment.Center),
        ) {
            Spacer(modifier = Modifier.weight(0.2f))
            Image(
                painter = painterResource(id = CoreR.drawable.ic_banner),
                contentDescription = null,
                modifier = Modifier.width(250.dp).align(Alignment.CenterHorizontally),
            )
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = stringResource(CoreR.string.who_is_watching),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(SetupR.string.server_subtitle, state.serverName ?: ""),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(24.dp))
            if (state.users.isEmpty() && state.publicUsers.isEmpty()) {
                Text(
                    text = stringResource(SetupR.string.users_no_users),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) {
                    items(state.users) { user ->
                        UserItem(
                            name = user.name,
                            userId = user.id,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (pinStore?.hasPin(user.id.toString()) == true) {
                                    pinUser = user
                                    pin = ""
                                    pinError = false
                                } else {
                                    onAction(UsersAction.OnUserClick(userId = user.id))
                                }
                            },
                            onLongClick = {
                                selectedUser = user
                                openDeleteDialog = true
                            },
                        )
                    }
                    // Who's watching shows only accounts previously signed in on this device.
                }
            }
        }
        if (showBack) {
            IconButton(
                onClick = { onAction(UsersAction.OnBackClick) },
                modifier = Modifier.padding(start = 8.dp),
            ) {
                Icon(
                    painter = painterResource(CoreR.drawable.ic_arrow_left),
                    contentDescription = null,
                )
            }
        }
        TextButton(
            onClick = { onAction(UsersAction.OnSignOut) },
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 56.dp),
        ) {
            Text(text = "Sign out")
        }
        IconButton(
            onClick = { onAction(UsersAction.OnChangeServerClick) },
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 8.dp),
        ) {
            Icon(painter = painterResource(CoreR.drawable.ic_server), contentDescription = null)
        }
        ExtendedFloatingActionButton(
            onClick = { onAction(UsersAction.OnAddClick) },
            icon = { Icon(painterResource(CoreR.drawable.ic_plus), contentDescription = null) },
            text = { Text(text = stringResource(CoreR.string.add_profile)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
        )

        if (pinUser != null) {
            AlertDialog(
                onDismissRequest = { pinUser = null },
                title = { Text(stringResource(CoreR.string.enter_pin)) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { if (it.length <= 4) pin = it.filter(Char::isDigit) },
                            label = { Text(stringResource(CoreR.string.enter_pin)) },
                        )
                        if (pinError) {
                            Text("Incorrect PIN")
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val user = pinUser ?: return@TextButton
                            if (pinStore?.pinMatches(user.id.toString(), pin) == true) {
                                pinUser = null
                                onAction(UsersAction.OnUserClick(user.id))
                            } else {
                                pinError = true
                            }
                        },
                    ) {
                        Text(stringResource(SetupR.string.confirm))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            val user = pinUser ?: return@TextButton
                            if (ProfilePinHasher.isValidPin(pin)) {
                                pinStore?.setPin(user.id.toString(), pin)
                            } else {
                                pinStore?.setPin(user.id.toString(), null)
                            }
                            pinUser = null
                        },
                    ) {
                        Text(stringResource(CoreR.string.set_pin))
                    }
                },
            )
        }
        if (openDeleteDialog && selectedUser != null) {
            AlertDialog(
                title = { Text(text = stringResource(SetupR.string.remove_user_dialog)) },
                text = {
                    Text(
                        text =
                            stringResource(
                                SetupR.string.remove_user_dialog_text,
                                selectedUser!!.name,
                            ),
                    )
                },
                onDismissRequest = { openDeleteDialog = false },
                confirmButton = {
                    TextButton(
                        onClick = {
                            openDeleteDialog = false
                            onAction(UsersAction.OnDeleteUser(selectedUser!!.id))
                        },
                    ) {
                        Text(text = stringResource(SetupR.string.confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { openDeleteDialog = false }) {
                        Text(text = stringResource(SetupR.string.cancel))
                    }
                },
            )
        }
    }
}

@PreviewScreenSizes
@Composable
private fun UsersScreenLayoutPreview() {
    FindroidTheme {
        UsersScreenLayout(
            state =
                UsersState(
                    users = listOf(User(id = UUID.randomUUID(), name = "Bob", serverId = "")),
                    publicUsers =
                        listOf(User(id = UUID.randomUUID(), name = "Alice", serverId = "")),
                ),
            onAction = {},
        )
    }
}
