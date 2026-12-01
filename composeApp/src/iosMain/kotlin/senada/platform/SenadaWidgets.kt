package senada.platform

import coil3.PlatformContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import senada.widget.WidgetCommand
import senada.widget.WidgetLinkInbox
import senada.widget.perform
import senada.widget.startHomeWidgets

/**
 * Jembatan widget untuk Swift (`SenadaWidgets.shared`). Swift menyimpan snapshot ke App Group dan
 * memuat ulang WidgetKit; Kotlin hanya menyusun isinya dan menjalankan tombol serta tautan.
 */
object SenadaWidgets {
    private val scope = MainScope()
    private var publisher: ((String) -> Unit)? = null
    private var lastJson: String? = null
    private var job: Job? = null

    /** Dipanggil sekali dari `SenadaApp.init()`; snapshot dikirim di main thread. */
    fun setPublisher(publisher: (String) -> Unit) {
        this.publisher = publisher
        lastJson?.let(publisher)
        if (job != null) return
        job = startHomeWidgets(PlatformContext.INSTANCE, IosPlayback.controller, scope) { snapshot ->
            val json = snapshot.toJson()
            lastJson = json
            this.publisher?.invoke(json)
        }
    }

    /** Tombol widget dari AppIntent; boleh dipanggil dari thread mana pun. */
    fun perform(command: String) {
        val parsed = WidgetCommand.parse(command) ?: return
        scope.launch { IosPlayback.controller.perform(parsed) }
    }

    /** Tautan `senada://` dari widget; UI membukanya begitu siap. */
    fun openUrl(url: String): Boolean = WidgetLinkInbox.offer(url)
}
