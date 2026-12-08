package senada.app.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import senada.app.LocalAppLanguage
import senada.app.appString
import senada.app.theme.LocalSenadaLook
import senada.resources.Res
import senada.resources.nav_expand

private val PrimaryTabs = listOf(AppDestination.Home, AppDestination.Library, AppDestination.Profile)
private val DockControlInset = 3.dp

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
    val colors = MaterialTheme.colorScheme

    GlassSurface(shape = CircleShape, modifier = Modifier.fillMaxSize()) {
        if (compact) {
            val expandLabel = appString(Res.string.nav_expand)
            Box(
                modifier = Modifier.fillMaxSize()
                    .clickable(role = Role.Button, onClick = onExpand)
                    .semantics { contentDescription = expandLabel },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (current == AppDestination.Search) {
                        Icon(SenadaIcons.More, null, Modifier.size(22.dp), tint = colors.onSurface)
                    } else {
                        DockTabIcon(current, true, colors.primary, profileName, profilePhoto)
                    }
                    Icon(SenadaIcons.ChevronUp, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                }
            }
        } else {
            Row(Modifier.fillMaxSize().padding(DockControlInset)) {
                for (destination in PrimaryTabs) {
                    val selected = destination == current
                    val label = destination.label(language)
                    val tint = dockTabTint(selected)
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight()
                            .clip(CircleShape)
                            .background(dockTabBackground(selected))
                            .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(destination) })
                            .semantics { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        DockTabIcon(destination, selected, tint, profileName, profilePhoto)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DockSearchButton(selected: Boolean, onClick: () -> Unit) {
    val label = AppDestination.Search.label(LocalAppLanguage.current)
    GlassSurface(shape = CircleShape, modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(DockControlInset)
                .clip(CircleShape)
                .background(dockTabBackground(selected))
                .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(SenadaIcons.Search, null, Modifier.size(24.dp), tint = dockTabTint(selected))
        }
    }
}

@Composable
private fun DockTabIcon(destination: AppDestination, selected: Boolean, tint: Color, profileName: String, profilePhoto: Any?) {
    when (destination) {
        AppDestination.Home -> Icon(if (selected) SenadaIcons.HomeFilled else SenadaIcons.Home, null, Modifier.size(22.dp), tint)
        AppDestination.Library -> Icon(SenadaIcons.NavLibrary, null, Modifier.size(22.dp), tint)
        AppDestination.Profile -> ProfileAvatar(profileName, selected, size = 24.dp, photoModel = profilePhoto)
        AppDestination.Search -> Icon(SenadaIcons.Search, null, Modifier.size(22.dp), tint)
    }
}

@Composable
private fun dockTabTint(selected: Boolean): Color {
    val colors = MaterialTheme.colorScheme
    return animateColorAsState(
        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
        animationSpec = LocalSenadaLook.current.tweenOrSnap(SHELL_NAV_PILL_MS),
    ).value
}

@Composable
private fun dockTabBackground(selected: Boolean): Color = animateColorAsState(
    targetValue = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent,
    animationSpec = LocalSenadaLook.current.tweenOrSnap(SHELL_NAV_PILL_MS),
).value
