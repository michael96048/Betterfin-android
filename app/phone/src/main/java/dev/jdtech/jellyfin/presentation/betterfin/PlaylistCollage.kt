package dev.jdtech.jellyfin.presentation.betterfin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR

@Composable
fun PlaylistCollage(urls: List<String>, modifier: Modifier = Modifier) {
    val posters = urls.filter { it.isNotBlank() }.take(4)
    Box(
        modifier =
            modifier
                .size(width = 72.dp, height = 108.dp)
                .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        when (posters.size) {
            0 ->
                Image(
                    painter = painterResource(CoreR.drawable.ic_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(12.dp).align(Alignment.Center),
                )
            1 -> CollageImage(posters[0], Modifier.fillMaxSize())
            2 ->
                Row(Modifier.fillMaxSize()) {
                    CollageImage(posters[0], Modifier.weight(1f).fillMaxHeight())
                    CollageImage(posters[1], Modifier.weight(1f).fillMaxHeight())
                }
            else ->
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        CollageImage(posters[0], Modifier.weight(1f).fillMaxHeight())
                        CollageImage(
                            posters.getOrElse(1) { posters[0] },
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        CollageImage(
                            posters.getOrElse(2) { posters[0] },
                            Modifier.weight(1f).fillMaxHeight(),
                        )
                        if (posters.size >= 4) {
                            CollageImage(posters[3], Modifier.weight(1f).fillMaxHeight())
                        } else {
                            Box(Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
        }
    }
}

@Composable
private fun CollageImage(url: String, modifier: Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}
