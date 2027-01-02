package dev.jdtech.jellyfin

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import org.junit.Assert.assertTrue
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
        lateinit var navigationState: NavigationState
        composeRule.setContent {
            FindroidTheme {
                navigationState = LibrarySearchHost(libraryType)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library-search").performClick()
        composeRule.waitForIdle()
        assertTrue(navigationState.currentBackStack().last() is ScopedSearchRoute)
        composeRule.onNodeWithTag("media-search-screen").assertExists()
        composeRule.onNodeWithTag("library-search").assertDoesNotExist()
        assertEquals(expectedTitle, SearchScope.title())

        composeRule.runOnIdle { navigationState.currentBackStack().removeLastOrNull() }
        composeRule.waitForIdle()
        assertTrue(navigationState.currentBackStack().last() is LibraryRoute)
        composeRule.onNodeWithTag("library-search").assertExists()
    }
}

@Composable
private fun LibrarySearchHost(libraryType: CollectionType): NavigationState {
    val navigationState =
        rememberNavigationState(
            startRoute = HomeRoute,
            topLevelRoutes = setOf(HomeRoute, MediaRoute),
        )
    val navigator = Navigator(navigationState)
    val openedLibrary = remember { mutableStateOf(false) }
    if (!openedLibrary.value) {
        openedLibrary.value = true
        navigator.navigate(MediaRoute)
        navigator.navigate(
            LibraryRoute(
                libraryId = "11111111-1111-1111-1111-111111111111",
                libraryName = if (libraryType == CollectionType.TvShows) "TV Shows" else "Movies",
                libraryType = libraryType,
            ),
        )
    }
    val items = flowOf(PagingData.from(emptyList<FindroidItem>()))
    val entryDecorators =
        listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        )
    val provider = entryProvider {
        entry<HomeRoute> { Text("Home") }
        entry<MediaRoute> { Text("Media") }
        entry<LibraryRoute> { route ->
            LibraryScreenLayout(
                libraryName = route.libraryName,
                libraryType = route.libraryType,
                state = LibraryState(items = items),
                onSearchClick = {
                    val kind = SearchScope.forLibrary(route.libraryType)
                    SearchScope.set(kind)
                    navigator.push(ScopedSearchRoute(kind.name))
                },
                onAction = {},
            )
        }
        entry<ScopedSearchRoute> {
            Text(SearchScope.title(), modifier = Modifier.testTag("media-search-screen"))
        }
    }
    NavDisplay(
        entries = navigationState.toDecoratedEntries(entryDecorators, provider),
        onBack = { navigator.goBack() },
    )
    return navigationState
}
