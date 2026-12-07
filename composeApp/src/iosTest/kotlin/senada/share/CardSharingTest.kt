package senada.share

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.test.Test
import kotlin.test.assertContentEquals

/**
 * Di iOS karena `actual` Android butuh `android.graphics.Bitmap`, yang tidak tersedia di
 * `androidUnitTest` (JVM tanpa Robolectric).
 */
class CardSharingTest {
    @Test
    fun encodePngProducesPngSignature() {
        val png = encodePng(ImageBitmap(4, 4))

        val signature = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertContentEquals(signature, png.copyOfRange(0, 8))
    }
}
