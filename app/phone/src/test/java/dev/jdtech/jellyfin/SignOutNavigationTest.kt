package dev.jdtech.jellyfin

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import kotlinx.serialization.Serializable
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@Serializable private data object TestHomeRoute : NavKey

@Serializable private data object TestUsersRoute : NavKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SignOutNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun signOutDoesNotReuseUsersRouteAcrossBothGraphs() {
        val signedIn = mutableStateOf(true)
        var failure: Throwable? = null
        try {
            composeRule.setContent {
                val mainDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                        rememberViewModelStoreNavEntryDecorator<NavKey>(),
                    )
                val setupDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                        rememberViewModelStoreNavEntryDecorator<NavKey>(),
                    )
                val mainStack = rememberNavBackStack(TestHomeRoute)
                val setupStack = rememberNavBackStack(TestUsersRoute)
                if (mainStack.none { it == TestUsersRoute }) {
                    mainStack.add(TestUsersRoute)
                }
                if (signedIn.value) {
                    NavDisplay(
                        backStack = mainStack,
                        entryDecorators = mainDecorators,
                        entryProvider =
                            entryProvider {
                                entry<TestHomeRoute> { Text("Home") }
                                entry<TestUsersRoute> { Text("Users") }
                            },
                    )
                } else {
                    NavDisplay(
                        backStack = setupStack,
                        entryDecorators = setupDecorators,
                        entryProvider = entryProvider { entry<TestUsersRoute> { Text("Users") } },
                    )
                }
            }
            composeRule.waitForIdle()
            signedIn.value = false
            composeRule.waitForIdle()
        } catch (error: Throwable) {
            failure = error
        }
        if (failure != null) {
            throw failure
        }
    }
}
