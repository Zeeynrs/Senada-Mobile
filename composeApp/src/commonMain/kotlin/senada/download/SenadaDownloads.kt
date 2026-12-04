package senada.download

/**
 * Pengelola unduhan untuk seluruh proses aplikasi. Dibuat oleh platform bersama library, sebelum layar
 * pertama tampil; pemutar membacanya saat mencari alamat audio.
 */
internal object SenadaDownloads {
    var manager: DownloadManager? = null
}
