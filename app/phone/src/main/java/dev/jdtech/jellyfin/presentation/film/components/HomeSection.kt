package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.presentation.theme.spacings

@Composable
fun HomeSection(
    section: HomeSection,
    itemsPadding: PaddingValues,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    onRemove: ((FindroidItem) -> Unit)? = null,
    onLongPressRemove: ((FindroidItem) -> Unit)? = null,
    direction: Direction = Direction.HORIZONTAL,
    preferSeriesPoster: Boolean = false,
    onMarkPlayed: ((FindroidItem) -> Unit)? = null,
    onMarkUnplayed: ((FindroidItem) -> Unit)? = null,
    onToggleFavorite: ((FindroidItem) -> Unit)? = null,
) {
    Column(modifier = modifier) {
        Box(modifier = Modifier.fillMaxWidth().height(42.dp).padding(itemsPadding)) {
            Text(
                text = section.name.asString(),
                modifier = Modifier.align(Alignment.CenterStart),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(modifier = Modifier.height(MaterialTheme.spacings.extraSmall))
        LazyRow(
            contentPadding = itemsPadding,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.default),
        ) {
            items(section.items, key = { it.id }) { item ->
                ItemCard(
                    item = item,
                    direction = direction,
                    preferSeriesPoster = preferSeriesPoster,
                    onClick = { onAction(HomeAction.OnItemClick(item)) },
                    onLongClick = onLongPressRemove?.let { remove -> { remove(item) } },
                    onOverflowRemove = onRemove?.let { remove -> { remove(item) } },
                    onMarkPlayed = onMarkPlayed?.let { mark -> { mark(item) } },
                    onMarkUnplayed = onMarkUnplayed?.let { mark -> { mark(item) } },
                    onToggleFavorite = onToggleFavorite?.let { toggle -> { toggle(item) } },
                )
            }
        }
    }
}
