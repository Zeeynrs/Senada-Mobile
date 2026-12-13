package senada.app.tabs

internal enum class SearchContent {
    Browse,
    History,
    Results,
}

internal const val MOOD_TILE_LIMIT = 8

/** Memilih isi tab Cari: hasil saat ada teks, riwayat saat fokus dan ada riwayat, selain itu Jelajah. */
internal fun searchContent(query: String, focused: Boolean, hasHistory: Boolean): SearchContent = when {
    query.isNotBlank() -> SearchContent.Results
    focused && hasHistory -> SearchContent.History
    else -> SearchContent.Browse
}

/** Membatasi jumlah kotak Suasana & genre sampai pengguna membuka semuanya. */
internal fun <T> visibleMoods(moods: List<T>, expanded: Boolean, limit: Int = MOOD_TILE_LIMIT): List<T> =
    if (expanded) moods else moods.take(limit.coerceAtLeast(0))

/** Indeks gradien stabil dalam 0 until [size] berdasarkan nama suasana; nama kosong menghasilkan 0. */
internal fun moodPaletteIndex(title: String, size: Int = 6): Int {
    if (size <= 0 || title.isEmpty()) return 0
    var hash = 0
    for (ch in title) {
        hash = 31 * hash + ch.code
    }
    return hash.mod(size)
}
