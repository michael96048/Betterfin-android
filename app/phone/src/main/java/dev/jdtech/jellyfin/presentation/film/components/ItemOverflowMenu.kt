package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.R
import dev.jdtech.jellyfin.models.FindroidItem

@Composable
fun ItemOverflowMenu(
    item: FindroidItem,
    onMarkPlayed: (() -> Unit)? = null,
    onMarkUnplayed: (() -> Unit)? = null,
    onRemoveFromContinueWatching: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    large: Boolean = false,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val buttonSize = if (large) 72.dp else 48.dp
    val iconSize = if (large) 36.dp else 24.dp
    Box {
        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(buttonSize)) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.more_options),
                modifier = Modifier.size(iconSize),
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
            if (onMarkPlayed != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.mark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkPlayed()
                    },
                )
            }
            if (onMarkUnplayed != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.unmark_as_played)) },
                    onClick = {
                        menuOpen = false
                        onMarkUnplayed()
                    },
                )
            }
            if (
                onToggleFavorite != null &&
                    dev.jdtech.jellyfin.betterfin.favorite.FavoriteAction.supported(item)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (item.favorite) {
                                    R.string.remove_from_favorites
                                } else {
                                    R.string.add_to_favorites
                                },
                            ),
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onToggleFavorite()
                    },
                )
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
