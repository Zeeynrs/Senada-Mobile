package senada.platform

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModel
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import senada.app.SenadaApp
import senada.app.IncomingMusicLinks
import senada.widget.WidgetLinkInbox

class MainActivity : ComponentActivity() {
    private var sessionConnection: ListenableFuture<MediaController>? = null
    private val sharedLinks: IncomingMusicLinksViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val playback = AndroidPlayback.get(this)
        val library = AndroidLibrary.get(this)
        if (savedInstanceState == null) receiveIntent(intent)
        setContent {
            SenadaApp(playback.controller, library, playback.audioEffects, incomingMusicLinks = sharedLinks.links)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receiveIntent(intent)
    }

    private fun receiveIntent(intent: Intent) {
        // Tautan widget hanya datang lewat intent eksplisit dari widget Senada sendiri.
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(WidgetLinkInbox::offer)
        receiveSharedText(intent)
    }

    private fun receiveSharedText(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }.getOrNull()
        sharedLinks.links.offer(text.orEmpty())
    }

    override fun onStart() {
        super.onStart()
        // Terhubung ke PlaybackService agar sesi media siap sebelum audio dimulai.
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        sessionConnection = MediaController.Builder(this, token).buildAsync()
    }

    override fun onStop() {
        AndroidPlayback.get(this).controller.saveQueueNow()
        sessionConnection?.let(MediaController::releaseFuture)
        sessionConnection = null
        super.onStop()
    }
}

internal class IncomingMusicLinksViewModel : ViewModel() {
    val links = IncomingMusicLinks()
}
