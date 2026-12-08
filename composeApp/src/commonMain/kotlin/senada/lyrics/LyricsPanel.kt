package senada.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import senada.app.AppLanguage
import senada.app.AppStrings
import senada.app.LocalAppLanguage
import senada.app.UiText
import senada.app.appPlural
import senada.app.appString
import senada.app.minTouchTarget
import senada.app.shell.PlatformBackHandler
import senada.app.shell.SenadaIcons
import senada.app.theme.LocalSenadaLook
import senada.model.Track
import senada.playback.PlaybackController
import senada.resources.Res
import senada.resources.action_retry
import senada.resources.lyric_card_lines_selected
import senada.resources.lyric_card_seconds
import senada.resources.lyric_card_select_line
import senada.resources.lyric_card_selection_close
import senada.resources.lyric_card_share
import senada.resources.lyric_card_toggle_line
import senada.resources.lyric_card_trimmed
import senada.resources.lyrics_active_line
import senada.resources.lyrics_instrumental
import senada.resources.lyrics_loading
import senada.resources.lyrics_seek_line
import senada.resources.lyrics_unavailable
import senada.share.CARD_PAD_MS
import senada.share.LineSelection
import senada.share.LyricCardSpec
import senada.share.MAX_CLIP_MS
import senada.share.lyricCardSpec
import senada.share.startSelection
import senada.share.tap

internal sealed interface LyricsPanelResult {
    data object Loading : LyricsPanelResult
    data class Ready(val document: LyricsDocument) : LyricsPanelResult
    data class Error(val uiText: UiText) : LyricsPanelResult {
        constructor(message: String) : this(UiText.Raw(message))

        fun message(language: AppLanguage = AppStrings.currentLanguage): String = uiText.resolve(language)

        val message: String get() = message()
    }
}

internal suspend fun loadLyrics(track: Track, fetch: suspend (Track) -> LyricsDocument): LyricsPanelResult {
    val result = try {
        LyricsPanelResult.Ready(fetch(track))
    } catch (e: LyricsException) {
        LyricsPanelResult.Error(e.uiText)
    }
    // Balasan yang baru tiba setelah panel ditutup atau lagu diganti harus diabaikan.
    currentCoroutineContext().ensureActive()
    return result
}

/**
 * A saved download wins for the automatic choice. A pinned source is fetched online, falling back to the
 * download when the network fails.
 */
private suspend fun fetchLyrics(
    track: Track,
    repository: LyricsRepository,
    offlineLyrics: (suspend (Track) -> LyricsDocument?)?,
    sourceId: String?,
): LyricsDocument {
    if (sourceId == null) return offlineLyrics?.invoke(track) ?: repository.get(track)
    return try {
        repository.get(track, sourceId)
    } catch (error: LyricsException) {
        offlineLyrics?.invoke(track) ?: throw error
    }
}

@Composable
internal fun rememberLyrics(
    track: Track?,
    repository: LyricsRepository,
    enabled: Boolean,
    attempt: Int,
    offlineLyrics: (suspend (Track) -> LyricsDocument?)? = null,
    showRomanization: Boolean = false,
    /** The provider pinned for [track], or null for the automatic choice. */
    sourceId: String? = null,
): LyricsPanelResult {
    if (track == null) return LyricsPanelResult.Ready(LyricsDocument.Unavailable)
    var result by remember(track.id, attempt, sourceId) { mutableStateOf<LyricsPanelResult>(LyricsPanelResult.Loading) }
    LaunchedEffect(track.id, repository, enabled, attempt, offlineLyrics, sourceId) {
        if (enabled && result == LyricsPanelResult.Loading) {
            result = loadLyrics(track) { fetchLyrics(it, repository, offlineLyrics, sourceId) }
        }
    }
    val original = (result as? LyricsPanelResult.Ready)?.document
    var withRomanization by remember(track.id, original) { mutableStateOf<LyricsDocument?>(null) }
    LaunchedEffect(track.id, enabled, showRomanization, original, repository) {
        if (enabled && showRomanization && original != null && withRomanization == null) {
            withRomanization = repository.withRomanization(track, original).takeIf { it != original }
        }
    }
    return withRomanization?.let(LyricsPanelResult::Ready) ?: result
}

@Composable
internal fun LyricsPanel(
    track: Track?,
    shown: LyricsPanelResult,
    playback: PlaybackController,
    appearance: LyricsAppearance,
    offsetMs: Int = 0,
    showTrackHeader: Boolean = true,
    /**
     * Bila diisi, tekan lama pada baris lirik membuka mode pilih untuk kartu lirik, dan tombol Bagikan di bilah
     * pilihan memanggil ini. Null mempertahankan perilaku lama (ketukan hanya untuk seek).
     */
    onShareLines: ((LineSelection) -> Unit)? = null,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTrackHeader && track != null) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    track.title, color = Color.White, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (track.artists.isNotEmpty()) {
                    Text(
                        track.artists.joinToString(), color = Color.White.copy(alpha = .65f), fontSize = 14.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        val language = LocalAppLanguage.current
        when (shown) {
            LyricsPanelResult.Loading -> LyricsMessage(appString(Res.string.lyrics_loading))
            is LyricsPanelResult.Error -> {
                LyricsMessage(shown.message(language))
                TextButton(onClick = onRetry, modifier = Modifier.minTouchTarget()) {
                    Text(appString(Res.string.action_retry))
                }
            }
            is LyricsPanelResult.Ready -> key(track?.id) {
                val document = shown.document
                val lineCount = when (document) {
                    is LyricsDocument.Synced -> document.lines.size
                    is LyricsDocument.Plain -> document.lines.size
                    else -> 0
                }
                // Mode pilih hanya untuk lirik yang punya baris; tetap terjaga saat romanisasi menyusul.
                var rawSelection by remember { mutableStateOf<LineSelection?>(null) }
                val selection = rawSelection?.takeIf { onShareLines != null && it.last < lineCount }
                val onSelectionChange: ((LineSelection?) -> Unit)? =
                    if (onShareLines != null && track != null && lineCount > 0) ({ rawSelection = it }) else null
                PlatformBackHandler(enabled = selection != null) { rawSelection = null }
                val selectionBar: @Composable (Modifier) -> Unit = { modifier ->
                    if (selection != null && track != null && onShareLines != null) {
                        LyricSelectionBar(
                            selection = selection,
                            spec = remember(track, document, selection) { lyricCardSpec(track, document, selection) },
                            onClose = { rawSelection = null },
                            onShare = { onShareLines(selection) },
                            modifier = modifier,
                        )
                    }
                }
                when (document) {
                    is LyricsDocument.Synced -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        SyncedLyrics(
                            document.lines, playback, appearance, offsetMs, maxHeight * .34f, maxHeight * .58f,
                            selection = selection,
                            onSelectionChange = onSelectionChange,
                        )
                        selectionBar(Modifier.align(Alignment.BottomCenter))
                    }
                    is LyricsDocument.Plain -> Box(Modifier.fillMaxWidth()) {
                        val accent = MaterialTheme.colorScheme.primary
                        val selectLineLabel = appString(Res.string.lyric_card_select_line)
                        val toggleLineLabel = appString(Res.string.lyric_card_toggle_line)
                        LazyColumn(
                            Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(
                                top = 16.dp,
                                bottom = if (selection != null) SELECTION_BAR_CLEARANCE else 16.dp,
                            ),
                        ) {
                            itemsIndexed(document.lines) { index, line ->
                                val lineModifier = if (onSelectionChange == null) {
                                    Modifier
                                } else {
                                    Modifier
                                        .selectedLyricLine(selection?.contains(index) == true, accent)
                                        .combinedClickable(
                                            role = Role.Button,
                                            onClickLabel = if (selection != null) toggleLineLabel else null,
                                            onLongClickLabel = selectLineLabel,
                                            onLongClick = { onSelectionChange(startSelection(index)) },
                                            onClick = { if (selection != null) onSelectionChange(selection.tap(index)) },
                                        )
                                        .semantics { if (selection != null) selected = index in selection }
                                }
                                LyricsLineText(
                                    line, appearance, LyricLineState.Plain, lineModifier, baseSize = 24f,
                                    romanization = document.romanizations[index],
                                    translation = document.translationsByLanguage[index]?.get(language.tag)
                                        ?: document.translations[index],
                                )
                            }
                        }
                        selectionBar(Modifier.align(Alignment.BottomCenter))
                    }
                    LyricsDocument.Instrumental -> LyricsMessage(appString(Res.string.lyrics_instrumental))
                    LyricsDocument.Unavailable -> LyricsMessage(appString(Res.string.lyrics_unavailable))
                }
            }
        }
    }
}

@Composable
private fun LyricsMessage(message: String) {
    Text(message, color = Color.White, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

internal enum class LyricLineState { Plain, Upcoming, Past, Active }

private const val BACKING_VOCAL_SIZE_RATIO = 2f / 3f
private const val BACKING_VOCAL_ALPHA = 0.72f
private const val BACKING_VOCAL_ENTER_MS = 280
private const val BACKING_VOCAL_EXIT_MS = 340

@Composable
internal fun LyricsLineText(
    text: String,
    appearance: LyricsAppearance,
    state: LyricLineState,
    modifier: Modifier = Modifier,
    baseSize: Float = 28f,
    timing: KaraokeTiming? = null,
    positionMs: LongState? = null,
    romanization: String? = null,
    translation: String? = null,
    lineAlignment: LyricLineAlignment = defaultLineAlignment(appearance.alignment),
    background: LyricLine? = null,
    showBackground: Boolean = false,
    backgroundNextStartMs: Long? = null,
) {
    val highlighting = timing != null && positionMs != null
    val color = Color.White.copy(
        alpha = when (state) {
            LyricLineState.Plain -> .85f
            LyricLineState.Upcoming -> .40f
            LyricLineState.Past -> .32f
            LyricLineState.Active -> if (highlighting) .56f else 1f
        },
    )
    val glow = if (state == LyricLineState.Active && appearance.highlight == LyricsHighlight.Glow) {
        Shadow(
            color = MaterialTheme.colorScheme.primary.copy(alpha = .8f),
            blurRadius = with(LocalDensity.current) { 12.dp.toPx() },
        )
    } else {
        null
    }
    val size = baseSize * appearance.size.scale
    val font = if (appearance.font == LyricsFont.Serif) FontFamily.Serif else MaterialTheme.typography.bodyLarge.fontFamily
    val alignment = when (lineAlignment) {
        LyricLineAlignment.Start -> TextAlign.Start
        LyricLineAlignment.Center -> TextAlign.Center
        LyricLineAlignment.End -> TextAlign.End
    }
    val horizontalAlignment = when (lineAlignment) {
        LyricLineAlignment.Start -> Alignment.Start
        LyricLineAlignment.Center -> Alignment.CenterHorizontally
        LyricLineAlignment.End -> Alignment.End
    }
    val style = MaterialTheme.typography.bodyLarge.copy(
        fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.Bold,
        fontFamily = font, textAlign = alignment, shadow = glow,
    )
    val reading = remember(text, romanization, appearance.romanization) {
        if (appearance.romanization) lyricRomanization(text, romanization) else null
    }
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = horizontalAlignment,
    ) {
        if (text.isNotEmpty() || background == null) {
            if (timing != null && positionMs != null) {
                KaraokeText(timing, positionMs, color, style, appearance.wordEffect, Modifier.fillMaxWidth())
            } else {
                Text(text, Modifier.fillMaxWidth(), color = color, style = style)
            }
        }
        if (reading != null) {
            val readingSize = (size * .65f).coerceAtLeast(12f)
            Text(
                reading, Modifier.fillMaxWidth(),
                color = Color.White.copy(alpha = if (state == LyricLineState.Active) .8f else color.alpha),
                fontSize = readingSize.sp, lineHeight = (readingSize * 1.25f).sp,
                fontFamily = font, textAlign = alignment,
            )
        }
        if (appearance.translation && !translation.isNullOrBlank()) {
            val translationSize = (size * .6f).coerceAtLeast(12f)
            val alpha = if (state == LyricLineState.Active) .7f else (color.alpha * .75f).coerceAtLeast(.45f)
            Text(
                translation, Modifier.fillMaxWidth(),
                color = color.copy(alpha = alpha),
                fontSize = translationSize.sp, lineHeight = (translationSize * 1.25f).sp,
                fontFamily = font, textAlign = alignment,
            )
        }
        if (background != null) {
            BackingVocalLine(
                background = background,
                visible = showBackground,
                appearance = appearance,
                size = size,
                style = style,
                positionMs = positionMs,
                nextStartMs = backgroundNextStartMs,
            )
        }
    }
}

@Composable
private fun BackingVocalLine(
    background: LyricLine,
    visible: Boolean,
    appearance: LyricsAppearance,
    size: Float,
    style: TextStyle,
    positionMs: LongState?,
    nextStartMs: Long?,
) {
    val look = LocalSenadaLook.current
    val enterMs = look.durationMillis(BACKING_VOCAL_ENTER_MS)
    val exitMs = look.durationMillis(BACKING_VOCAL_EXIT_MS)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(durationMillis = enterMs, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = tween(durationMillis = enterMs, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ),
        exit = fadeOut(tween(durationMillis = exitMs, easing = FastOutSlowInEasing)) +
            shrinkVertically(
                animationSpec = tween(durationMillis = exitMs, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ),
    ) {
        val bgSize = (size * BACKING_VOCAL_SIZE_RATIO).coerceAtLeast(12f)
        val bgStyle = style.copy(
            fontSize = bgSize.sp,
            lineHeight = (bgSize * 1.25f).sp,
            fontWeight = FontWeight.SemiBold,
            shadow = null,
        )
        val useKaraoke = appearance.highlight == LyricsHighlight.Karaoke && positionMs != null
        val bgTiming = if (useKaraoke) {
            remember(background, nextStartMs) { karaokeTiming(background, nextStartMs) }
        } else {
            null
        }
        val bgColor = Color.White.copy(alpha = if (bgTiming != null) .56f else .85f)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
                .graphicsLayer { alpha = BACKING_VOCAL_ALPHA },
        ) {
            if (bgTiming != null && positionMs != null) {
                KaraokeText(bgTiming, positionMs, bgColor, bgStyle, appearance.wordEffect, Modifier.fillMaxWidth())
            } else {
                Text(background.text, Modifier.fillMaxWidth(), color = bgColor, style = bgStyle)
            }
        }
    }
}

@Composable
private fun SyncedLyrics(
    lines: List<LyricLine>,
    playback: PlaybackController,
    appearance: LyricsAppearance,
    offsetMs: Int,
    topPadding: Dp,
    bottomPadding: Dp,
    selection: LineSelection? = null,
    /** Null: tanpa mode pilih, ketukan hanya untuk seek seperti sebelumnya. */
    onSelectionChange: ((LineSelection?) -> Unit)? = null,
) {
    val language = LocalAppLanguage.current
    val positionMs = rememberLyricsFramePosition(playback, offsetMs)
    val active = rememberActiveLyricIndex(lines, positionMs)
    val lineAlignments = remember(lines, appearance.alignment) {
        resolveLineAlignments(lines, appearance.alignment)
    }
    val discontinuityVersion by remember(playback) {
        playback.state.map { it.audio.discontinuityVersion }.distinctUntilChanged()
    }.collectAsState(playback.state.value.audio.discontinuityVersion)
    val canSeek by remember(playback) {
        playback.state.map { it.audio.canSeek }.distinctUntilChanged()
    }.collectAsState(playback.state.value.audio.canSeek)
    val instantScroll = LocalSenadaLook.current.durationMillis(220) == 0
    val seekLineLabel = appString(Res.string.lyrics_seek_line)
    val activeLineLabel = appString(Res.string.lyrics_active_line)
    val selectLineLabel = appString(Res.string.lyric_card_select_line)
    val toggleLineLabel = appString(Res.string.lyric_card_toggle_line)
    val accent = MaterialTheme.colorScheme.primary
    val selecting = selection != null
    val list = rememberLazyListState(initialFirstVisibleItemIndex = active.coerceAtLeast(0))
    val manualScrolls = remember(list) { Channel<Unit>(Channel.CONFLATED) }
    var following by remember(list) { mutableStateOf(true) }
    var snapToActive by remember(list) { mutableStateOf(false) }
    val detectManualScroll = remember(manualScrolls) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) manualScrolls.trySend(Unit)
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(list, manualScrolls) {
        manualScrolls.receiveAsFlow().collectLatest {
            following = false
            snapToActive = true
            snapshotFlow { list.isScrollInProgress }.first { !it }
            delay(3_000L)
            following = true
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().nestedScroll(detectManualScroll), state = list,
        contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val current = index == active
            val nextStartMs = lines.getOrNull(index + 1)?.startMs
            val useKaraoke = appearance.highlight == LyricsHighlight.Karaoke
            val timing = if (current && useKaraoke) {
                remember(line, nextStartMs) { karaokeTiming(line, nextStartMs) }
            } else {
                null
            }
            val background = line.background
            val backgroundEndFallback = line.endMs ?: nextStartMs
            val showBackground by remember(current, background, backgroundEndFallback, positionMs) {
                derivedStateOf {
                    background != null && isBackgroundVocalVisible(
                        parentActive = current,
                        background = background,
                        parentEndMs = backgroundEndFallback,
                        positionMs = positionMs.longValue,
                    )
                }
            }
            LyricsLineText(
                text = if (line.text.isNotBlank()) line.text else if (background != null) "" else "♪",
                appearance = appearance,
                state = when {
                    current -> LyricLineState.Active
                    index < active -> LyricLineState.Past
                    else -> LyricLineState.Upcoming
                },
                modifier = Modifier.heightIn(min = 48.dp)
                    .then(
                        if (onSelectionChange == null) {
                            Modifier.clickable(enabled = canSeek, role = Role.Button, onClickLabel = seekLineLabel) {
                                playback.seekTo(lyricSeekPositionMs(line.startMs, offsetMs))
                                following = true
                            }
                        } else {
                            // Selama mode pilih, ketukan mengubah pilihan dan tidak pernah melakukan seek.
                            Modifier
                                .selectedLyricLine(selection?.contains(index) == true, accent)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClickLabel = if (selecting) toggleLineLabel else seekLineLabel.takeIf { canSeek },
                                    onLongClickLabel = selectLineLabel,
                                    onLongClick = { onSelectionChange(startSelection(index)) },
                                    onClick = {
                                        if (selection != null) {
                                            onSelectionChange(selection.tap(index))
                                        } else if (canSeek) {
                                            playback.seekTo(lyricSeekPositionMs(line.startMs, offsetMs))
                                            following = true
                                        }
                                    },
                                )
                        },
                    )
                    .semantics {
                        selected = if (selection != null) index in selection else current
                        if (current) {
                            stateDescription = activeLineLabel
                            liveRegion = LiveRegionMode.Polite
                        }
                    },
                timing = timing,
                positionMs = if (timing != null || (background != null && useKaraoke)) positionMs else null,
                romanization = line.romanization,
                translation = line.translationFor(language.tag),
                lineAlignment = lineAlignments[index],
                background = background,
                showBackground = showBackground,
                backgroundNextStartMs = backgroundEndFallback,
            )
        }
    }
    var lastScrollDiscontinuity by remember(lines, playback) { mutableStateOf(discontinuityVersion) }
    LaunchedEffect(active, discontinuityVersion, following, instantScroll, selecting) {
        // Selama mode pilih, daftar tidak mengikuti lagu agar baris yang sedang dipilih tidak bergeser.
        if (!following || selecting || lines.isEmpty()) return@LaunchedEffect
        val snap = snapToActive || discontinuityVersion != lastScrollDiscontinuity || instantScroll
        snapToActive = false
        lastScrollDiscontinuity = discontinuityVersion
        val target = active.coerceAtLeast(0)
        if (target != list.firstVisibleItemIndex || list.firstVisibleItemScrollOffset != 0) {
            if (snap) list.scrollToItem(target) else list.animateScrollToItem(target)
        }
    }
}

/** Ruang di bawah daftar lirik agar baris terakhir tidak tertutup bilah pilihan. */
private val SELECTION_BAR_CLEARANCE = 96.dp

/** Jarak latar sorotan baris terpilih keluar dari batas baris, agar teks tidak menempel pada garis kiri. */
private val SELECTED_LINE_BLEED = 10.dp

/** Latar aksen tipis dan garis kiri 3 dp untuk baris yang masuk pilihan kartu lirik. */
private fun Modifier.selectedLyricLine(selected: Boolean, accent: Color): Modifier =
    if (!selected) {
        this
    } else {
        drawBehind {
            val bleed = SELECTED_LINE_BLEED.toPx()
            val corner = CornerRadius(8.dp.toPx())
            drawRoundRect(
                accent.copy(alpha = .18f),
                topLeft = Offset(-bleed, 0f),
                size = Size(size.width + 2 * bleed, size.height),
                cornerRadius = corner,
            )
            drawRoundRect(
                accent,
                topLeft = Offset(-bleed, 0f),
                size = Size(3.dp.toPx(), size.height),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }
    }

/**
 * Bilah bawah mode pilih: "N baris dipilih · X dtk", catatan bila klip dipotong 15 dtk, tombol tutup, dan
 * Bagikan. Lirik `Plain` tidak punya durasi, jadi hanya jumlah barisnya yang tampil.
 */
@Composable
private fun LyricSelectionBar(
    selection: LineSelection,
    spec: LyricCardSpec?,
    onClose: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = appPlural(Res.plurals.lyric_card_lines_selected, selection.size, selection.size)
    val summary = if (spec != null && spec.videoAvailable) {
        val seconds = ((spec.durationMs + 500) / 1_000).toInt()
        "$count · ${appString(Res.string.lyric_card_seconds, seconds)}"
    } else {
        count
    }
    val trimmed = spec != null && spec.videoAvailable && spec.lines.maxOf { it.endMs } + CARD_PAD_MS > spec.clipEndMs
    Surface(
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(SenadaIcons.Close, contentDescription = appString(Res.string.lyric_card_selection_close))
            }
            Column(
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(summary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (trimmed) {
                    Text(
                        appString(Res.string.lyric_card_trimmed, (MAX_CLIP_MS / 1_000).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Button(onClick = onShare, enabled = spec != null, modifier = Modifier.minTouchTarget()) {
                Text(appString(Res.string.lyric_card_share))
            }
        }
    }
}
