package senada.app.shell

import androidx.compose.foundation.lazy.LazyListScope
import senada.app.AboutSection
import senada.app.AppearancePreferences
import senada.app.AppearanceSection
import senada.app.BackupSection
import senada.app.DeveloperSection
import senada.app.LanguageSection
import senada.app.StorageSection
import senada.app.audiolab.audioLabScreen
import senada.app.audiolab.equalizerScreen
import senada.app.audiolab.soundFxScreen
import senada.app.settings.PlaybackSettingsPage
import senada.app.settings.settingsItem
import senada.audio.AudioEffects
import senada.audio.AudioEffectsController
import senada.library.LibraryRepository
import senada.lyrics.LyricsSettingsSection
import senada.model.Track
import senada.playback.PlaybackController
import senada.playback.PlaybackState
import senada.playback.SleepTimerState
import senada.updater.UpdateController

internal class SettingsRouteDeps(
    val appearance: AppearancePreferences,
    val library: LibraryRepository,
    val playback: PlaybackController,
    val updater: UpdateController,
    val fullAudioEffects: AudioEffectsController?,
    val history: List<Track>,
    val playbackState: PlaybackState,
)

internal class AudioLabRouteDeps(
    val effects: AudioEffects,
    val fullEffects: AudioEffectsController?,
    val loudness: AudioEffectsController?,
    val effectsAvailable: Boolean,
    val saveMobileData: Boolean,
    val sleepTimerState: SleepTimerState,
    val canStopAfterTrack: Boolean,
    val playback: PlaybackController,
    val currentTrack: Track?,
    val previousLabel: String,
    val onBack: () -> Unit,
    val onOpenRoute: (ProfileRoute) -> Unit,
    val onOpenSoundFx: (focusSpeed: Boolean) -> Unit,
    val onOpenNowPlaying: () -> Unit,
)

internal fun LazyListScope.audioLabRoutes(route: ProfileRoute, deps: AudioLabRouteDeps) {
    when (route) {
        ProfileRoute.AudioLab -> audioLabScreen(
            effects = deps.effects,
            effectsAvailable = deps.effectsAvailable,
            saveMobileData = deps.saveMobileData,
            sleepTimerState = deps.sleepTimerState,
            canStopAfterTrack = deps.canStopAfterTrack,
            playback = deps.playback,
            previousLabel = deps.previousLabel,
            onBack = deps.onBack,
            onOpenEqualizer = { deps.onOpenRoute(ProfileRoute.Equalizer) },
            onOpenSoundFx = deps.onOpenSoundFx,
            onOpenPlayback = { deps.onOpenRoute(ProfileRoute.Playback) },
        )
        ProfileRoute.Equalizer -> equalizerScreen(
            effects = deps.effects,
            audioEffects = deps.fullEffects,
            previousLabel = deps.previousLabel,
            onBack = deps.onBack,
        )
        ProfileRoute.SoundFx -> soundFxScreen(
            effects = deps.effects,
            audioEffects = deps.fullEffects,
            loudnessSettings = deps.loudness,
            previousLabel = deps.previousLabel,
            onBack = deps.onBack,
        )
        else -> Unit
    }
}

internal fun LazyListScope.settingsRoutes(route: ProfileRoute, deps: SettingsRouteDeps) {
    when (route) {
        ProfileRoute.Appearance -> settingsItem(key = "settings-appearance") {
            AppearanceSection(deps.appearance, deps.history)
        }
        ProfileRoute.Lyrics -> settingsItem(key = "settings-lyrics") {
            LyricsSettingsSection(deps.appearance)
        }
        ProfileRoute.Language -> settingsItem(key = "settings-language") {
            LanguageSection(deps.appearance)
        }
        ProfileRoute.Playback -> settingsItem(key = "settings-playback") {
            val state = deps.playbackState
            val current = state.currentEntry?.track
            val next = state.queue.adjacentTo(state.audio.selection?.queueEntryId, 1)?.track
            PlaybackSettingsPage(deps.appearance, current = current, next = next)
        }
        ProfileRoute.Backup -> settingsItem(key = "settings-backup") {
            BackupSection(deps.library)
        }
        ProfileRoute.Storage -> settingsItem(key = "settings-storage") {
            StorageSection(deps.playback, deps.library)
        }
        ProfileRoute.Developer -> settingsItem(key = "settings-developer") {
            DeveloperSection(deps.playback, deps.fullAudioEffects)
        }
        ProfileRoute.About -> settingsItem(key = "settings-about") {
            AboutSection(deps.updater)
        }
        ProfileRoute.Stats,
        ProfileRoute.MostPlayed,
        ProfileRoute.AudioLab,
        ProfileRoute.Equalizer,
        ProfileRoute.SoundFx,
        -> Unit
    }
}
