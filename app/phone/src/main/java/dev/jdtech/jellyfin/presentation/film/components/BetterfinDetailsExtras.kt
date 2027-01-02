package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.jdtech.jellyfin.betterfin.parents.ParentsGuide
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.models.FindroidMovie
import dev.jdtech.jellyfin.models.FindroidShow
import dev.jdtech.jellyfin.presentation.theme.spacings

@Composable
fun BetterfinDetailsExtras(
    movie: FindroidMovie? = null,
    show: FindroidShow? = null,
    lowQuality: Boolean = false,
    onWatchNow: () -> Unit = {},
    onRemindUpgrade: () -> Unit = {},
    onPlayTrailer: ((String) -> Unit)? = null,
    watchLaterSaved: Boolean = false,
    onToggleWatchLater: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val officialRating = movie?.officialRating ?: show?.officialRating
    val criticRating = movie?.criticRating ?: show?.criticRating
    val genres = movie?.genres ?: show?.genres.orEmpty()
    val tags = movie?.tags ?: show?.tags.orEmpty()
    val providerIds = movie?.providerIds ?: show?.providerIds.orEmpty()
    val trailer = movie?.trailer ?: show?.trailer
    val guide = ParentsGuide.explainRating(officialRating)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
    ) {
        if (lowQuality) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(MaterialTheme.spacings.default)) {
                    Text(
                        text = stringResource(CoreR.string.cam_quality_banner),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(MaterialTheme.spacings.small))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                    ) {
                        Button(onClick = onWatchNow) {
                            Text(stringResource(CoreR.string.watch_now))
                        }
                        OutlinedButton(onClick = onRemindUpgrade) {
                            Text(stringResource(CoreR.string.remind_when_upgraded))
                        }
                    }
                }
            }
        }
        trailer?.let { uri ->
            OutlinedButton(onClick = { onPlayTrailer?.invoke(uri) }) {
                Text(stringResource(CoreR.string.play_trailer))
            }
        }
        onToggleWatchLater?.let { toggle ->
            OutlinedButton(onClick = toggle) {
                Text(
                    stringResource(
                        if (watchLaterSaved) CoreR.string.remove_from_watch_later
                        else CoreR.string.save_to_watch_later,
                    ),
                )
            }
        }
        criticRating?.let { rating ->
            Text(
                text = "${stringResource(CoreR.string.rotten_tomatoes)}: ${rating.toInt()}%",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = stringResource(CoreR.string.parents_guide),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(text = officialRating ?: "Not Rated", style = MaterialTheme.typography.bodyMedium)
        Text(text = guide, style = MaterialTheme.typography.bodySmall)
        ParentsGuide.imdbParentalGuideUrl(providerIds)?.let {
            Text(text = it, style = MaterialTheme.typography.bodySmall)
        }
        if (genres.isNotEmpty()) {
            Text(text = genres.joinToString(), style = MaterialTheme.typography.bodySmall)
        }
        if (tags.isNotEmpty()) {
            Text(text = tags.joinToString(), style = MaterialTheme.typography.bodySmall)
        }
    }
}
