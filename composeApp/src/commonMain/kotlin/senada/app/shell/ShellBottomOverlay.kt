package senada.app.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import senada.app.theme.SenadaLook
import senada.playback.PlaybackController
import senada.playback.PlaybackState

/** Ruang kosong di atas navigasi dan mini player yang mengambang setelah baris terakhir isi tab. */
private val BelowContentGap = 16.dp

internal data class BottomOverlayVisibility(
    val showNavBar: Boolean,
    val showMiniPlayer: Boolean,
) {
    val visible: Boolean get() = showNavBar || showMiniPlayer
}

internal fun bottomOverlayVisibility(
    imeVisible: Boolean,
    profileDetail: Boolean,
    miniPlayerVisible: Boolean,
): BottomOverlayVisibility = if (imeVisible) {
    BottomOverlayVisibility(showNavBar = false, showMiniPlayer = false)
} else {
    BottomOverlayVisibility(showNavBar = !profileDetail, showMiniPlayer = miniPlayerVisible)
}

internal fun shellBottomPadding(
    imeVisible: Boolean,
    paddingOverlay: BottomOverlayVisibility,
    safeBottom: Dp,
    dockBottomInset: Dp,
    dockHeight: Dp,
): Dp = when {
    imeVisible -> BelowContentGap
    !paddingOverlay.visible -> maxOf(40.dp, safeBottom)
    // Reserve the expanded footprint so hiding the mini player or shrinking the dock can't move the list while scrolling.
    paddingOverlay.showNavBar && paddingOverlay.showMiniPlayer -> dockBottomInset + dockHeight * 2 + DockRowGap + BelowContentGap
    else -> dockBottomInset + dockHeight + BelowContentGap
}

internal data class ShellDockConfig(
    val scroll: DockScrollState,
    val height: Dp,
    val bottomInset: Dp,
    val profileName: String,
    val profilePhoto: Any?,
)

/**
 * Lapisan bawah (dock + mini player) dalam lingkup sempit agar perubahan visibilitas mini player
 * saat menggulir melewati kartu Lanjutkan tidak memicu recomposition seluruh AppShell.
 */
@Composable
internal fun BoxScope.ShellBottomOverlay(
    state: PlaybackState,
    playback: PlaybackController,
    navigator: AppNavigator,
    flightState: NowPlayingTargetState,
    homePage: Boolean,
    hasLanjutkanResume: () -> Boolean,
    imeVisible: Boolean,
    profilePage: Boolean,
    profileDetail: Boolean,
    listState: LazyListState,
    dock: ShellDockConfig,
    nowPlayingPanel: NowPlayingPanelState,
    look: SenadaLook,
) {
    val miniPlayerVisible = rememberMiniPlayerShown(showsMiniPlayer(state), homePage, hasLanjutkanResume, listState)
    val overlay = bottomOverlayVisibility(imeVisible, profileDetail, miniPlayerVisible)
    AnimatedVisibility(
        visible = overlay.visible,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .graphicsLayer { alpha = 1f - nowPlayingPanel.progress }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, bottom = if (overlay.visible) dock.bottomInset else 0.dp),
        enter = shellOverlayEnter(look),
        exit = shellOverlayExit(look),
    ) {
        ShellBottomOverlayContent(profileDetail, miniPlayerVisible, dock, navigator) { compact ->
            ShellMiniPlayer(state, playback, navigator, flightState, nowPlayingPanel, dock.height, profilePage, compact)
        }
    }
}

@Composable
private fun ShellBottomOverlayContent(
    profileDetail: Boolean,
    miniPlayerVisible: Boolean,
    dock: ShellDockConfig,
    navigator: AppNavigator,
    miniPlayer: @Composable (compact: Boolean) -> Unit,
) {
    if (profileDetail) {
        if (miniPlayerVisible) {
            Box(Modifier.widthIn(max = DockMaxWidth).fillMaxWidth()) { miniPlayer(false) }
        }
        return
    }
    AdaptiveBottomDock(
        dock = dock.scroll,
        rowHeight = dock.height,
        current = navigator.destination,
        onSelect = navigator::select,
        profileName = dock.profileName,
        profilePhoto = dock.profilePhoto,
        showMiniPlayer = miniPlayerVisible,
        miniPlayer = miniPlayer,
    )
}

@Composable
private fun ShellMiniPlayer(
    state: PlaybackState,
    playback: PlaybackController,
    navigator: AppNavigator,
    flightState: NowPlayingTargetState,
    nowPlayingPanel: NowPlayingPanelState,
    dockHeight: Dp,
    profilePage: Boolean,
    compact: Boolean,
) {
    MiniPlayer(
        state = state,
        rowHeight = dockHeight,
        onOpen = {
            flightState.clearSource()
            navigator.openNowPlaying()
        },
        onPlayPause = { if (state.audio.isActive) playback.pause() else playback.resume() },
        onNext = if (profilePage) null else playback::next,
        modifier = Modifier.nowPlayingSwipe(nowPlayingPanel, opening = true),
        compact = compact,
    )
}
