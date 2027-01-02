package dev.jdtech.jellyfin

import android.app.Application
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

@Serializable data object TestHomeRoute : NavKey

@Serializable data object TestUsersRoute : NavKey

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SignOutNavigationTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun separateSaveableStateLetsSignOutShowUsersRoute() {
        val failure = switchFromSignedInUsers()
        if (failure != null) throw failure
    }

    private fun switchFromSignedInUsers(): Throwable? {
        val signedIn = mutableStateOf(true)
        return try {
            composeRule.setContent {
                val mainSaveable = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
                val mainViewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
                val setupSaveable = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
                val setupViewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
                val mainDecorators = listOf(mainSaveable, mainViewModels)
                val setupDecorators = listOf(setupSaveable, setupViewModels)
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
            null
        } catch (error: Throwable) {
            error
        }
    }
}
