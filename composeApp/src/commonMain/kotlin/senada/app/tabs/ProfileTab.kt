@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package senada.app.tabs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import senada.app.AppLanguage
import senada.app.LocalAppLanguage
import senada.app.SenadaCard
import senada.app.UserProfileController
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.shell.ProfileRoute
import senada.app.shell.SenadaIcons
import senada.app.theme.MonoLabel
import senada.app.versionName
import senada.library.ListenPeriod
import senada.library.ListeningSummary
import senada.model.Track
import senada.resources.Res
import senada.resources.nav_profile
import senada.resources.profile_about_subtitle
import senada.resources.profile_back_to
import senada.resources.profile_developer_subtitle
import senada.resources.profile_search_empty
import senada.resources.profile_search_keyword_a11y
import senada.resources.profile_search_label
import senada.resources.profile_settings_heading
import senada.resources.profile_settings_search_close_a11y
import senada.resources.profile_settings_search_open_a11y
import senada.resources.profile_subtitle_appearance
import senada.resources.profile_subtitle_audiolab
import senada.resources.profile_subtitle_backup
import senada.resources.profile_subtitle_lyrics
import senada.resources.profile_subtitle_playback
import senada.resources.profile_subtitle_storage
import senada.resources.profile_version_label
import senada.resources.route_about

private data class ProfileSetting(
    val route: ProfileRoute,
    val subtitle: String,
    val icon: ImageVector,
    val extraSearchTerms: List<String> = emptyList(),
)

@Composable
private fun profileSettingGroups(): List<List<ProfileSetting>> {
    val language = LocalAppLanguage.current
    return listOf(
        listOf(
            ProfileSetting(ProfileRoute.AudioLab, appString(Res.string.profile_subtitle_audiolab), SenadaIcons.AudioLab),
            ProfileSetting(ProfileRoute.Appearance, appString(Res.string.profile_subtitle_appearance), SenadaIcons.Appearance),
            ProfileSetting(ProfileRoute.Lyrics, appString(Res.string.profile_subtitle_lyrics), SenadaIcons.Lyrics),
            ProfileSetting(ProfileRoute.Playback, appString(Res.string.profile_subtitle_playback), SenadaIcons.PlayOutline),
            ProfileSetting(
                route = ProfileRoute.Language,
                subtitle = language.nativeName,
                icon = SenadaIcons.Language,
                extraSearchTerms = listOf("Language", "Bahasa", "English", "Indonesia"),
            ),
        ),
        listOf(
            ProfileSetting(ProfileRoute.Backup, appString(Res.string.profile_subtitle_backup), SenadaIcons.Backup),
            ProfileSetting(ProfileRoute.Storage, appString(Res.string.profile_subtitle_storage), SenadaIcons.Storage),
        ),
    )
}

@Composable
internal fun ProfileTab(
    controller: UserProfileController,
    photo: Any?,
    summary: ListeningSummary?,
    period: ListenPeriod,
    onPeriod: (ListenPeriod) -> Unit,
    oldestListening: Long?,
    artists: List<ProfileArtistItem>,
    onPlay: (Track) -> Unit,
    onOpen: (ProfileRoute) -> Unit,
    onOpenArtist: (ProfileArtistItem) -> Unit,
    developerUnlocked: Boolean,
    onVersionTap: () -> Unit,
    updateBadge: String? = null,
) {
    val profile by controller.state.collectAsState()
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var scrollToSettings by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val tracks = remember(summary) { profileTopTracks(summary) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ProfileTitleRow(searching = searching) {
            if (searching) { focus.clearFocus(); searching = false; query = "" }
            else { searching = true; query = ""; scrollToSettings++ }
        }
        ProfileIdentityCard(
            profile, photo, oldestListening ?: profile.createdAt, summary, period, onPeriod,
            onEdit = { editing = true }, onOpenStats = { onOpen(ProfileRoute.Stats) },
        )
        if (!profileCardEmpty(summary)) {
            ProfileTopTracks(tracks = tracks, onPlay = onPlay, onSeeAll = { onOpen(ProfileRoute.Stats) })
            ProfileTopArtists(artists = artists, onOpen = onOpenArtist)
        }
        ProfileSettingsSection(searching, query, { query = it }, scrollToSettings, developerUnlocked) { route ->
            focus.clearFocus(); searching = false; query = ""; onOpen(route)
        }
        if (!searching) ProfileVersionSection(developerUnlocked, onVersionTap, onOpen, updateBadge)
    }
    if (editing) EditProfileSheet(controller, photo) { editing = false }
}

@Composable
private fun ProfileTitleRow(searching: Boolean, onToggleSearch: () -> Unit) {
    val gearDescription = appString(
        if (searching) Res.string.profile_settings_search_close_a11y else Res.string.profile_settings_search_open_a11y,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            appString(Res.string.nav_profile),
            modifier = Modifier.weight(1f).padding(end = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                lineHeight = TextUnit.Unspecified,
                letterSpacing = (-0.8).sp,
            ),
        )
        ProfileIconButton(
            icon = SenadaIcons.Gear,
            description = gearDescription,
            background = if (searching) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
            outlined = true,
            onClick = onToggleSearch,
        )
    }
}

@Composable
private fun ProfileSettingsSection(
    searching: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    scrollToSettings: Int,
    developerUnlocked: Boolean,
    onOpen: (ProfileRoute) -> Unit,
) {
    val density = LocalDensity.current
    val bringIntoView = remember { BringIntoViewRequester() }
    var sectionHeightPx by remember { mutableIntStateOf(0) }
    val filtered = filteredProfileSettings(searching, query, developerUnlocked)

    LaunchedEffect(scrollToSettings) {
        if (scrollToSettings > 0) {
            val revealHeight = with(density) { 360.dp.toPx() }
            val targetHeight = if (sectionHeightPx > 0) minOf(sectionHeightPx.toFloat(), revealHeight) else revealHeight
            bringIntoView.bringIntoView(Rect(0f, 0f, 1f, targetHeight))
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(bringIntoView).onSizeChanged { sectionHeightPx = it.height },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            appString(Res.string.profile_settings_heading),
            modifier = Modifier.padding(start = 4.dp, top = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, lineHeight = TextUnit.Unspecified, letterSpacing = (-0.02).em),
        )
        if (searching) {
            val searchKeywordDesc = appString(Res.string.profile_search_keyword_a11y)
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = searchKeywordDesc },
                label = { Text(appString(Res.string.profile_search_label)) },
                singleLine = true,
            )
        }
        if (searching && filtered.all { it.isEmpty() }) {
            Text(appString(Res.string.profile_search_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (rows in filtered) if (rows.isNotEmpty()) ProfileSettingsCard(rows, onOpen)
    }
}

@Composable
private fun filteredProfileSettings(
    searching: Boolean,
    query: String,
    developerUnlocked: Boolean,
): List<List<ProfileSetting>> {
    val language = LocalAppLanguage.current
    val groups = profileSettingGroups()
    val developerSetting = ProfileSetting(ProfileRoute.Developer, appString(Res.string.profile_developer_subtitle), SenadaIcons.Settings)
    val aboutSetting = ProfileSetting(ProfileRoute.About, appString(Res.string.profile_about_subtitle), SenadaIcons.Person)
    val extra = buildList {
        if (searching) add(aboutSetting)
        if (developerUnlocked && searching) add(developerSetting)
    }
    return matchProfileSettings(groups + listOf(extra), query.trim(), language)
}

private fun matchProfileSettings(
    groups: List<List<ProfileSetting>>,
    term: String,
    language: AppLanguage,
): List<List<ProfileSetting>> = groups.map { group ->
    group.filter { setting ->
        setting.route.label(language).contains(term, ignoreCase = true) ||
            setting.subtitle.contains(term, ignoreCase = true) ||
            setting.extraSearchTerms.any { it.contains(term, ignoreCase = true) }
    }
}

@Composable
private fun ProfileSettingsCard(rows: List<ProfileSetting>, onOpen: (ProfileRoute) -> Unit) {
    val colors = MaterialTheme.colorScheme
    SenadaCard {
        Column(Modifier.padding(1.dp)) {
            rows.forEachIndexed { index, setting ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 70.dp), color = colors.outline)
                SettingRow(setting) { onOpen(setting.route) }
            }
        }
    }
}

@Composable
private fun ProfileVersionSection(
    developerUnlocked: Boolean,
    onVersionTap: () -> Unit,
    onOpen: (ProfileRoute) -> Unit,
    updateBadge: String?,
) {
    val colors = MaterialTheme.colorScheme
    val developerSetting = ProfileSetting(ProfileRoute.Developer, appString(Res.string.profile_developer_subtitle), SenadaIcons.Settings)
    SenadaCard {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onVersionTap).padding(1.dp).padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                MonoLabel(appString(Res.string.profile_version_label))
                Text(
                    versionName(),
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 36.sp, lineHeight = TextUnit.Unspecified, letterSpacing = (-0.04).em,
                    ),
                )
                if (updateBadge != null) {
                    Text(
                        updateBadge,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.primary,
                    )
                }
            }
            TextButton(
                onClick = { onOpen(ProfileRoute.About) },
                colors = ButtonDefaults.textButtonColors(
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.minTouchTarget(),
            ) {
                Text(appString(Res.string.route_about), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp))
            }
        }
    }
    if (developerUnlocked) {
        SenadaCard { SettingRow(developerSetting) { onOpen(ProfileRoute.Developer) } }
    }
}

@Composable
private fun SettingRow(setting: ProfileSetting, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val language = LocalAppLanguage.current
    val lab = setting.route == ProfileRoute.AudioLab
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(40.dp).background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(setting.icon, null, Modifier.size(20.dp), tint = if (lab) colors.primary else colors.onSurface)
        }
        Column(Modifier.weight(1f)) {
            Text(
                setting.route.label(language),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em,
                ),
            )
            Text(
                setting.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    lineHeight = TextUnit.Unspecified, letterSpacing = 0.em, fontWeight = FontWeight.Medium,
                ),
                color = colors.onSurfaceVariant,
            )
        }
        Icon(SenadaIcons.ProfileChevron, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
    }
}

internal fun LazyListScope.profileHeader(route: ProfileRoute, previousLabel: String, onBack: () -> Unit) {
    item(key = "profile-header") {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ProfileIconButton(
                SenadaIcons.ChevronLeft,
                appString(Res.string.profile_back_to, previousLabel),
                MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = onBack,
            )
            MonoLabel(previousLabel)
        }
    }
    item(key = "profile-title") {
        val language = LocalAppLanguage.current
        Text(
            route.label(language),
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp).semantics { heading() },
            style = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, lineHeight = 48.sp, letterSpacing = (-0.05).em),
        )
    }
}

@Composable
private fun ProfileIconButton(
    icon: ImageVector,
    description: String,
    background: Color,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .minTouchTarget()
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(background)
                .then(if (outlined) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, Modifier.size(if (outlined) 20.dp else 18.dp))
        }
    }
}
