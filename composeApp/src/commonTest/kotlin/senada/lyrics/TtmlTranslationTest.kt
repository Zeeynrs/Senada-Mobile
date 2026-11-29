package senada.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TtmlTranslationTest {
    @Test
    fun inlineTranslationDoesNotJoinTheTimedWords() {
        val lines = TtmlParser.parse(
            """
            <tt xmlns:ttm="http://www.w3.org/ns/ttml#metadata"><body><div>
              <p begin="1s" end="2s"><span begin="1s" end="1.5s">夜</span><span ttm:role="x-translation"><span>Night</span> &amp; sky</span></p>
              <p begin="2s">Hello<span ttm:role="x-translation">Hello</span></p>
            </div></body></tt>
            """.trimIndent(),
        )

        assertEquals("Night & sky", lines[0].translation)
        assertEquals("夜", lines[0].text)
        assertEquals(listOf(LyricWord(1000, 500, "夜")), lines[0].words)
        assertNull(lines[1].translation)
    }

    @Test
    fun metadataTranslationsFollowLineKeysAndCoexistWithRomanization() {
        val lines = TtmlParser.parse(
            """
            <tt xmlns:itunes="http://music.apple.com/lyric-ttml-internal">
              <head><metadata><itunes:iTunesMetadata>
                <itunes:translations><itunes:translation xml:lang="en">
                  <itunes:text for="L2"><span>Blue</span> sky</itunes:text>
                  <itunes:text for="L1">Night &amp; stars</itunes:text>
                </itunes:translation></itunes:translations>
                <itunes:transliterations><itunes:transliteration xml:lang="ja-Latn">
                  <itunes:text for="L1">yoru</itunes:text>
                </itunes:transliteration></itunes:transliterations>
              </itunes:iTunesMetadata></metadata></head>
              <body><div>
                <p begin="1s" itunes:key="L1">夜</p>
                <p begin="2s" itunes:key="L2">青空</p>
                <p begin="3s" itunes:key="L3">星</p>
              </div></body>
            </tt>
            """.trimIndent(),
        )

        assertEquals(listOf("Night & stars", "Blue sky", null), lines.map { it.translation })
        assertEquals("yoru", lines.first().romanization)
    }

    @Test
    fun prefersAppLanguageThenEnglishThenFirstAvailable() {
        val lines = TtmlParser.parse(
            """
            <tt><head><metadata><translations>
              <translation xml:lang="fr"><text for="L1">Nuit</text><text for="L2">Ciel</text></translation>
              <translation xml:lang="en-US"><text for="L1">Night</text></translation>
              <translation xml:lang="id-ID"><text for="L1">Malam</text></translation>
              <translation xml:lang="es"><text for="L2">Cielo</text></translation>
            </translations></metadata></head><body><div>
              <p begin="1s" key="L1">夜</p><p begin="2s" key="L2">空</p>
            </div></body></tt>
            """.trimIndent(),
        )

        assertEquals("Malam", lines[0].translationFor("id"))
        assertEquals("Night", lines[0].translationFor("en"))
        assertEquals("Night", lines[0].translationFor("de"))
        assertEquals("Ciel", lines[1].translationFor("id"))
    }
}
