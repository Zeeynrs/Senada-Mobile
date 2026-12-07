package senada.share

import senada.lyrics.KaraokeTiming
import senada.lyrics.LyricsDocument
import senada.lyrics.karaokeTiming
import senada.lyrics.lyricSeekPositionMs
import senada.model.Track

/** Jumlah baris lirik terbanyak dalam satu kartu. */
internal const val MAX_CARD_LINES = 4

/** Jeda sebelum baris pertama dan sesudah baris terakhir di klip. */
internal const val CARD_PAD_MS = 500L

/** Panjang klip terbanyak. Klip yang lebih panjang dipotong di akhir. */
internal const val MAX_CLIP_MS = 15_000L

/** Lama baris tanpa `endMs` dan tanpa baris berikutnya, misalnya baris terakhir lagu. */
internal const val FALLBACK_LINE_MS = 5_000L

/**
 * Rentang baris lirik berurutan yang dipilih untuk kartu, berupa indeks [first]..[last].
 * [anchor] adalah baris yang ditekan lama; ketukan berikutnya memperluas rentang dari sana.
 */
internal data class LineSelection(val anchor: Int, val first: Int, val last: Int) {
    val size: Int get() = last - first + 1

    operator fun contains(index: Int): Boolean = index in first..last
}

/** Mode pilih dimulai dari satu baris yang ditekan lama. */
internal fun startSelection(index: Int): LineSelection = LineSelection(index, index, index)

/**
 * Pilihan setelah baris [index] diketuk.
 *
 * Ketukan pada tepi rentang melepas baris itu; bila itu baris satu-satunya, hasilnya `null` dan mode pilih
 * ditutup. Ketukan lain membuat rentang dari [LineSelection.anchor] sampai [index]. Bila lebih dari
 * [MAX_CARD_LINES], yang tersisa adalah baris yang diketuk dan baris-baris sebelumnya ke arah anchor.
 */
internal fun LineSelection.tap(index: Int): LineSelection? = when {
    index == first && index == last -> null
    index == last -> copy(last = last - 1)
    index == first -> copy(first = first + 1)
    index > anchor -> copy(first = maxOf(anchor, index - MAX_CARD_LINES + 1), last = index)
    else -> copy(first = index, last = minOf(anchor, index + MAX_CARD_LINES - 1))
}

/**
 * Satu baris terpilih di kartu, dalam waktu lirik.
 * [timing] `null` untuk lirik tidak sinkron; baris seperti itu digambar penuh tanpa sorotan.
 */
internal data class CardLine(
    val text: String,
    val timing: KaraokeTiming?,
    val startMs: Long,
    val endMs: Long,
)

/**
 * Isi kartu lirik dan rentang klipnya. Semua waktu adalah waktu lirik; ubah ke waktu audio dengan [audioRange].
 * [before] dan [after] adalah baris konteks redup di sekitar pilihan, `null` di tepi lagu.
 */
internal data class LyricCardSpec(
    val title: String,
    val artists: String,
    val artworkUrl: String?,
    val before: String?,
    val lines: List<CardLine>,
    val after: String?,
    val clipStartMs: Long,
    val clipEndMs: Long,
    val videoAvailable: Boolean,
) {
    val durationMs: Long get() = clipEndMs - clipStartMs
}

/**
 * Menyusun kartu dari [selection] pada [document].
 *
 * Hasilnya `null` untuk lirik instrumental atau tidak tersedia, dan untuk pilihan di luar baris dokumen atau
 * lebih dari [MAX_CARD_LINES] baris. Lirik `Plain` hanya bisa menjadi gambar: tanpa waktu dan tanpa klip.
 */
internal fun lyricCardSpec(track: Track, document: LyricsDocument, selection: LineSelection): LyricCardSpec? {
    val texts = when (document) {
        is LyricsDocument.Synced -> document.lines.map { it.text }
        is LyricsDocument.Plain -> document.lines
        LyricsDocument.Instrumental, LyricsDocument.Unavailable -> return null
    }
    if (selection.first < 0 || selection.last >= texts.size || selection.size !in 1..MAX_CARD_LINES) return null

    val lines = (selection.first..selection.last).map { index ->
        when (document) {
            is LyricsDocument.Synced -> {
                val line = document.lines[index]
                val nextStartMs = document.lines.getOrNull(index + 1)?.startMs
                // Akhir baris harus sesudah awalnya, agar klip tidak berdurasi 0 atau tak berujung.
                val endMs = line.endMs?.takeIf { it > line.startMs }
                    ?: nextStartMs?.takeIf { it > line.startMs }
                    ?: (line.startMs + FALLBACK_LINE_MS)
                CardLine(line.text, karaokeTiming(line, nextStartMs), line.startMs, endMs)
            }
            else -> CardLine(texts[index], timing = null, startMs = 0L, endMs = 0L)
        }
    }

    val synced = document is LyricsDocument.Synced
    val clipStartMs = if (synced) (lines.first().startMs - CARD_PAD_MS).coerceAtLeast(0L) else 0L
    val clipEndMs = if (synced) {
        minOf(lines.maxOf { it.endMs } + CARD_PAD_MS, clipStartMs + MAX_CLIP_MS)
    } else {
        0L
    }
    return LyricCardSpec(
        title = track.title,
        artists = track.artists.joinToString(),
        artworkUrl = track.artworkUrl,
        before = texts.getOrNull(selection.first - 1),
        lines = lines,
        after = texts.getOrNull(selection.last + 1),
        clipStartMs = clipStartMs,
        clipEndMs = clipEndMs,
        videoAvailable = synced,
    )
}

/**
 * Rentang klip dalam waktu audio untuk offset lirik [offsetMs] lagu ini, sama seperti seek dari layar lirik,
 * sehingga suara di video sejajar dengan sorotan.
 */
internal fun LyricCardSpec.audioRange(offsetMs: Int): LongRange =
    lyricSeekPositionMs(clipStartMs, offsetMs)..lyricSeekPositionMs(clipEndMs, offsetMs)

/** Waktu lirik untuk kartu gambar: pertengahan baris terakhir yang dipilih, saat sorotan sedang berjalan. */
internal fun LyricCardSpec.imageTimeMs(): Long {
    val last = lines.last()
    return (last.startMs + last.endMs) / 2
}
