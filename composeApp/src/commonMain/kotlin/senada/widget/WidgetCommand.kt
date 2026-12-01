package senada.widget

import senada.playback.PlaybackController

/** Tombol widget. Nilai [id] dipakai di intent Android dan AppIntent iOS. */
internal enum class WidgetCommand(val id: String) {
    Toggle("toggle"),
    Play("play"),
    Pause("pause"),
    Next("next"),
    Previous("previous"),
    ;

    companion object {
        fun parse(id: String): WidgetCommand? = entries.firstOrNull { it.id == id }
    }
}

/** Menjalankan tombol widget langsung pada controller (dipakai iOS; Android lewat sesi media). */
internal fun PlaybackController.perform(command: WidgetCommand) {
    when (command) {
        WidgetCommand.Toggle -> if (state.value.audio.isActive) pause() else resume()
        WidgetCommand.Play -> resume()
        WidgetCommand.Pause -> pause()
        WidgetCommand.Next -> next()
        WidgetCommand.Previous -> previous()
    }
}
