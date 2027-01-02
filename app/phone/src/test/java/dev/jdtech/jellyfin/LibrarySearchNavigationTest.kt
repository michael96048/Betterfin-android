package dev.jdtech.jellyfin

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.paging.PagingData
import dev.jdtech.jellyfin.betterfin.search.SearchScope
import dev.jdtech.jellyfin.film.presentation.library.LibraryState
import dev.jdtech.jellyfin.models.CollectionType
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.presentation.film.LibraryScreenLayout
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w411dp-h891dp")
class LibrarySearchNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun tvLibrarySearchOpensSeriesScopedSearch() {
        openScopedSearch(CollectionType.TvShows, "Search TV Shows")
    }

    @Test
    fun movieLibrarySearchOpensMovieScopedSearch() {
        openScopedSearch(CollectionType.Movies, "Search Movies")
    }

    private fun openScopedSearch(libraryType: CollectionType, expectedTitle: String) {
        SearchScope.set(SearchScope.Kind.ALL)
        composeRule.setContent {
            FindroidTheme { LibrarySearchHost(libraryType) }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library-search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scoped-search").assertExists()
        assertEquals(expectedTitle, SearchScope.title())
    }
}

@Composable
private fun LibrarySearchHost(libraryType: CollectionType) {
    val navigationState =
        rememberNavigationState(
            startRoute = HomeRoute,
            topLevelRoutes = setOf(HomeRoute, MediaRoute),
        )
    val navigator = Navigator(navigationState)
    val openedLibrary =
        androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (!openedLibrary.value) {
        openedLibrary.value = true
        navigator.navigate(
            LibraryRoute(
                libraryId = "11111111-1111-1111-1111-111111111111",
                libraryName = if (libraryType == CollectionType.TvShows) "TV Shows" else "Movies",
                libraryType = libraryType,
            ),
        )
    }
    val items = flowOf(PagingData.from(emptyList<FindroidItem>()))
    NavDisplay(
        backStack = navigationState.currentBackStack(),
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator<NavKey>(),
            ),
        entryProvider =
            entryProvider {
                entry<HomeRoute> { Text("Home") }
                entry<LibraryRoute> { route ->
                    LibraryScreenLayout(
                        libraryName = route.libraryName,
                        libraryType = route.libraryType,
                        state = LibraryState(items = items),
                        onSearchClick = {
                            SearchScope.set(SearchScope.forLibrary(route.libraryType))
                            navigator.navigate(MediaRoute)
                        },
                        onAction = {},
                    )
                }
                entry<MediaRoute> {
                    Text(SearchScope.title(), modifier = Modifier.testTag("scoped-search"))
                }
            },
    )
}
