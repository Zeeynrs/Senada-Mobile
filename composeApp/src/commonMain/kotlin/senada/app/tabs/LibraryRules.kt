package senada.app.tabs

internal const val LIBRARY_SHELF_LIMIT = 12

private val PrimaryLibraryChips = listOf(
    LibraryFilter.All,
    LibraryFilter.Playlists,
    LibraryFilter.Artists,
)

/** Tiga chip utama di kepala tab Koleksi. */
internal fun primaryChips(): List<LibraryFilter> = PrimaryLibraryChips

/** Benar untuk keempat halaman pintasan yang dibuka lewat deret pil di Semua. */
internal fun LibraryFilter.isShortcutPage(): Boolean = when (this) {
    LibraryFilter.Favorites,
    LibraryFilter.Offline,
    LibraryFilter.History,
    LibraryFilter.Imported -> true
    LibraryFilter.All,
    LibraryFilter.Playlists,
    LibraryFilter.Artists -> false
}

/** Daftar chip yang tampil: tiga chip utama, ditambah [current] bila ia halaman pintasan. */
internal fun visibleChips(current: LibraryFilter): List<LibraryFilter> =
    if (current.isShortcutPage()) PrimaryLibraryChips + current else PrimaryLibraryChips

/** Tujuan tombol kembali di tab Koleksi: kembali ke Semua dari tampilan lain, atau null di Semua. */
internal fun libraryBackTarget(current: LibraryFilter): LibraryFilter? =
    if (current == LibraryFilter.All) null else LibraryFilter.All

/** Memotong daftar rak hingga [limit] item sesuai urutan aslinya. */
internal fun <T> shelfItems(items: List<T>, limit: Int = LIBRARY_SHELF_LIMIT): List<T> =
    items.take(limit.coerceAtLeast(0))
