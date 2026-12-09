package senada.app.tabs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import senada.app.BrowseNoticeCard
import senada.app.BrowseRowSkeletonCard
import senada.app.LocalAppLanguage
import senada.app.SenadaCard
import senada.app.UiText
import senada.app.appString
import senada.app.browseRowTitleStyle
import senada.app.minTouchTarget
import senada.app.shell.SenadaIcons
import senada.lyrics.LyricSearchHit
import senada.resources.Res
import senada.resources.action_play
import senada.resources.search_empty_eyebrow
import senada.resources.search_filter_lyrics
import senada.resources.search_loading
import senada.resources.search_lyrics_empty
import senada.resources.search_lyrics_failed
import senada.resources.search_lyrics_prompt

internal data class LyricSearchState(
    val query: String = "",
    val hits: List<LyricSearchHit> = emptyList(),
    val loading: Boolean = false,
    val failed: Boolean = false,
)

internal fun LazyListScope.lyricSearchResults(
    state: LyricSearchState,
    resolvingId: String?,
    playbackError: UiText?,
    onRetry: () -> Unit,
    onPlay: (LyricSearchHit) -> Unit,
) {
    when {
        state.loading -> item(key = "lyric-search-loading") {
            BrowseRowSkeletonCard(statusLabel = appString(Res.string.search_loading), rowCount = 3)
        }
        state.failed -> item(key = "lyric-search-error") {
            CatalogErrorCard(appString(Res.string.search_lyrics_failed), onRetry)
        }
        state.hits.isEmpty() -> item(key = "lyric-search-empty") {
            val prompt = state.query.isEmpty()
            BrowseNoticeCard(
                eyebrow = appString(if (prompt) Res.string.search_filter_lyrics else Res.string.search_empty_eyebrow),
                message = appString(if (prompt) Res.string.search_lyrics_prompt else Res.string.search_lyrics_empty),
            )
        }
    }
    if (playbackError != null) {
        item(key = "lyric-search-playback-error") {
            BrowseNoticeCard(
                eyebrow = appString(Res.string.search_filter_lyrics),
                message = playbackError.resolve(LocalAppLanguage.current),
            )
        }
    }
    items(state.hits, key = { "lyric-match-${it.song.id}" }) { hit ->
        val colors = MaterialTheme.colorScheme
        SenadaCard {
            Row(
                modifier = Modifier.fillMaxWidth().minTouchTarget()
                    .clickable(
                        enabled = resolvingId == null,
                        role = Role.Button,
                        onClickLabel = appString(Res.string.action_play),
                        onClick = { onPlay(hit) },
                    )
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(hit.song.title, style = browseRowTitleStyle(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = hit.song.artists.joinToString(),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = hit.excerpt,
                        color = colors.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (resolvingId == hit.song.id) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(SenadaIcons.Play, contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}
