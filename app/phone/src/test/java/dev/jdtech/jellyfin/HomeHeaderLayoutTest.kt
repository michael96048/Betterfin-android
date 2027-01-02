package dev.jdtech.jellyfin

import android.app.Application
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
    fun serverPillWidthStaysFixedAndCaptionDoesNotOverlapTheFin() {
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
                        Surface(
                            onClick = {},
                            modifier = Modifier.height(56.dp).testTag("reference-pill"),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier =
                                    Modifier.padding(horizontal = MaterialTheme.spacings.medium),
                                horizontalArrangement =
                                    Arrangement.spacedBy(MaterialTheme.spacings.small),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Image(
                                    painter = painterResource(CoreR.drawable.ic_logo),
                                    contentDescription = null,
                                    modifier = Modifier.height(28.dp).aspectRatio(256f / 101f),
                                )
                                Text(
                                    text = "Jellyfin",
                                    maxLines = 1,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
        val loadingWidth = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot().width
        val referenceWidth =
            composeRule.onNodeWithTag("reference-pill").getUnclippedBoundsInRoot().width
        assertEquals(referenceWidth.value, loadingWidth.value, 0.5f)

        composeRule.runOnIdle {
            loading = false
            caption = "Jinks"
        }
        composeRule.waitForIdle()
        val settledWidth = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot().width
        assertEquals(loadingWidth.value, settledWidth.value, 0.5f)
        assertEquals(referenceWidth.value, settledWidth.value, 0.5f)

        val captionBounds =
            composeRule
                .onNodeWithTag("server-caption", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val finBounds =
            composeRule
                .onNodeWithTag("server-fin", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
        val overlaps =
            captionBounds.left < finBounds.right &&
                captionBounds.right > finBounds.left &&
                captionBounds.top < finBounds.bottom &&
                captionBounds.bottom > finBounds.top
        assertTrue("caption must sit fully above the fin", !overlaps)
        assertTrue(captionBounds.bottom.value <= finBounds.top.value + 0.5f)
        composeRule.onNodeWithTag("server-caption", useUnmergedTree = true).assertExists()
    }
}
