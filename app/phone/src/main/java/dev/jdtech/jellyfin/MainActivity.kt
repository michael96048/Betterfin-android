package dev.jdtech.jellyfin

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import dev.jdtech.jellyfin.betterfin.trial.TrialAccess
import dev.jdtech.jellyfin.presentation.betterfin.BetterfinViewModel
import dev.jdtech.jellyfin.presentation.betterfin.UnlockScreen
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.utils.LocalOfflineMode
import dev.jdtech.jellyfin.viewmodels.MainViewModel

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()
    private val betterfinViewModel: BetterfinViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()

            FindroidTheme(dynamicColor = state.isDynamicColors) {
                if (!state.isLoading) {
                    var unlocked by remember {
                        mutableStateOf(
                            betterfinViewModel.localStore.isLocallyUnlocked() ||
                                betterfinViewModel.localStore.localTrialActive(),
                        )
                    }
                    CompositionLocalProvider(LocalOfflineMode provides state.isOfflineMode) {
                        if (!unlocked) {
                            UnlockScreen(
                                api = betterfinViewModel.api,
                                localStore = betterfinViewModel.localStore,
                                access = TrialAccess.Expired,
                                onUnlocked = { unlocked = true },
                            )
                        } else {
                            NavigationRoot(
                                hasServers = state.hasServers,
                                hasCurrentServer = state.hasCurrentServer,
                                hasCurrentUser = state.hasCurrentUser,
                            )
                        }
                    }
                }
            }
        }
    }
}
