package senada.app.shell

/** Mode cari dock aktif hanya di akar tab Cari (tidak sedang membuka halaman katalog). */
internal fun dockSearchMode(destination: AppDestination, catalogDepth: Int): Boolean =
    destination == AppDestination.Search && catalogDepth == 0

/** Mencatat tab utama terakhir sebelum membuka Cari agar tombol bulat dan kembali konsisten. */
internal fun nextReturnTab(previous: AppDestination, newDestination: AppDestination): AppDestination =
    when (newDestination) {
        AppDestination.Home,
        AppDestination.Library,
        AppDestination.Profile,
        -> newDestination
        AppDestination.Search -> previous
    }

/** Tujuan kembali di akar Cari; null di tempat lain agar alur kembali biasa berjalan. */
internal fun searchBackTarget(searchRoot: Boolean, returnTab: AppDestination): AppDestination? =
    if (searchRoot) returnTab else null

/** Deret filter mengapung di atas kolom cari hanya saat mode cari aktif dan keyboard terbuka. */
internal fun filtersFloatAboveField(searchMode: Boolean, imeVisible: Boolean): Boolean =
    searchMode && imeVisible

/** Mini player di mode cari tampil bila ada antrean dan keyboard sedang tertutup. */
internal fun searchMiniPlayerVisible(hasQueue: Boolean, imeVisible: Boolean): Boolean =
    hasQueue && !imeVisible
