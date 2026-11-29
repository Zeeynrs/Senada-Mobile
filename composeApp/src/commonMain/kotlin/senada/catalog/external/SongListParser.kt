package senada.catalog.external

import kotlin.math.roundToLong
import senada.app.UiText
import senada.catalog.ExternalTrack
import senada.catalog.PlaylistImportException
import senada.resources.Res
import senada.resources.playlist_text_invalid_csv
import senada.resources.playlist_text_no_tracks
import senada.resources.playlist_text_too_large

internal enum class SongListOrder { ArtistFirst, TitleFirst }

internal const val SONG_LIST_MAX_SIZE = 512 * 1024

/** Membaca daftar teks atau CSV. Urutan manual hanya berlaku untuk teks tanpa header CSV. */
internal fun parseSongList(text: String, order: SongListOrder = SongListOrder.ArtistFirst): List<ExternalTrack> {
    if (text.length > SONG_LIST_MAX_SIZE) throw songListTooLarge()
    val input = text.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
    val firstLine = input.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val csv = CSV_DELIMITERS.firstNotNullOfOrNull { delimiter ->
        val columns = try {
            readCsvRows(firstLine, delimiter).firstOrNull()
        } catch (_: PlaylistImportException) {
            null
        } ?: return@firstNotNullOfOrNull null
        CsvColumns.from(columns)?.let { delimiter to it }
    }
    val tracks = if (csv == null) {
        input.lineSequence().mapIndexedNotNull { index, line -> parsePlainTrack(index, line, order) }.toList()
    } else {
        val (delimiter, columns) = csv
        readCsvRows(input, delimiter).drop(1).mapIndexedNotNull { index, row -> columns.read(index, row) }.toList()
    }
    if (tracks.isEmpty()) throw PlaylistImportException(UiText.Resource(Res.string.playlist_text_no_tracks))
    return tracks
}

internal fun songListTooLarge() = PlaylistImportException(UiText.Resource(Res.string.playlist_text_too_large))

private fun parsePlainTrack(index: Int, line: String, order: SongListOrder): ExternalTrack? {
    val separator = if (order == SongListOrder.ArtistFirst) {
        line.indexOf(PLAIN_SEPARATOR)
    } else {
        line.lastIndexOf(PLAIN_SEPARATOR)
    }
    if (separator < 0) return null
    val left = line.substring(0, separator).trim()
    val right = line.substring(separator + PLAIN_SEPARATOR.length).trim()
    if (left.isEmpty() || right.isEmpty()) return null
    val (artist, title) = if (order == SongListOrder.ArtistFirst) left to right else right to left
    return ExternalTrack("text:$index", title, splitArtists(artist))
}

private data class CsvColumns(
    val title: Int,
    val artist: Int,
    val album: Int,
    val duration: Int,
    val milliseconds: Boolean,
) {
    fun read(index: Int, row: List<String>): ExternalTrack? {
        val titleText = row.getOrNull(title)?.takeIf { it.isNotBlank() } ?: return null
        return ExternalTrack(
            id = "text:$index",
            title = titleText,
            artists = splitArtists(row.getOrNull(artist).orEmpty()),
            album = row.getOrNull(album).orEmpty(),
            durationMs = row.getOrNull(duration)?.let { parseDuration(it, milliseconds) },
        )
    }

    companion object {
        fun from(header: List<String>): CsvColumns? {
            val names = header.map { it.lowercase().replace(HEADER_PUNCTUATION, "") }
            val title = names.indexOfFirst { it in TITLE_HEADERS }
            if (title < 0) return null
            val duration = names.indexOfFirst { it in MILLIS_HEADERS || it in SECONDS_HEADERS }
            return CsvColumns(
                title = title,
                artist = names.indexOfFirst { it in ARTIST_HEADERS },
                album = names.indexOfFirst { it in ALBUM_HEADERS },
                duration = duration,
                milliseconds = names.getOrNull(duration) in MILLIS_HEADERS,
            )
        }
    }
}

/** Tanda kutip ganda melindungi pemisah dan baris baru. Dua tanda kutip di dalamnya menjadi satu. */
private fun readCsvRows(input: String, delimiter: Char): Sequence<List<String>> = sequence {
    var row = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var closedQuote = false
    var index = 0

    fun finishField() {
        row += field.toString().trim()
        field.clear()
        closedQuote = false
    }

    while (index < input.length) {
        val ch = input[index++]
        when {
            quoted && ch == '"' -> {
                if (input.getOrNull(index) == '"') {
                    field.append('"')
                    index++
                } else {
                    quoted = false
                    closedQuote = true
                }
            }
            quoted -> field.append(ch)
            ch == delimiter -> finishField()
            ch == '\n' -> {
                finishField()
                if (row.any { it.isNotBlank() }) yield(row)
                row = mutableListOf()
            }
            closedQuote && !ch.isWhitespace() -> throw invalidCsv()
            closedQuote -> Unit
            ch == '"' && field.isBlank() -> {
                field.clear()
                quoted = true
            }
            else -> field.append(ch)
        }
    }
    if (quoted) throw invalidCsv()
    finishField()
    if (row.any { it.isNotBlank() }) yield(row)
}

private fun parseDuration(value: String, milliseconds: Boolean): Long? {
    val millis = if (':' in value) {
        val parts = value.split(':').map { it.toDoubleOrNull() ?: return null }
        if (parts.size !in 2..3 || parts.first() < 0 || parts.drop(1).any { it < 0 || it >= 60 }) return null
        parts.fold(0.0) { seconds, part -> seconds * 60 + part } * 1_000
    } else {
        val amount = value.toDoubleOrNull() ?: return null
        if (milliseconds) amount else amount * 1_000
    }
    return millis.takeIf { it > 0 && it < Long.MAX_VALUE.toDouble() }?.roundToLong()
}

private fun splitArtists(artists: String): List<String> = artists.split(';').map(String::trim).filter(String::isNotEmpty)

private fun invalidCsv() = PlaylistImportException(UiText.Resource(Res.string.playlist_text_invalid_csv))

private const val PLAIN_SEPARATOR = " - "
private val CSV_DELIMITERS = listOf(',', ';', '\t')
private val HEADER_PUNCTUATION = Regex("[^a-z0-9]")
private val TITLE_HEADERS = setOf("title", "name", "track", "trackname", "tracktitle", "song", "songname", "songtitle")
private val ARTIST_HEADERS = setOf("artist", "artists", "artistname", "artistnames", "trackartist", "trackartists", "trackartistnames")
private val ALBUM_HEADERS = setOf("album", "albumname", "albumtitle")
private val MILLIS_HEADERS = setOf("ms", "durationms", "trackdurationms", "lengthms", "durationmilliseconds", "trackdurationmilliseconds")
private val SECONDS_HEADERS = setOf("duration", "durations", "durationsec", "durationseconds", "trackduration", "trackdurationseconds", "length", "lengthseconds")
