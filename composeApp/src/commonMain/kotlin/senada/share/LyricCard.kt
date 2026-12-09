package senada.share

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LongState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.hypot
import kotlin.math.max
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.painterResource
import senada.lyrics.KaraokeText
import senada.lyrics.KaraokeWordEffect
import senada.resources.Res
import senada.resources.jetbrains_mono_medium
import senada.resources.plus_jakarta_sans_bold
import senada.resources.plus_jakarta_sans_extrabold
import senada.resources.plus_jakarta_sans_medium
import senada.resources.senada_mark

/** Ukuran kartu dalam piksel: story 9:16, digambar di [CARD_WIDTH_DP]×[CARD_HEIGHT_DP] dp dengan kepadatan 3. */
internal const val CARD_WIDTH_PX = 1080
internal const val CARD_HEIGHT_PX = 1920

/** Ukuran tata letak kartu dalam dp. */
internal const val CARD_WIDTH_DP = 360
internal const val CARD_HEIGHT_DP = 640

/** Bagian atas dan bawah kartu yang bisa tertutup antarmuka story; teks penting tidak boleh berada di sini. */
internal const val CARD_SAFE_FRACTION = .14f

/** Ukuran huruf lirik dasar, dan batas bawah aturan [cardFontSizeSp]. */
internal const val CARD_FONT_MAX_SP = 30f
internal const val CARD_FONT_MIN_SP = 18f

/** Batas bawah mutlak saat lirik masih tidak muat setelah diukur (lihat [fittingCardFontSizeSp]). */
internal const val CARD_FONT_FLOOR_SP = 12f

/** Bobot karakter: sampai sini ukuran dasar, mulai [CARD_FONT_MIN_CHARS] ukuran terkecil. */
private const val CARD_FONT_FULL_CHARS = 90
private const val CARD_FONT_MIN_CHARS = 240

/** Posisi tiap bagian kartu dalam dp dari tepi atas (lihat tes area aman). */
internal const val CARD_SIDE_DP = 24
internal const val CARD_HEADER_TOP_DP = 96
internal const val CARD_ARTWORK_DP = 40
internal const val CARD_LYRICS_TOP_DP = 200
internal const val CARD_LYRICS_HEIGHT_DP = 300
internal const val CARD_FOOTER_TOP_DP = 524
internal const val CARD_FOOTER_HEIGHT_DP = 20

/** Alamat yang tertulis di kartu. */
internal const val CARD_URL = "github.com/Zeeynrs/Senada-Mobile"

private val CardBackground = Color(0xFF121014)
private val ContextColor = Color.White.copy(alpha = .3f)

/** Warna bagian baris terpilih yang belum dinyanyikan; sapuan karaoke mengisinya dengan putih penuh. */
private val UnsungColor = Color.White.copy(alpha = .45f)

internal val LyricCardBrandColor = Color(0xFF67CDB1)

/**
 * Kartu lirik gaya C ("Tangkapan karaoke") pada waktu lirik [timeMs].
 *
 * Kartu selalu digambar di [CARD_WIDTH_DP]×[CARD_HEIGHT_DP] dp, apa pun batas induknya; pratinjau yang lebih kecil
 * perlu menskalakannya sendiri. Ukuran huruf sistem pengguna diabaikan agar pratinjau, gambar, dan video sama.
 * Gaya tetap, `LyricsAppearance` pengguna tidak dipakai: sorotan Sapuan, Plus Jakarta Sans, rata kiri. Baris
 * terpilih tanpa waktu (lirik `Plain`) digambar putih penuh. [timeMs] hanya dibaca saat menggambar, jadi mengubahnya
 * tidak memicu komposisi ulang.
 */
@Composable
internal fun LyricCard(
    spec: LyricCardSpec,
    accent: Color,
    artwork: Painter?,
    timeMs: LongState,
    modifier: Modifier = Modifier,
) {
    val outer = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(outer.density, fontScale = 1f)) {
        val fonts = cardFonts()
        Box(
            modifier
                .requiredSize(CARD_WIDTH_DP.dp, CARD_HEIGHT_DP.dp)
                .background(CardBackground)
                .drawBehind { drawAccentGlow(accent) },
        ) {
            CardHeader(
                spec, accent, artwork, fonts,
                Modifier.padding(start = CARD_SIDE_DP.dp, end = CARD_SIDE_DP.dp, top = CARD_HEADER_TOP_DP.dp),
            )
            CardLyrics(
                spec, timeMs, fonts,
                Modifier
                    .padding(start = CARD_SIDE_DP.dp, end = CARD_SIDE_DP.dp, top = CARD_LYRICS_TOP_DP.dp)
                    .fillMaxWidth()
                    .height(CARD_LYRICS_HEIGHT_DP.dp),
            )
            CardFooter(
                fonts,
                Modifier
                    .padding(start = CARD_SIDE_DP.dp, end = CARD_SIDE_DP.dp, top = CARD_FOOTER_TOP_DP.dp)
                    .fillMaxWidth()
                    .height(CARD_FOOTER_HEIGHT_DP.dp),
            )
        }
    }
}

/**
 * Ukuran huruf lirik kartu untuk baris-baris terpilih [lines].
 *
 * Dasar [CARD_FONT_MAX_SP]. Bila bobot karakter melebihi 90, ukuran turun linear sampai [CARD_FONT_MIN_SP] pada
 * 240 atau lebih. Aksara CJK (Han, Kana, Hangul, tanda baca lebar) berbobot 2 karena hurufnya selebar dua huruf Latin.
 */
internal fun cardFontSizeSp(lines: List<String>): Float {
    val weight = lines.sumOf { line -> line.sumOf { if (it.isWideGlyph()) 2 else 1 } }
    if (weight <= CARD_FONT_FULL_CHARS) return CARD_FONT_MAX_SP
    if (weight >= CARD_FONT_MIN_CHARS) return CARD_FONT_MIN_SP
    val progress = (weight - CARD_FONT_FULL_CHARS).toFloat() / (CARD_FONT_MIN_CHARS - CARD_FONT_FULL_CHARS)
    return CARD_FONT_MAX_SP - progress * (CARD_FONT_MAX_SP - CARD_FONT_MIN_SP)
}

/**
 * Jaring pengaman setelah [cardFontSizeSp]: turun 1 sp dari [startSp] sampai [fits] terpenuhi, paling kecil
 * [CARD_FONT_FLOOR_SP]. Aturan bobot karakter hanya perkiraan; kata panjang yang membungkus bisa tetap tidak muat.
 */
internal fun fittingCardFontSizeSp(startSp: Float, fits: (Float) -> Boolean): Float {
    var size = startSp
    while (size > CARD_FONT_FLOOR_SP && !fits(size)) size = max(CARD_FONT_FLOOR_SP, size - 1f)
    return size
}

private fun Char.isWideGlyph(): Boolean =
    this in 'ᄀ'..'ᇿ' || // Hangul Jamo
        this in '⺀'..'鿿' || // radikal, tanda baca CJK, Kana, Han
        this in '가'..'힯' || // suku kata Hangul
        this in '豈'..'﫿' || // Han kompatibilitas
        this in '＀'..'｠' || // bentuk lebar penuh
        this.isSurrogate() // Han ekstensi di luar BMP: dua char, jadi bobotnya sudah 2 per huruf

private class CardFonts(val sans: FontFamily, val mono: FontFamily)

@Composable
private fun cardFonts(): CardFonts = CardFonts(
    sans = FontFamily(
        Font(Res.font.plus_jakarta_sans_medium, FontWeight.Medium),
        Font(Res.font.plus_jakarta_sans_bold, FontWeight.Bold),
        Font(Res.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
    ),
    mono = FontFamily(Font(Res.font.jetbrains_mono_medium, FontWeight.Medium)),
)

/** Dua cahaya radial dari warna sampul, seperti `radial-gradient(circle at …, transparent 60%)` di mockup. */
private fun DrawScope.drawAccentGlow(accent: Color) {
    drawGlow(Offset(size.width * .3f, size.height * .2f), accent)
    drawGlow(Offset(size.width * .8f, size.height * .7f), accent)
}

private fun DrawScope.drawGlow(center: Offset, accent: Color) {
    val farthestCorner = hypot(max(center.x, size.width - center.x), max(center.y, size.height - center.y))
    drawRect(
        Brush.radialGradient(
            colors = listOf(accent.copy(alpha = .55f), accent.copy(alpha = 0f)),
            center = center,
            radius = farthestCorner * .6f,
        ),
    )
}

@Composable
private fun CardHeader(spec: LyricCardSpec, accent: Color, artwork: Painter?, fonts: CardFonts, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val artworkModifier = Modifier.size(CARD_ARTWORK_DP.dp).clip(RoundedCornerShape(8.dp))
        if (artwork != null) {
            Image(artwork, contentDescription = null, modifier = artworkModifier, contentScale = ContentScale.Crop)
        } else {
            Box(artworkModifier.background(Brush.linearGradient(listOf(accent, CardBackground))))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                spec.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = fonts.sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp),
            )
            Text(
                spec.artists, color = Color.White.copy(alpha = .7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = fonts.sans, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
            )
        }
    }
}

@Composable
private fun CardLyrics(spec: LyricCardSpec, timeMs: LongState, fonts: CardFonts, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val fontSp = remember(spec, density, fonts.sans, measurer) {
        val widthPx = with(density) { (CARD_WIDTH_DP - 2 * CARD_SIDE_DP).dp.roundToPx() }
        val heightPx = with(density) { CARD_LYRICS_HEIGHT_DP.dp.toPx() }
        fittingCardFontSizeSp(cardFontSizeSp(spec.lines.map { it.text })) { size ->
            val style = lyricStyle(fonts.sans, size)
            val constraints = Constraints(maxWidth = widthPx)
            fun heightOf(text: String, maxLines: Int) =
                measurer.measure(text, style, maxLines = maxLines, constraints = constraints).size.height
            val context = listOfNotNull(spec.before, spec.after)
            val rows = context.size + spec.lines.size
            val gapPx = with(density) { lyricGap(size).dp.toPx() }
            val total = context.sumOf { heightOf(it, maxLines = 1) } +
                spec.lines.sumOf { heightOf(it.text, maxLines = Int.MAX_VALUE) } +
                gapPx * (rows - 1)
            total <= heightPx
        }
    }
    val style = lyricStyle(fonts.sans, fontSp)
    // clipToBounds hanya jaga-jaga di ukuran terkecil: teks tidak boleh masuk ke footer atau area aman.
    Column(modifier.clipToBounds(), verticalArrangement = Arrangement.spacedBy(lyricGap(fontSp).dp)) {
        spec.before?.let { ContextLine(it, style) }
        for (line in spec.lines) {
            val timing = line.timing
            if (timing != null) {
                KaraokeText(timing, timeMs, UnsungColor, style, KaraokeWordEffect.Sweep, Modifier.fillMaxWidth())
            } else {
                Text(line.text, Modifier.fillMaxWidth(), color = Color.White, style = style)
            }
        }
        spec.after?.let { ContextLine(it, style) }
    }
}

/** Baris konteks redup; cukup satu baris agar tidak mengambil tempat dari baris terpilih. */
@Composable
private fun ContextLine(text: String, style: TextStyle) {
    Text(text, Modifier.fillMaxWidth(), color = ContextColor, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun lyricStyle(family: FontFamily, sizeSp: Float) = TextStyle(
    fontFamily = family,
    fontWeight = FontWeight.Bold,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * 1.25f).sp,
    letterSpacing = (-0.01).em,
)

/** Jarak antarbaris lirik dalam dp, sebanding dengan ukuran huruf. */
private fun lyricGap(sizeSp: Float): Float = sizeSp * .3f

@Composable
private fun CardFooter(fonts: CardFonts, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(Res.drawable.senada_mark),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(LyricCardBrandColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Senada", color = Color.White, maxLines = 1,
            style = TextStyle(fontFamily = fonts.sans, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, lineHeight = 18.sp),
        )
        Spacer(Modifier.weight(1f))
        Text(
            CARD_URL, color = Color.White.copy(alpha = .8f), maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = fonts.mono, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
        )
    }
}
