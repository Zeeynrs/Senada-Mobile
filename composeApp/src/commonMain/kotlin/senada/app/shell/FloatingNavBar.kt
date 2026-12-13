package senada.app.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.glass.GlassIconButton
import senada.app.glass.GlassTabBar
import senada.app.glass.glassIconShadow
import senada.app.minTouchTarget
import senada.app.theme.LocalSenadaLook
import senada.resources.Res
import senada.resources.nav_expand
import senada.resources.profile_back_to

private val PrimaryTabs = listOf(AppDestination.Home, AppDestination.Library, AppDestination.Profile)
private val DockIconSize = 27.dp
private val DockAvatarSize = 29.dp
private val DockChevronSize = 15.dp

@Composable
internal fun FloatingNavBar(
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    profileName: String,
    profilePhoto: Any?,
    compact: Boolean,
    onExpand: () -> Unit,
    compactTab: AppDestination? = null,
    onCompactClick: (() -> Unit)? = null,
) {
    val language = LocalAppLanguage.current
    GlassTabBar(
        tabCount = PrimaryTabs.size,
        selectedIndex = PrimaryTabs.indexOf(current).takeIf { it >= 0 },
        onSelect = { onSelect(PrimaryTabs[it]) },
        compact = compact,
        modifier = Modifier.fillMaxSize(),
        compactContent = {
            if (compactTab != null && onCompactClick != null) {
                ReturnTabButton(compactTab, profileName, profilePhoto, onCompactClick)
            } else {
                CompactTabs(current, profileName, profilePhoto, onExpand)
            }
        },
    ) { index, selected ->
        val destination = PrimaryTabs[index]
        val label = destination.label(language)
        Box(Modifier.semantics { contentDescription = label }) {
            DockTabIcon(destination, selected, dockTabTint(selected), profileName, profilePhoto)
        }
    }
}

@Composable
private fun ReturnTabButton(
    tab: AppDestination,
    profileName: String,
    profilePhoto: Any?,
    onClick: () -> Unit,
) {
    val language = LocalAppLanguage.current
    val label = appString(Res.string.profile_back_to, tab.label(language))
    Box(
        modifier = Modifier.fillMaxSize().minTouchTarget()
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        DockTabIcon(tab, true, Color.White, profileName, profilePhoto)
    }
}

@Composable
private fun CompactTabs(current: AppDestination, profileName: String, profilePhoto: Any?, onExpand: () -> Unit) {
    val label = appString(Res.string.nav_expand)
    Box(
        modifier = Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onExpand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (current == AppDestination.Search) {
                Icon(SenadaIcons.More, null, Modifier.size(DockIconSize).glassIconShadow(SenadaIcons.More))
            } else {
                DockTabIcon(current, true, Color.White, profileName, profilePhoto)
            }
            val chevronTint = Color.White.copy(alpha = 0.6f)
            Icon(
                SenadaIcons.ChevronUp,
                null,
                Modifier.size(DockChevronSize).glassIconShadow(SenadaIcons.ChevronUp, chevronTint),
                tint = chevronTint,
            )
        }
    }
}

@Composable
internal fun DockSearchButton(selected: Boolean, onClick: () -> Unit) {
    val label = AppDestination.Search.label(LocalAppLanguage.current)
    GlassIconButton(onClick, label, Modifier.fillMaxSize(), selected) {
        val tint = dockTabTint(selected)
        Icon(SenadaIcons.Search, null, Modifier.size(DockIconSize).glassIconShadow(SenadaIcons.Search, tint), tint = tint)
    }
}

@Composable
private fun DockTabIcon(destination: AppDestination, selected: Boolean, tint: Color, profileName: String, profilePhoto: Any?) {
    val icon = when (destination) {
        AppDestination.Home -> if (selected) SenadaIcons.HomeFilled else SenadaIcons.Home
        AppDestination.Library -> SenadaIcons.NavLibrary
        AppDestination.Profile -> null
        AppDestination.Search -> SenadaIcons.Search
    }
    if (icon == null) {
        ProfileAvatar(profileName, selected, size = DockAvatarSize, photoModel = profilePhoto)
    } else {
        Icon(icon, null, Modifier.size(DockIconSize).glassIconShadow(icon, tint), tint)
    }
}

@Composable
private fun dockTabTint(selected: Boolean): Color = animateColorAsState(
    targetValue = Color.White.copy(alpha = if (selected) 1f else 0.6f),
    animationSpec = LocalSenadaLook.current.tweenOrSnap(SHELL_NAV_PILL_MS),
).value
