package senada.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.AppearancePreferences
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.glass.GlassSheet
import senada.app.settings.SettingsChoiceRow
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsPreview
import senada.app.settings.SettingsSwitchRow
import senada.resources.Res
import senada.resources.lyrics_alignment_title
import senada.resources.lyrics_font_title
import senada.resources.lyrics_highlight_title
import senada.resources.lyrics_romanization_title
import senada.resources.lyrics_sample_1
import senada.resources.lyrics_sample_2
import senada.resources.lyrics_sample_3
import senada.resources.lyrics_settings_sheet_title
import senada.resources.lyrics_size_title
import senada.resources.lyrics_translation_title
import senada.resources.lyrics_word_effect_title
import senada.resources.preview_lyrics_a11y
import senada.resources.settings_group_highlight
import senada.resources.settings_group_lyric_language
import senada.resources.settings_group_text

internal fun lyricsPreviewSummary(appearance: LyricsAppearance, language: AppLanguage): String =
    AppStrings.get(
        Res.string.preview_lyrics_a11y,
        language,
        appearance.size.label(language),
        appearance.font.label(language),
        appearance.alignment.label(language).lowercase(),
    )

@Composable
internal fun LyricsSettingsSection(preferences: AppearancePreferences) {
    val settings = preferences.settings
    val appearance = settings?.lyricsAppearance ?: LyricsAppearance()
    val enabled = settings != null
    val language = LocalAppLanguage.current

    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsPreview(
            caption = appearance.highlight.label(language),
            summary = lyricsPreviewSummary(appearance, language),
        ) {
            LyricsPreviewSamples(appearance = appearance, language = language)
        }
        LyricsTextGroup(appearance, enabled, language, preferences)
        LyricsHighlightGroup(appearance, enabled, language, preferences)
        SettingsGroup(label = appString(Res.string.settings_group_lyric_language)) {
            SettingsSwitchRow(
                title = appString(Res.string.lyrics_romanization_title),
                checked = appearance.romanization,
                enabled = enabled,
                onChange = { show -> preferences.updateLyricsAppearance { it.copy(romanization = show) } },
            )
            SettingsSwitchRow(
                title = appString(Res.string.lyrics_translation_title),
                checked = appearance.translation,
                enabled = enabled,
                onChange = { show -> preferences.updateLyricsAppearance { it.copy(translation = show) } },
            )
        }
    }
}

@Composable
private fun LyricsPreviewSamples(appearance: LyricsAppearance, language: AppLanguage) {
    val localizedSample = appString(Res.string.lyrics_sample_2)
    val sample = if (appearance.romanization) "리듬을 따라가" else localizedSample
    val translationLanguage = if (language == AppLanguage.English) AppLanguage.Indonesian else AppLanguage.English
    val sampleTranslation = when {
        !appearance.translation -> null
        appearance.romanization -> localizedSample
        else -> AppStrings.get(Res.string.lyrics_sample_2, translationLanguage)
    }
    val timing = if (appearance.highlight == LyricsHighlight.Karaoke) {
        remember(sample) { karaokeTiming(LyricLine(0L, sample), 1_000L) }
    } else {
        null
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LyricsLineText(appString(Res.string.lyrics_sample_1), appearance, LyricLineState.Past, baseSize = 18f)
        LyricsLineText(
            sample,
            appearance,
            LyricLineState.Active,
            baseSize = 18f,
            timing = timing,
            positionMs = remember { mutableLongStateOf(550L) },
            translation = sampleTranslation,
        )
        LyricsLineText(appString(Res.string.lyrics_sample_3), appearance, LyricLineState.Upcoming, baseSize = 18f)
    }
}

@Composable
private fun LyricsTextGroup(
    appearance: LyricsAppearance,
    enabled: Boolean,
    language: AppLanguage,
    preferences: AppearancePreferences,
) {
    SettingsGroup(label = appString(Res.string.settings_group_text)) {
        SettingsChoiceRow(
            title = appString(Res.string.lyrics_size_title),
            options = LyricsSize.entries,
            selected = appearance.size,
            label = { it.label(language) },
            enabled = enabled,
            onSelect = { size -> preferences.updateLyricsAppearance { it.copy(size = size) } },
        )
        SettingsChoiceRow(
            title = appString(Res.string.lyrics_font_title),
            options = LyricsFont.entries,
            selected = appearance.font,
            label = { it.label(language) },
            enabled = enabled,
            onSelect = { font -> preferences.updateLyricsAppearance { it.copy(font = font) } },
        )
        SettingsChoiceRow(
            title = appString(Res.string.lyrics_alignment_title),
            options = LyricsAlignment.entries,
            selected = appearance.alignment,
            label = { it.label(language) },
            enabled = enabled,
            onSelect = { alignment -> preferences.updateLyricsAppearance { it.copy(alignment = alignment) } },
        )
    }
}

@Composable
private fun LyricsHighlightGroup(
    appearance: LyricsAppearance,
    enabled: Boolean,
    language: AppLanguage,
    preferences: AppearancePreferences,
) {
    SettingsGroup(label = appString(Res.string.settings_group_highlight)) {
        SettingsChoiceRow(
            title = appString(Res.string.lyrics_highlight_title),
            options = LyricsHighlight.entries,
            selected = appearance.highlight,
            label = { it.label(language) },
            enabled = enabled,
            onSelect = { highlight -> preferences.updateLyricsAppearance { it.copy(highlight = highlight) } },
        )
        if (appearance.highlight == LyricsHighlight.Karaoke) {
            SettingsChoiceRow(
                title = appString(Res.string.lyrics_word_effect_title),
                options = KaraokeWordEffect.entries,
                selected = appearance.wordEffect,
                label = { it.label(language) },
                enabled = enabled,
                onSelect = { effect -> preferences.updateLyricsAppearance { it.copy(wordEffect = effect) } },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LyricsSettingsSheet(
    preferences: AppearancePreferences,
    onDismiss: () -> Unit,
    /** Shown above the display options, e.g. the lyrics source for the song that is playing. */
    header: (@Composable () -> Unit)? = null,
) {
    GlassSheet(
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        onDismissRequest = onDismiss,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                appString(Res.string.lyrics_settings_sheet_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            header?.invoke()
            LyricsSettingsSection(preferences)
        }
    }
}
