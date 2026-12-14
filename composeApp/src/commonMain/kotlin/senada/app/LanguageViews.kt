package senada.app

import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import senada.app.settings.SettingsGroup
import senada.app.settings.SettingsRadioRow
import senada.resources.Res
import senada.resources.language_english_hint
import senada.resources.language_indonesian_hint
import senada.resources.language_section_description

@Composable
internal fun LanguageSection(preferences: AppearancePreferences) {
    val settings = preferences.settings ?: Appearance()
    val current = settings.language
    val enabled = preferences.settings != null

    SettingsGroup(
        footer = appString(Res.string.language_section_description),
        modifier = Modifier.selectableGroup(),
    ) {
        for (option in AppLanguage.entries) {
            val hint = when (option) {
                AppLanguage.English -> appString(Res.string.language_english_hint)
                AppLanguage.Indonesian -> appString(Res.string.language_indonesian_hint)
            }
            SettingsRadioRow(
                title = option.nativeName,
                description = hint,
                selected = option == current,
                enabled = enabled,
                onSelect = { preferences.selectLanguage(option) },
            )
        }
    }
}
