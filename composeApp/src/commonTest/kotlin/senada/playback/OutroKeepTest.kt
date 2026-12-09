package senada.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class OutroKeepTest {
    @Test
    fun keptTracksRoundTrip() {
        var saved: String? = null
        val store = OutroKeepStore({ saved }, { saved = it })
        store.saveAll(setOf("a", "b"))

        assertEquals(setOf("a", "b"), store.loadAll())
    }

    @Test
    fun unreadableOrOtherVersionLoadsNothing() {
        assertEquals(emptySet(), OutroKeepStore({ "{" }, {}).loadAll())
        val unknownVersion = """{"version":2,"tracks":["a"]}"""
        assertEquals(emptySet(), OutroKeepStore({ unknownVersion }, {}).loadAll())
    }

    @Test
    fun emptyTrackIdsAreDropped() {
        var saved: String? = null
        val store = OutroKeepStore({ saved }, { saved = it })
        store.saveAll(setOf("", "a"))

        assertEquals(setOf("a"), store.loadAll())
    }

    @Test
    fun anEditBeforeRestoreWinsOverTheStoredValue() = runTest {
        var saved = """{"version":1,"tracks":["a"]}"""
        val store = OutroKeepStore({ saved }, { saved = it })
        val controller = OutroKeepController(store)
        controller.setKept("a", false)
        controller.setKept("b", true)
        controller.restore()

        assertEquals(setOf("b"), controller.state.value)
        assertEquals(setOf("b"), store.loadAll())
    }
}
