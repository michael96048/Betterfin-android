package dev.jdtech.jellyfin

import android.app.Application
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class HomeHeaderLayoutTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun serverPillWidthMatchesThe0923Layout() {
        composeRule.setContent {
            FindroidTheme {
                CompositionLocalProvider(LocalOfflineMode provides false) {
                    androidx.compose.foundation.layout.Column {
                        HomeHeader(
                            serverName = "Jellyfin",
                            serverCaption = "Jinks",
                            isLoading = false,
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
        val currentWidth = composeRule.onNodeWithTag("server-pill").getUnclippedBoundsInRoot().width
        val referenceWidth =
            composeRule.onNodeWithTag("reference-pill").getUnclippedBoundsInRoot().width
        assertEquals(referenceWidth.value, currentWidth.value, 0.5f)
    }
}
