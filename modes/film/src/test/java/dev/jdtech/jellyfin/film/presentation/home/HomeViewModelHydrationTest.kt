package dev.jdtech.jellyfin.film.presentation.home

import dev.jdtech.jellyfin.models.HomeSection
import dev.jdtech.jellyfin.models.UiText
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelHydrationTest {
    @Test
    fun homeViewModelHydrationWithCachedSnapshotsSucceedsWithoutNpe() {
        val continueId = UUID.fromString("11111111-1111-1111-1111-111111111111")
        val recommendedId = UUID.fromString("22222222-2222-2222-2222-222222222222")
        val continueJson =
            """[{"id":"$continueId","type":"Movie","name":"Cached Movie","played":false}]"""
        val recommendedJson =
            """[{"id":"$recommendedId","type":"Series","name":"Cached Show","played":false}]"""

        val hydrated =
            HomeSnapshotHydration.apply(
                state = HomeState(),
                continueJson = continueJson,
                recommendedJson = recommendedJson,
                pendingHiddenIds = emptySet(),
                pendingWatchedIds = emptySet(),
            )

        val continueSection = hydrated.resumeSection?.homeSection
        val recommendedSection = hydrated.recommendedSection?.homeSection
        assertNotNull(continueSection)
        assertNotNull(recommendedSection)
        assertEquals(HomeViewModel.UUID_CONTINUE_WATCHING, continueSection!!.id)
        assertEquals(HomeViewModel.UUID_RECOMMENDED, recommendedSection!!.id)
        assertEquals(continueId, continueSection.items.single().id)
        assertEquals(recommendedId, recommendedSection.items.single().id)
        assertTrue(continueSection.name is UiText.StringResource)
        assertTrue(recommendedSection.name is UiText.StringResource)

        // HomeViewModel.init hydrates through this same path. Constructing HomeSection
        // is the call that crashed when section IDs or labels were still null.
        HomeSection(continueSection.id, continueSection.name, continueSection.items)
        HomeSection(recommendedSection.id, recommendedSection.name, recommendedSection.items)
        assertNotNull(HomeViewModel.UI_TEXT_CONTINUE_WATCHING)
        assertNotNull(HomeViewModel.UI_TEXT_RECOMMENDED)
        assertNotNull(HomeViewModel.UUID_CONTINUE_WATCHING)
        assertNotNull(HomeViewModel.UUID_RECOMMENDED)
    }

    @Test
    fun malformedSnapshotsDoNotThrowDuringHomeViewModelHydration() {
        val hydrated =
            HomeSnapshotHydration.apply(
                state = HomeState(),
                continueJson = "{not-json",
                recommendedJson = "also-bad",
                pendingHiddenIds = emptySet(),
                pendingWatchedIds = emptySet(),
            )
        assertNull(hydrated.resumeSection)
        assertNull(hydrated.recommendedSection)
    }
}
