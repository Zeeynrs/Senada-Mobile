package senada.app

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import senada.library.ListenPeriod
import senada.lyrics.LyricsAppearance

class AppearanceTest {
    @Test
    fun versionThreeSettingsWithLightModeKeepEveryOtherSetting() {
        var saved = """{
            "version":3,"mode":"Light","accent":"rose","saveMobileData":true,
            "autoplay":false,"crossfadeSeconds":7,"skipUnavailable":false,"trimLongOutros":true,
            "language":"id","coverRadius":20,"playerBackdropFromCover":false,"glass":false,
            "animation":"slow","lyricsAppearance":{"romanization":true,"translation":true},
            "fullViewTheme":"vinyl"
        }""".trimIndent()
        val store = AppearanceStore({ saved }, { saved = it })
        val expected = Appearance(
            saveMobileData = true, autoplay = false, crossfadeSeconds = 7,
            skipUnavailable = false, trimLongOutros = true, language = AppLanguage.Indonesian,
            coverRadius = 20, playerBackdropFromCover = false, glass = false,
            animation = AnimationSpeed.Slow, lyricsAppearance = LyricsAppearance(romanization = true, translation = true),
            fullViewTheme = FullViewTheme.Vinyl,
        )

        assertEquals(expected, store.load())
        store.save(store.load())
        assertEquals(expected, store.load())
    }

    @Test
    fun versionOneAndTwoSettingsStillLoad() {
        val legacy = listOf(
            """{"version":1,"mode":"Dark","followCover":true,"saveMobileData":true}""",
            """{"version":2,"mode":"Light","accent":"no-such-key","saveMobileData":true}""",
        )
        for (saved in legacy) {
            assertEquals(Appearance(saveMobileData = true), AppearanceStore({ saved }, {}).load())
        }
    }

    @Test
    fun versionFourWithoutModeOrAccentLoads() {
        var saved = """{"version":4,"coverRadius":20,"glass":false}"""
        val settings = Appearance(coverRadius = 20, glass = false)
        val store = AppearanceStore({ saved }, { saved = it })
        assertEquals(settings, store.load())
        store.save(settings)
        assertEquals(settings, store.load())
    }

    @Test
    fun saveWritesNoThemeKeys() {
        var saved = ""
        AppearanceStore({ null }, { saved = it }).save(Appearance())
        val json = Json.parseToJsonElement(saved).jsonObject
        assertEquals(JsonPrimitive(4), json["version"])
        assertTrue(setOf("mode", "accent", "followCover").none { it in json })
    }

    @Test
    fun corruptSettingsFallBackToDefaults() {
        assertEquals(Appearance(), AppearanceStore({ "{not json" }, {}).load())
    }

    @Test
    fun trimLongOutrosRoundTrips() {
        var saved: String? = null
        val store = AppearanceStore({ saved }, { saved = it })
        store.save(Appearance(trimLongOutros = true))

        assertTrue(store.load().trimLongOutros)
    }

    @Test
    fun trimLongOutrosIsOffForOlderSettings() {
        val legacy = """{"version":3,"mode":"Dark","accent":"mint"}"""
        assertFalse(AppearanceStore({ legacy }, {}).load().trimLongOutros)
    }

    @Test
    fun autoplayIsOnByDefaultForOldSettingsAndCanBeTurnedOff() {
        var saved: String? = """{"version":3,"mode":"Dark","accent":"mint"}"""
        fun open() = AppearanceStore({ saved }, { saved = it })
        assertTrue(open().load().autoplay)

        open().save(open().load().copy(autoplay = false))
        assertFalse(open().load().autoplay)
    }

    @Test
    fun crossfadeIsOffForOldSettingsAndStaysWithinItsRange() {
        var saved: String? = """{"version":3,"mode":"Dark","accent":"mint"}"""
        fun open() = AppearanceStore({ saved }, { saved = it })
        assertEquals(0, open().load().crossfadeSeconds)

        open().save(open().load().copy(crossfadeSeconds = 8))
        assertEquals(8, open().load().crossfadeSeconds)

        open().save(open().load().copy(crossfadeSeconds = 40))
        assertEquals(MAX_CROSSFADE_SECONDS, open().load().crossfadeSeconds)

        saved = saved?.replace("\"crossfadeSeconds\":12", "\"crossfadeSeconds\":-3")
        assertEquals(0, open().load().crossfadeSeconds)
    }

    @Test
    fun settings_survive_reopening_the_store() {
        var saved: String? = null
        fun open() = AppearanceStore({ saved }, { saved = it })
        assertEquals(Appearance(), open().load())
        for (coverRadius in listOf(0, 2, 12, 20, 28)) {
            for (backdrop in listOf(false, true)) {
                for (glass in listOf(false, true)) {
                    for (speed in AnimationSpeed.entries) {
                        val settings = Appearance(


                            saveMobileData = true,
                            coverRadius = coverRadius,
                            playerBackdropFromCover = backdrop,
                            glass = glass,
                            animation = speed,
                        )
                        open().save(settings)
                        assertEquals(settings, open().load())
                    }
                }
            }
        }
    }

    @Test
    fun version_one_settings_without_data_saver_keep_full_quality() {
        val legacy = """{"version":1,"mode":"Dark","followCover":false}"""
        assertEquals(false, AppearanceStore({ legacy }, {}).load().saveMobileData)
    }

    @Test
    fun out_of_range_cover_radius_is_clamped_on_load_and_save() {
        val negativeJson = """{"version":3,"mode":"Dark","accent":"senada","coverRadius":-12,"glass":false,"playerBackdropFromCover":false,"animation":"fast"}"""
        val loadedLow = AppearanceStore({ negativeJson }, {}).load()
        assertEquals(MIN_COVER_RADIUS_DP, loadedLow.coverRadius)
        assertFalse(loadedLow.glass)
        assertFalse(loadedLow.playerBackdropFromCover)
        assertEquals(AnimationSpeed.Fast, loadedLow.animation)

        val hugeJson = """{"version":3,"mode":"Dark","accent":"senada","coverRadius":999}"""
        assertEquals(MAX_COVER_RADIUS_DP, AppearanceStore({ hugeJson }, {}).load().coverRadius)

        val overflowJson = """{"version":3,"mode":"Dark","accent":"senada","coverRadius":999999999999}"""
        assertEquals(MAX_COVER_RADIUS_DP, AppearanceStore({ overflowJson }, {}).load().coverRadius)

        val badTypesJson = """{"version":3,"mode":"Dark","accent":"senada","coverRadius":"20","glass":"false","playerBackdropFromCover":"false","animation":"unknown"}"""
        val fallbackFields = AppearanceStore({ badTypesJson }, {}).load()
        assertEquals(DEFAULT_COVER_RADIUS_DP, fallbackFields.coverRadius)
        assertTrue(fallbackFields.glass)
        assertTrue(fallbackFields.playerBackdropFromCover)
        assertEquals(AnimationSpeed.Normal, fallbackFields.animation)

        var saved: String? = null
        val store = AppearanceStore({ saved }, { saved = it })
        store.save(Appearance(coverRadius = -8))
        assertEquals(MIN_COVER_RADIUS_DP, store.load().coverRadius)
        store.save(Appearance(coverRadius = 48))
        assertEquals(MAX_COVER_RADIUS_DP, store.load().coverRadius)
    }

    @Test
    fun cover_radius_drag_and_step_snap_to_two_dp_within_bounds() {
        assertEquals(20, dragCoverRadius(20, deltaPx = 0f, dragSpanPx = 280f))
        assertEquals(22, dragCoverRadius(20, deltaPx = 20f, dragSpanPx = 280f))
        assertEquals(18, dragCoverRadius(20, deltaPx = -20f, dragSpanPx = 280f))
        assertEquals(28, dragCoverRadius(20, deltaPx = 500f, dragSpanPx = 280f))
        assertEquals(0, dragCoverRadius(20, deltaPx = -500f, dragSpanPx = 280f))
        assertEquals(20, dragCoverRadius(20, deltaPx = 100f, dragSpanPx = 0f))

        assertEquals(22, stepCoverRadiusBy(20, 1))
        assertEquals(18, stepCoverRadiusBy(20, -1))
        assertEquals(28, stepCoverRadiusBy(28, 1))
        assertEquals(0, stepCoverRadiusBy(0, -1))
    }

    @Test
    fun visualPreferencesKeepTheirValues() = runTest {
        var saved: String? = null
        val preferences = AppearancePreferences(AppearanceStore({ saved }, { saved = it }))
        preferences.restore()
        preferences.setCoverRadius(40)
        assertEquals(MAX_COVER_RADIUS_DP, preferences.settings?.coverRadius)
        preferences.setGlass(false)
        assertEquals(false, preferences.settings?.glass)
        preferences.setPlayerBackdropFromCover(false)
        assertEquals(false, preferences.settings?.playerBackdropFromCover)
        preferences.selectAnimationSpeed(AnimationSpeed.Slow)
        assertEquals(AnimationSpeed.Slow, preferences.settings?.animation)
        preferences.selectListenPeriod(ListenPeriod.Year)
        assertEquals(ListenPeriod.Year, preferences.settings?.listenPeriod)
    }

    @Test
    fun listenPeriodRoundTrips() {
        var saved: String? = null
        val store = AppearanceStore({ saved }, { saved = it })
        store.save(Appearance(listenPeriod = ListenPeriod.Year))
        assertEquals(ListenPeriod.Year, store.load().listenPeriod)
        assertEquals(
            JsonPrimitive("Year"),
            Json.parseToJsonElement(requireNotNull(saved)).jsonObject["listenPeriod"],
        )
    }

    @Test
    fun missingListenPeriodDefaultsToMonth() {
        val legacy = """{"version":4,"coverRadius":16,"glass":true}"""
        assertEquals(ListenPeriod.Month, AppearanceStore({ legacy }, {}).load().listenPeriod)
        val unknown = """{"version":4,"listenPeriod":"Decade"}"""
        assertEquals(ListenPeriod.Month, AppearanceStore({ unknown }, {}).load().listenPeriod)
    }

    @Test
    fun saving_data_requires_both_the_setting_and_a_metered_network() {
        assertEquals(false, dataSaverActive(false, false))
        assertEquals(false, dataSaverActive(false, true))
        assertEquals(false, dataSaverActive(true, false))
        assertEquals(true, dataSaverActive(true, true))
    }

    @Test
    fun unreadable_or_invalid_settings_restore_defaults() {
        val defaults = Appearance()
        for (bad in listOf("{}", """{"version":5,"saveMobileData":true}""")) {
            assertEquals(defaults, AppearanceStore({ bad }, {}).load(), bad)
        }
        assertEquals(defaults, AppearanceStore({ null }, {}).load())
        assertEquals(defaults, AppearanceStore({ error("gagal membaca") }, {}).load())
    }

    @Test
    fun accent_uses_the_mean_of_the_dominant_group_and_ignores_transparency() {
        val pixels = intArrayOf(0xffb02130.toInt(), 0xffb42334.toInt(), 0xff2288cc.toInt(), 0, 0, 0)
        assertEquals(Color(0xffb22232), dominantAccent(pixels))
        assertNull(dominantAccent(intArrayOf(0, 0x10667788, 0x7fff0000)))
    }

    @Test
    fun accent_prefers_saturated_colors_over_neutral_backgrounds_and_weights_by_count() {
        // Sampul putih atau hampir putih dengan logo merah kecil harus memilih merah.
        val whiteCoverWithRedLogo =
            IntArray(70) { 0xffffffff.toInt() } +
                IntArray(20) { 0xfffaf6f0.toInt() } +
                IntArray(10) { 0xffd32f2f.toInt() }
        assertEquals(Color(0xffd32f2f), dominantAccent(whiteCoverWithRedLogo))

        // Sampul hitam dengan teks biru kecil harus memilih biru, bukan hitam atau bintik gelap.
        val blackCoverWithBlueText =
            IntArray(75) { 0xff000000.toInt() } +
                IntArray(10) { 0xff101010.toInt() } +
                IntArray(10) { 0xff0a0a14.toInt() } +
                IntArray(5) { 0xff1e88e5.toInt() }
        assertEquals(Color(0xff1e88e5), dominantAccent(blackCoverWithBlueText))

        // Sampul abu-abu murni tetap menghasilkan warna netral.
        val pureGrayCover = IntArray(12) { 0xff808080.toInt() } + IntArray(4) { 0xffb0b0b0.toInt() }
        assertEquals(Color(0xff808080), dominantAccent(pureGrayCover))

        // Piksel transparan diabaikan meskipun bernilai warna jenuh.
        val mostlyTransparent =
            IntArray(20) { 0x7fff0000 } + IntArray(20) { 0 } + IntArray(2) { 0xff2288cc.toInt() }
        assertEquals(Color(0xff2288cc), dominantAccent(mostlyTransparent))

        // Antara dua warna jenuh, kelompok warna dengan piksel lebih banyak menang.
        val twoSaturatedColors = IntArray(6) { 0xff26a69a.toInt() } + IntArray(4) { 0xffff0000.toInt() }
        assertEquals(Color(0xff26a69a), dominantAccent(twoSaturatedColors))
    }

    @Test
    fun accent_and_button_text_are_legible_in_both_modes() {
        for (background in listOf(Color.White, Color(0xff121212))) {
            for (source in listOf(Color.White, Color.Black, Color.Red, Color.Blue, Color.Yellow, Color.Gray)) {
                val accent = accessibleAccent(source, background)
                assertTrue(contrastRatio(accent, background) >= 4.5f)
                assertTrue(contrastRatio(accent, textOnAccent(accent)) >= 4.5f)
                if (contrastRatio(source, background) >= 4.5f) assertEquals(source, accent)
            }
        }
    }

    @Test
    fun each_cover_is_sampled_once_including_missing_images() = runTest {
        val cache = ArtworkAccentCache()
        val calls = mutableListOf<String>()
        suspend fun sample(url: String) = cache.get(url) {
            calls += url
            Color.Red.takeIf { url == "a" }
        }
        assertEquals(Color.Red, sample("a"))
        assertNull(sample("b"))
        assertEquals(Color.Red, sample("a"))
        assertNull(sample("b"))
        assertEquals(listOf("a", "b"), calls)
    }

    @Test
    fun accent_cache_peek_returns_cached_color_without_suspending() = runTest {
        val cache = ArtworkAccentCache()
        assertFalse(cache.contains("a"))
        assertNull(cache.peek("a"))
        assertEquals(Color.Red, cache.get("a") { Color.Red })
        assertTrue(cache.contains("a"))
        assertEquals(Color.Red, cache.peek("a"))
        assertNull(cache.get("empty") { null })
        assertTrue(cache.contains("empty"))
        assertNull(cache.peek("empty"))
    }

    @Test
    fun accent_cache_does_not_cache_null_after_transient_failure() = runTest {
        val cache = ArtworkAccentCache()
        var attempts = 0
        val failed = cache.get("flaky") {
            attempts++
            throw IllegalStateException("transient network error")
        }
        assertNull(failed)
        assertNull(cache.peek("flaky"))
        assertEquals(1, attempts)

        val recovered = cache.get("flaky") {
            attempts++
            Color.Blue
        }
        assertEquals(Color.Blue, recovered)
        assertEquals(Color.Blue, cache.peek("flaky"))
        assertEquals(2, attempts)

        assertEquals(Color.Blue, cache.get("flaky") {
            attempts++
            Color.Green
        })
        assertEquals(2, attempts)
    }

    @Test
    fun accent_cache_allows_concurrent_gets_for_different_urls_without_blocking() = runTest {
        val cache = ArtworkAccentCache()
        val slowStarted = CompletableDeferred<Unit>()
        val releaseSlow = CompletableDeferred<Unit>()

        val slow = async {
            cache.get("slow") {
                slowStarted.complete(Unit)
                releaseSlow.await()
                Color.Red
            }
        }
        slowStarted.await()

        val fast = cache.get("fast") { Color.Green }
        assertEquals(Color.Green, fast)
        assertEquals(Color.Green, cache.peek("fast"))
        assertNull(cache.peek("slow"))

        releaseSlow.complete(Unit)
        assertEquals(Color.Red, slow.await())
        assertEquals(Color.Red, cache.peek("slow"))
    }

    @Test
    fun accent_cache_deduplicates_inflight_loads_and_recovers_when_leader_is_cancelled() = runTest {
        val cache = ArtworkAccentCache()
        val firstStarted = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        var sameUrlLoads = 0

        val a = async {
            cache.get("shared") {
                sameUrlLoads++
                firstStarted.complete(Unit)
                releaseFirst.await()
                Color.Cyan
            }
        }
        firstStarted.await()
        val b = async {
            cache.get("shared") {
                sameUrlLoads++
                Color.Magenta
            }
        }
        yield()
        releaseFirst.complete(Unit)
        assertEquals(Color.Cyan, a.await())
        assertEquals(Color.Cyan, b.await())
        assertEquals(1, sameUrlLoads)

        val leaderStarted = CompletableDeferred<Unit>()
        val holdLeader = CompletableDeferred<Unit>()
        var cancelUrlLoads = 0
        val leader = async {
            cache.get("cancel-recover") {
                cancelUrlLoads++
                leaderStarted.complete(Unit)
                holdLeader.await()
                Color.Red
            }
        }
        leaderStarted.await()
        val waiter = async {
            cache.get("cancel-recover") {
                cancelUrlLoads++
                Color.Yellow
            }
        }
        yield()
        leader.cancel()
        assertEquals(Color.Yellow, waiter.await())
        assertEquals(Color.Yellow, cache.peek("cancel-recover"))
        assertEquals(2, cancelUrlLoads)
    }
}
