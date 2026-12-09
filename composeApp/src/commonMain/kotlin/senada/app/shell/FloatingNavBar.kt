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
import senada.app.theme.LocalSenadaLook
import senada.resources.Res
import senada.resources.nav_expand

private val PrimaryTabs = listOf(AppDestination.Home, AppDestination.Library, AppDestination.Profile)

@Composable
internal fun FloatingNavBar(
    current: AppDestination,
    onSelect: (AppDestination) -> Unit,
    profileName: String,
    profilePhoto: Any?,
    compact: Boolean,
    onExpand: () -> Unit,
) {
    val language = LocalAppLanguage.current
    GlassTabBar(
        tabCount = PrimaryTabs.size,
        selectedIndex = PrimaryTabs.indexOf(current).takeIf { it >= 0 },
        onSelect = { onSelect(PrimaryTabs[it]) },
        compact = compact,
        modifier = Modifier.fillMaxSize(),
        compactContent = { CompactTabs(current, profileName, profilePhoto, onExpand) },
    ) { index, selected ->
        val destination = PrimaryTabs[index]
        val label = destination.label(language)
        Box(Modifier.semantics { contentDescription = label }) {
            DockTabIcon(destination, selected, dockTabTint(selected), profileName, profilePhoto)
        }
    }
}

@Composable
private fun CompactTabs(current: AppDestination, profileName: String, profilePhoto: Any?, onExpand: () -> Unit) {
    val label = appString(Res.string.nav_expand)
    Box(
        modifier = Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onExpand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (current == AppDestination.Search) {
                Icon(SenadaIcons.More, null, Modifier.size(22.dp).glassIconShadow())
            } else {
                DockTabIcon(current, true, Color.White, profileName, profilePhoto)
            }
            Icon(SenadaIcons.ChevronUp, null, Modifier.size(13.dp).glassIconShadow(), tint = Color.White.copy(alpha = 0.6f))
        }
    }
}

@Composable
internal fun DockSearchButton(selected: Boolean, onClick: () -> Unit) {
    val label = AppDestination.Search.label(LocalAppLanguage.current)
    GlassIconButton(onClick, label, Modifier.fillMaxSize(), selected) {
        Icon(SenadaIcons.Search, null, Modifier.size(24.dp).glassIconShadow(), tint = dockTabTint(selected))
    }
}

@Composable
private fun DockTabIcon(destination: AppDestination, selected: Boolean, tint: Color, profileName: String, profilePhoto: Any?) {
    val icon = Modifier.size(22.dp).glassIconShadow()
    when (destination) {
        AppDestination.Home -> Icon(if (selected) SenadaIcons.HomeFilled else SenadaIcons.Home, null, icon, tint)
        AppDestination.Library -> Icon(SenadaIcons.NavLibrary, null, icon, tint)
        AppDestination.Profile -> ProfileAvatar(profileName, selected, size = 24.dp, photoModel = profilePhoto)
        AppDestination.Search -> Icon(SenadaIcons.Search, null, icon, tint)
    }
}

@Composable
private fun dockTabTint(selected: Boolean): Color = animateColorAsState(
    targetValue = Color.White.copy(alpha = if (selected) 1f else 0.6f),
    animationSpec = LocalSenadaLook.current.tweenOrSnap(SHELL_NAV_PILL_MS),
).value
