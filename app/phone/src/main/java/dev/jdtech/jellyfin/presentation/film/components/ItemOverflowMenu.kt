package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import dev.jdtech.jellyfin.core.R
import dev.jdtech.jellyfin.models.FindroidItem

@Composable
fun ItemOverflowMenu(
    item: FindroidItem,
    onMarkPlayed: (() -> Unit)? = null,
    onMarkUnplayed: (() -> Unit)? = null,
    onRemoveFromContinueWatching: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (onRemoveFromContinueWatching != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.remove_from_continue_watching)) },
                    onClick = {
                        menuOpen = false
                        confirmRemove = true
                    },
                )
            }
            if (!item.played && onMarkPlayed != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkPlayed()
                    },
                )
            }
            if (item.played && onMarkUnplayed != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.unmark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkUnplayed()
                    },
                )
            }
            if (!item.played && onMarkUnplayed != null && onMarkPlayed == null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.unmark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkUnplayed()
                    },
                )
            }
            if (item.played && onMarkPlayed != null && onMarkUnplayed == null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkPlayed()
                    },
                )
            }
            if (onMarkPlayed != null && onMarkUnplayed != null) {
                if (item.played) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.mark_as_played)) },
                        onClick = {
                            menuOpen = false
                            onMarkPlayed()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.unmark_as_played)) },
                        onClick = {
                            menuOpen = false
                            onMarkUnplayed()
                        },
                    )
                }
            }
        }
    }
    if (confirmRemove && onRemoveFromContinueWatching != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(stringResource(R.string.remove_from_continue_watching_title)) },
            text = { Text(stringResource(R.string.remove_from_continue_watching_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemove = false
                        onRemoveFromContinueWatching()
                    },
                ) {
                    Text(stringResource(R.string.remove_from_continue_watching))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
