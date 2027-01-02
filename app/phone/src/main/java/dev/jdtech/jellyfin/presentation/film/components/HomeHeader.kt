package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.components.UserAvatar
import dev.jdtech.jellyfin.presentation.components.rememberUserPrimaryImageUrl
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.LocalOfflineMode
import java.util.UUID

@Composable
fun HomeHeader(
    serverName: String,
    serverCaption: String = "",
    isLoading: Boolean,
    isError: Boolean,
    onServerClick: () -> Unit,
    onErrorClick: () -> Unit,
    onRetryClick: () -> Unit,
    onSearchClick: () -> Unit,
    onUserClick: () -> Unit,
    modifier: Modifier = Modifier,
    userName: String = "",
    userId: UUID? = null,
    onLoadingClick: () -> Unit = onRetryClick,
) {
    val isOfflineMode = LocalOfflineMode.current

    Row(
        modifier = modifier.fillMaxWidth().height(56.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            onClick = onServerClick,
            modifier = Modifier.fillMaxHeight().weight(1f, fill = false).testTag("server-pill"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            var contentTopPx by remember { mutableStateOf(0) }
            var pillHeightPx by remember { mutableStateOf(0) }
            val density = LocalDensity.current
            Box(modifier = Modifier.onSizeChanged { pillHeightPx = it.height }) {
                Row(
                    modifier = Modifier.padding(horizontal = MaterialTheme.spacings.medium),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.foundation.Image(
                        painter = painterResource(CoreR.drawable.ic_logo),
                        contentDescription = null,
                        modifier =
                            Modifier.height(28.dp).aspectRatio(256f / 101f).onGloballyPositioned {
                                coordinates ->
                                contentTopPx = coordinates.positionInParent().y.toInt()
                            },
                    )
                    Text(
                        text = serverName,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.animateContentSize(),
                    )
                }
                val freeAbovePx =
                    contentTopPx.coerceAtLeast(0).let { top ->
                        if (top > 0) top
                        else
                            ((pillHeightPx - with(density) { 28.dp.roundToPx() }) / 2)
                                .coerceAtLeast(0)
                    }
                if (serverCaption.isNotBlank() && freeAbovePx > 0 && pillHeightPx > 0) {
                    Box(Modifier.matchParentSize()) {
                        PillCaption(
                            text = serverCaption,
                            modifier =
                                Modifier.align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .height(with(density) { freeAbovePx.toDp() }),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.width(MaterialTheme.spacings.medium))

        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium)) {
            AnimatedVisibility(visible = isError, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    onClick = onErrorClick,
                    modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Box {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_alert_circle),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isLoading || isError, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    onClick = if (isLoading) onLoadingClick else onRetryClick,
                    modifier =
                        Modifier.fillMaxHeight().aspectRatio(1f).semantics {
                            contentDescription = "Loading status"
                        },
                    enabled = true,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Box {
                        when {
                            isError && !isLoading -> {
                                Icon(
                                    painter = painterResource(CoreR.drawable.ic_rotate_ccw),
                                    contentDescription = null,
                                    modifier = Modifier.align(Alignment.Center),
                                )
                            }
                            isLoading -> {
                                Box(modifier = Modifier.size(32.dp).align(Alignment.Center)) {
                                    CircularProgressIndicator()
                                }
                            }
                        }
                    }
                }
            }

            if (!isOfflineMode) {
                Surface(
                    onClick = onSearchClick,
                    modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(CoreR.drawable.ic_search),
                            contentDescription = null,
                        )
                    }
                }
            }

            Surface(
                onClick = onUserClick,
                modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    UserAvatar(
                        name = userName,
                        imageUrl = rememberUserPrimaryImageUrl(userId),
                        size = 40.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun PillCaption(text: String, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val maxWidth = constraints.maxWidth
        val maxHeight = constraints.maxHeight
        val maxSize = with(LocalDensity.current) { maxHeight.toSp() }.value.coerceAtLeast(8f)
        var fontSize = maxSize
        val minSize = 8f
        while (fontSize > minSize) {
            val measured =
                measurer.measure(
                    text = text,
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontSize = fontSize.sp,
                            color = color,
                        ),
                    maxLines = 1,
                    softWrap = false,
                )
            if (measured.size.width <= maxWidth && measured.size.height <= maxHeight) break
            fontSize -= 0.5f
        }
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth(),
            color = color,
            fontSize = fontSize.coerceAtLeast(minSize).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            softWrap = false,
        )
    }
}

@Composable
@Preview(showBackground = true)
private fun HomeHeaderLoadingPreview() {
    FindroidTheme {
        HomeHeader(
            serverName = "Jellyfin",
            isLoading = true,
            isError = false,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onSearchClick = {},
            onUserClick = {},
        )
    }
}

@Composable
@Preview(showBackground = true)
private fun HomeHeaderErrorPreview() {
    FindroidTheme {
        HomeHeader(
            serverName = "Jellyfin",
            isLoading = false,
            isError = true,
            onServerClick = {},
            onErrorClick = {},
            onRetryClick = {},
            onSearchClick = {},
            onUserClick = {},
        )
    }
}
