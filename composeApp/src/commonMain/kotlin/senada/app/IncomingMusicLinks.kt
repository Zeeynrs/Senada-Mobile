package senada.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Menyimpan kiriman terakhir sampai UI selesai menanganinya, termasuk saat mulai dingin. */
internal class IncomingMusicLinks {
    class Request(val text: String)

    private val mutablePending = MutableStateFlow<Request?>(null)
    val pending = mutablePending.asStateFlow()

    fun offer(text: String) {
        mutablePending.value = Request(text)
    }

    fun consume(request: Request) {
        mutablePending.compareAndSet(request, null)
    }
}
