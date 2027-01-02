package dev.jdtech.jellyfin

import android.app.Application
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.film.components.HomeHeader
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.LocalOfflineMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp")
class HomeHeaderLayoutTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun serverPillWidthStaysFixedWithJinksCaption() {
        var loading by mutableStateOf(true)
        composeRule.setContent {
            FindroidTheme {
                CompositionLocalProvider(LocalOfflineMode provides false) {
                    HomeHeader(
                        serverName = "Betterfin Test Server",
                        serverCaption = "Jinks",
                        isLoading = loading,
                        isError = false,
                        onServerClick = {},
                        onErrorClick = {},
                        onRetryClick = {},
                        onSearchClick = {},
                        onUserClick = {},
                        userName = "Tester",
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val loadingPill = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot()
        val loadingRow =
            composeRule
                .onNodeWithTag("server-pill-row", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val loadingCaption =
            composeRule
                .onNodeWithTag("server-caption", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val loadingSlot =
            composeRule
                .onNodeWithTag("loading-slot", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        composeRule.runOnIdle { loading = false }
        composeRule.waitForIdle()
        val settledPill = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot()
        val settledRow =
            composeRule
                .onNodeWithTag("server-pill-row", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val settledCaption =
            composeRule
                .onNodeWithTag("server-caption", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val settledSlot =
            composeRule
                .onNodeWithTag("loading-slot", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertEquals(loadingPill.width.value, settledPill.width.value, 0.5f)
        assertEquals(loadingRow.width.value, settledRow.width.value, 0.5f)
        assertEquals(loadingSlot.width.value, settledSlot.width.value, 0.5f)
        assertEquals(56f, settledSlot.width.value, 0.5f)
    }

    @Test
    fun serverPillMatches0923InLoadingAndSettledStates() {
        var loading by mutableStateOf(true)
        var caption by mutableStateOf("")
        composeRule.setContent {
            FindroidTheme {
                CompositionLocalProvider(LocalOfflineMode provides false) {
                    Column {
                        HomeHeader(
                            serverName = "Jellyfin",
                            serverCaption = caption,
                            isLoading = loading,
                            isError = false,
                            onServerClick = {},
                            onErrorClick = {},
                            onRetryClick = {},
                            onSearchClick = {},
                            onUserClick = {},
                        )
                        Reference0923Header(isLoading = loading)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val referenceLoadingWidth =
            composeRule.onNodeWithTag("reference-pill").getUnclippedBoundsInRoot().width
        assertMatchesReference(loading = true)

        composeRule.runOnIdle {
            loading = false
            caption = "Jinks"
        }
        composeRule.waitForIdle()
        val referenceSettledWidth =
            composeRule.onNodeWithTag("reference-pill").getUnclippedBoundsInRoot().width
        assertMatchesReference(loading = false)
        assertEquals(referenceLoadingWidth.value, referenceSettledWidth.value, 0.5f)

        val captionBounds =
            composeRule
                .onNodeWithTag("server-caption", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val finBounds =
            composeRule
                .onNodeWithTag("server-fin", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertTrue(
            "caption must sit fully above the fin",
            captionBounds.bottom.value <= finBounds.top.value + 0.5f,
        )
    }

    private fun assertMatchesReference(loading: Boolean) {
        val currentPill = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot()
        val referencePill = composeRule.onNodeWithTag("reference-pill").getUnclippedBoundsInRoot()
        val currentFin =
            composeRule
                .onNodeWithTag("server-fin", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val referenceFin =
            composeRule
                .onNodeWithTag("reference-fin", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        assertEquals(
            "pill width loading=$loading",
            referencePill.width.value,
            currentPill.width.value,
            0.5f,
        )
        val currentFinOffset = currentFin.top.value - currentPill.top.value
        val referenceFinOffset = referenceFin.top.value - referencePill.top.value
        assertEquals(
            "fin y-offset loading=$loading",
            referenceFinOffset,
            currentFinOffset,
            0.5f,
        )
    }
}

@Composable
private fun Reference0923Header(isLoading: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            onClick = {},
            modifier = Modifier.fillMaxHeight().weight(1f, fill = false).testTag("reference-pill"),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = MaterialTheme.spacings.medium),
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(CoreR.drawable.ic_logo),
                    contentDescription = null,
                    modifier =
                        Modifier.height(28.dp).aspectRatio(256f / 101f).testTag("reference-fin"),
                )
                Text(
                    text = "Jellyfin",
                    maxLines = 1,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.animateContentSize(),
                )
            }
        }
        Spacer(Modifier.width(MaterialTheme.spacings.medium))
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium)) {
            if (isLoading) {
                Surface(
                    onClick = {},
                    modifier = Modifier.fillMaxHeight().aspectRatio(1f),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Box {
                        Box(modifier = Modifier.size(32.dp).align(Alignment.Center)) {
                            CircularProgressIndicator()
                        }
                    }
                }
            }
            Surface(
                onClick = {},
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
    }
}
