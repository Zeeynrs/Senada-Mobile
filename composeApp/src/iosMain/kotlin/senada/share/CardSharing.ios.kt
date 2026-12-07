@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package senada.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import kotlin.coroutines.resume
import kotlinx.cinterop.useContents
import kotlinx.coroutines.suspendCancellableCoroutine
import okio.Path
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSURL
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetChangeRequest
import platform.Photos.PHAuthorizationStatus
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusNotDetermined
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

/** Bagikan lewat `UIActivityViewController` dan simpan ke Foto dengan izin tambah saja. */
@Composable
internal actual fun rememberCardSharing(): CardSharing = remember { IosCardSharing() }

private class IosCardSharing : CardSharing {
    override suspend fun share(file: Path, mimeType: String, text: String) {
        val url = NSURL.fileURLWithPath(file.toString())
        val controller = UIActivityViewController(activityItems = listOf(url, text), applicationActivities = null)
        suspendCancellableCoroutine { continuation ->
            controller.completionWithItemsHandler = { _, _, _, _ ->
                if (continuation.isActive) continuation.resume(Unit)
            }
            continuation.invokeOnCancellation { controller.dismissViewControllerAnimated(true, null) }
            val presenter = topViewController()
            if (presenter == null) {
                continuation.resume(Unit)
            } else {
                // iPad menampilkan lembar bagikan sebagai popover yang wajib punya jangkar.
                controller.popoverPresentationController?.let { popover ->
                    val view = presenter.view
                    popover.sourceView = view
                    popover.sourceRect = view.bounds.useContents { CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0) }
                }
                presenter.presentViewController(controller, animated = true, completion = null)
            }
        }
    }

    override suspend fun saveToGallery(file: Path, mimeType: String): Boolean {
        if (!requestAddOnlyAccess()) return false
        val url = NSURL.fileURLWithPath(file.toString())
        val video = mimeType.startsWith("video/")
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges({
                if (video) {
                    PHAssetChangeRequest.creationRequestForAssetFromVideoAtFileURL(url)
                } else {
                    PHAssetChangeRequest.creationRequestForAssetFromImageAtFileURL(url)
                }
                Unit
            }) { success, _ -> continuation.resume(success) }
        }
    }

    private suspend fun requestAddOnlyAccess(): Boolean {
        val current = PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelAddOnly)
        if (current != PHAuthorizationStatusNotDetermined) return allowsAdding(current)
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
                continuation.resume(allowsAdding(status))
            }
        }
    }

    private fun allowsAdding(status: PHAuthorizationStatus): Boolean =
        status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited

    private fun topViewController(): UIViewController? {
        var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (controller?.presentedViewController != null) {
            controller = controller.presentedViewController
        }
        return controller
    }
}

internal actual fun encodePng(image: ImageBitmap): ByteArray {
    val skiaImage = Image.makeFromBitmap(image.asSkiaBitmap())
    try {
        return checkNotNull(skiaImage.encodeToData(EncodedImageFormat.PNG)).bytes
    } finally {
        skiaImage.close()
    }
}
