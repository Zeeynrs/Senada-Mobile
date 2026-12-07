package senada.share

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import okio.Path

/** Membagikan atau menyimpan file kartu lirik (PNG atau MP4) lewat fasilitas sistem. */
internal interface CardSharing {
    /** Membuka lembar bagikan sistem dengan [file] dan [text]; kembali setelah lembar ditutup. */
    suspend fun share(file: Path, mimeType: String, text: String)

    /** true bila tersimpan; false bila izin ditolak atau gagal. */
    suspend fun saveToGallery(file: Path, mimeType: String): Boolean
}

@Composable
internal expect fun rememberCardSharing(): CardSharing

/** Mengodekan [image] sebagai PNG. */
internal expect fun encodePng(image: ImageBitmap): ByteArray
