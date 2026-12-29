package dev.jdtech.jellyfin.film.presentation.home

import dev.jdtech.jellyfin.betterfin.home.HomeRowSnapshot
import dev.jdtech.jellyfin.models.FindroidItem
import dev.jdtech.jellyfin.models.HomeItem
import dev.jdtech.jellyfin.models.HomeSection
import java.util.UUID

internal object HomeSnapshotHydration {
    fun apply(
        state: HomeState,
        continueJson: String?,
        recommendedJson: String?,
        pendingHiddenIds: Set<UUID>,
        pendingWatchedIds: Set<String>,
    ): HomeState {
        val continueItems =
            HomeRowSnapshot.decode(continueJson).filter {
                it.id !in pendingHiddenIds && it.id.toString().lowercase() !in pendingWatchedIds
            }
        val recommendedItems =
            HomeRowSnapshot.decode(recommendedJson).filter {
                !it.played && it.id.toString().lowercase() !in pendingWatchedIds
            }
        return state.copy(
            resumeSection =
                if (continueItems.isNotEmpty() && state.resumeSection == null) {
                    continueWatchingSection(continueItems)
                } else {
                    state.resumeSection
                },
            recommendedSection =
                if (recommendedItems.isNotEmpty() && state.recommendedSection == null) {
                    recommendedSection(recommendedItems)
                } else {
                    state.recommendedSection
                },
        )
    }

    fun continueWatchingSection(items: List<FindroidItem>): HomeItem.Section {
        return HomeItem.Section(
            HomeSection(
                HomeViewModel.UUID_CONTINUE_WATCHING,
                HomeViewModel.UI_TEXT_CONTINUE_WATCHING,
                items,
            ),
        )
    }

    fun recommendedSection(items: List<FindroidItem>): HomeItem.Section? {
        if (items.isEmpty()) return null
        return HomeItem.Section(
            HomeSection(
                HomeViewModel.UUID_RECOMMENDED,
                HomeViewModel.UI_TEXT_RECOMMENDED,
                items,
            ),
        )
    }
}
