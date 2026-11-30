package senada.catalog.dailymix

import kotlin.math.abs
import kotlin.random.Random
import kotlinx.datetime.LocalDate
import senada.catalog.youtube.RadioEntry
import senada.catalog.youtube.YOUTUBE_MUSIC_SOURCE
import senada.catalog.youtube.interleave
import senada.catalog.youtube.pickDiscoverSeeds
import senada.catalog.youtube.videoIdOf
import senada.model.Track

internal const val MAX_DAILY_MIXES = 3
internal const val DAILY_MIX_TRACK_LIMIT = 27

/** Nomor judul disimpan agar nama mix mengikuti bahasa aplikasi saat ditampilkan. */
internal data class DailyMix(
    val date: LocalDate,
    val titleNumber: Int,
    val artists: List<String>,
    val artworkUrl: String?,
    val tracks: List<Track>,
) {
    val id: String get() = "daily-mix:$date:$titleNumber"
}

/** Lagu yang telah diputar atau difavoritkan, beserta hitungan putar terbaru. */
internal data class DailyMixLibrary(
    val history: List<Track>,
    val favorites: List<Track>,
    val recentPlayCounts: List<Pair<Track, Int>> = emptyList(),
) {
    val familiar: List<Track> = (history + recentPlayCounts.map { it.first } + favorites)
        .filter(Track::isDailyMixTrack)
        .distinctBy(Track::id)
}

private data class DailyMixAnchor(val artist: String, val seed: Track) {
    val videoId: String get() = checkNotNull(videoIdOf(seed))
}

private data class AnchorRadio(val anchor: DailyMixAnchor, val tracks: List<Track>)

internal fun Track.isDailyMixTrack(): Boolean =
    source == YOUTUBE_MUSIC_SOURCE && !videoIdOf(this).isNullOrBlank()

private fun artistKey(artist: String): String = artist.trim().lowercase()

private fun Track.hasArtist(key: String): Boolean = artists.any { artistKey(it) == key }

/** Memakai skor Discover dan hasil radio yang sudah ada untuk mencari artis dengan selera yang berbeda. */
private class DailyMixAnchorPicker(library: DailyMixLibrary, private val date: LocalDate) {
    private val ranked = if (library.history.isEmpty() && library.recentPlayCounts.isEmpty()) {
        emptyList()
    } else {
        pickDiscoverSeeds(
            history = library.history.filter(Track::isDailyMixTrack),
            favorites = library.favorites.filter(Track::isDailyMixTrack),
            recentPlayCounts = library.recentPlayCounts.filter { it.first.isDailyMixTrack() },
            maxArtists = Int.MAX_VALUE,
            maxSongs = 0,
        ).artistNames
    }
    private val songsByArtist = library.familiar
        .flatMap { track -> track.artists.map(::artistKey).distinct().map { it to track } }
        .groupBy({ it.first }, { it.second })

    fun next(previous: List<AnchorRadio>): DailyMixAnchor? {
        val usedSeeds = previous.map { it.anchor.seed.id }.toSet()
        val usedArtists = previous.map { artistKey(it.anchor.artist) }.toSet()
        val radioArtists = previous.flatMap(AnchorRadio::tracks).distinctBy(Track::id)
            .flatMap { track -> track.artists.map(::artistKey).distinct() }
            .groupingBy { it }.eachCount()
        val candidates = ranked.mapNotNull { artist ->
            val key = artistKey(artist)
            val songs = songsByArtist[key].orEmpty().filter { it.id !in usedSeeds }
            if (key in usedArtists || songs.isEmpty()) return@mapNotNull null
            val independent = songs.filter { track -> usedArtists.none(track::hasArtist) }
            Candidate(artist, songs, independent, radioArtists[key] ?: 0)
        }
        // Satu lagu dapat kebetulan muncul di radio; kemunculan berulang menandakan selera yang berdekatan.
        val chosen = candidates.firstOrNull { it.independent.isNotEmpty() && it.radioAppearances < 2 }
            ?: candidates.firstOrNull { it.independent.isNotEmpty() }
            ?: candidates.firstOrNull() ?: return null
        val seedSongs = chosen.independent.ifEmpty { chosen.songs }
        val seedIndex = (date.toEpochDays().toLong() + previous.size).mod(seedSongs.size.toLong()).toInt()
        return DailyMixAnchor(chosen.artist, seedSongs[seedIndex])
    }

    private data class Candidate(
        val artist: String,
        val songs: List<Track>,
        val independent: List<Track>,
        val radioAppearances: Int,
    )
}

/** Membuat mix dari lagu yang dikenal dan satu radio per jangkar, dengan urutan tetap untuk tanggal yang sama. */
internal suspend fun buildDailyMixes(
    date: LocalDate,
    library: DailyMixLibrary,
    maxAnchors: Int = MAX_DAILY_MIXES,
    radio: suspend (String) -> List<RadioEntry>,
): List<DailyMix> {
    val picker = DailyMixAnchorPicker(library, date)
    val radios = mutableListOf<AnchorRadio>()
    while (radios.size < maxAnchors.coerceAtMost(MAX_DAILY_MIXES)) {
        val anchor = picker.next(radios) ?: break
        val tracks = radio(anchor.videoId).map(RadioEntry::track).filter(Track::isDailyMixTrack)
        radios += AnchorRadio(anchor, tracks)
    }
    return composeDailyMixes(date, library.familiar, radios)
}

private fun composeDailyMixes(
    date: LocalDate,
    knownTracks: List<Track>,
    radios: List<AnchorRadio>,
): List<DailyMix> {
    val knownIds = knownTracks.map(Track::id).toSet()
    val seedIds = radios.map { it.anchor.seed.id }.toSet()
    val anchorKeys = radios.map { artistKey(it.anchor.artist) }.toSet()
    val newTracks = shareRadioTracks(radios.map { radio -> radio.tracks.filter { it.id !in knownIds } })
    val usedIds = mutableSetOf<String>()
    return buildList {
        for ((index, radio) in radios.withIndex()) {
            val anchor = radio.anchor
            val anchorKey = artistKey(anchor.artist)
            val random = Random(date.toEpochDays().toLong() * MAX_DAILY_MIXES + size)
            val related = radio.tracks.flatMap(Track::artists).map(::artistKey)
                .filter { it.isNotEmpty() && it !in anchorKeys }.toSet()
            val familiar = knownTracks.filter { track ->
                track.id !in usedIds && track.id !in seedIds && (track.hasArtist(anchorKey) ||
                    track.artists.any { artistKey(it) in related })
            }.shuffled(random)
            val tracks = selectMixTracks(
                familiar = listOf(anchor.seed) + familiar,
                discoveries = newTracks[index].exclusive.shuffled(random) + newTracks[index].shared.shuffled(random),
                anchorKey = anchorKey,
            )
            if (tracks.isEmpty()) continue

            usedIds += tracks.map(Track::id)
            add(
                DailyMix(
                    date = date,
                    titleNumber = size + 1,
                    artists = mixArtists(anchor.artist, tracks),
                    artworkUrl = anchor.seed.artworkUrl ?: tracks.firstNotNullOfOrNull(Track::artworkUrl),
                    tracks = tracks,
                ),
            )
        }
    }
}

private data class RadioPool(val exclusive: List<Track>, val shared: List<Track>)

/** Membagi hasil yang tumpang tindih ke jangkar dengan stok lebih sedikit dan mendahulukan hasil unik. */
private fun shareRadioTracks(radios: List<List<Track>>): List<RadioPool> {
    val choices = radios.map { tracks -> tracks.associateBy(Track::id) }
    val owners = mutableMapOf<String, MutableList<Int>>()
    choices.forEachIndexed { index, tracks ->
        tracks.keys.forEach { id -> owners.getOrPut(id) { mutableListOf() }.add(index) }
    }
    val exclusive = choices.map { tracks -> tracks.values.filter { owners.getValue(it.id).size == 1 } }
    val shared = List(radios.size) { mutableListOf<Track>() }
    for ((id, indexes) in owners) {
        if (indexes.size == 1) continue
        val best = indexes.minBy { exclusive[it].size + shared[it].size }
        shared[best] += choices[best].getValue(id)
    }
    return exclusive.mapIndexed { index, tracks -> RadioPool(tracks, shared[index]) }
}

/** Mencari ukuran terbesar dengan 30–40% lagu familier jika tersedia dan batas sepertiga untuk jangkar. */
private fun selectMixTracks(familiar: List<Track>, discoveries: List<Track>, anchorKey: String): List<Track> {
    val maxTotal = minOf(DAILY_MIX_TRACK_LIMIT, familiar.size + discoveries.size)
    for (total in maxTotal downTo 2) {
        val anchorCap = (total / 3).coerceAtLeast(1)
        val maxFamiliar = minOf(familiar.size, (total * 2 / 5).coerceAtLeast(1))
        val idealFamiliar = (total / 3).coerceAtLeast(1)
        val counts = (maxOf(1, total - discoveries.size)..maxFamiliar).sortedBy {
            abs(it - idealFamiliar)
        }
        for (count in counts) {
            val known = familiar.takeWithArtistCap(count, anchorKey, anchorCap)
            if (known.size < count) continue
            val new = discoveries.takeWithArtistCap(total - count, anchorKey, anchorCap - known.count { it.hasArtist(anchorKey) })
            if (new.size + known.size == total) {
                val split = new.withIndex().partition { it.index % 2 == 0 }
                return interleave(listOf(known, split.first.map { it.value }, split.second.map { it.value }))
            }
        }
    }
    return emptyList()
}

private fun List<Track>.takeWithArtistCap(count: Int, anchorKey: String, cap: Int): List<Track> = buildList {
    var anchorCount = 0
    for (track in this@takeWithArtistCap) {
        if (size == count) break
        if (track.hasArtist(anchorKey)) {
            if (anchorCount == cap) continue
            anchorCount++
        }
        add(track)
    }
}

private fun mixArtists(anchor: String, tracks: List<Track>): List<String> {
    val byName = tracks.flatMap(Track::artists).map(String::trim).filter(String::isNotEmpty).groupBy(::artistKey)
    val otherArtists = byName.filterKeys { it != artistKey(anchor) }.values.sortedByDescending { it.size }
    // Tiga nama ditampilkan; nama keempat menandakan masih ada artis lain.
    return listOf(anchor) + otherArtists.take(3).map { it.first() }
}
