package tv.oboy.app.features.player

import android.app.Application
import android.content.Context
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.details.MetaScreenSettingsStorage
import tv.oboy.app.features.streams.StreamAutoPlayMode
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PlaybackDefaultsTest {
    @BeforeTest
    fun initialize() {
        val context = RuntimeEnvironment.getApplication()
        listOf("oboy_player_settings", "oboy_meta_screen_settings").forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        PlayerSettingsStorage.initialize(context)
        MetaScreenSettingsStorage.initialize(context)
        clearState()
    }

    @AfterTest
    fun clearState() {
        PlayerSettingsRepository.clearLocalState()
        MetaScreenSettingsRepository.clearLocalState()
    }

    @Test
    fun firstSourcePlaysByItselfUntilManualSelectionIsChosen() {
        PlayerSettingsRepository.ensureLoaded()
        assertEquals(StreamAutoPlayMode.FIRST_STREAM, PlayerSettingsRepository.uiState.value.streamAutoPlayMode)

        PlayerSettingsRepository.setStreamAutoPlayMode(StreamAutoPlayMode.MANUAL)
        PlayerSettingsRepository.onProfileChanged()

        assertEquals(StreamAutoPlayMode.MANUAL, PlayerSettingsRepository.uiState.value.streamAutoPlayMode)
    }

    @Test
    fun heroTrailerPlaysByDefaultAndStaysOffOnceTurnedOff() {
        MetaScreenSettingsRepository.ensureLoaded()
        assertTrue(MetaScreenSettingsRepository.uiState.value.heroTrailerPlayback)

        MetaScreenSettingsRepository.setHeroTrailerPlayback(false)
        MetaScreenSettingsRepository.onProfileChanged()

        assertFalse(MetaScreenSettingsRepository.uiState.value.heroTrailerPlayback)
    }
}
