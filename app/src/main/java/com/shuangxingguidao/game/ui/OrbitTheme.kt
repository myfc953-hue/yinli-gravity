package com.shuangxingguidao.game.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class PaletteTokens(
    val paper: Color,
    val paperDeep: Color,
    val paperShade: Color,
    val card: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    val rose: Color,
    val amber: Color,
    val sage: Color,
    val azure: Color,
    val violet: Color,
    val gold: Color,
    val onInk: Color,
    val map: Color,
    val mapLine: Color,
    val star: Color,
    val starGlow: Color,
    val danger: Color,
    val planetColors: List<Color>,
)

private val LightTokens = PaletteTokens(
    paper = Color(0xFFF8F5ED),
    paperDeep = Color(0xFFEDE7D9),
    paperShade = Color(0xFFF2EEDF),
    card = Color(0xFFFFFDF7),
    ink = Color(0xFF17140F),
    muted = Color(0xFF81796A),
    faint = Color(0xFFB9B09E),
    hairline = Color(0xFFE2DACB),
    hairlineStrong = Color(0xFFD1C7B4),
    rose = Color(0xFFE58B8F),
    amber = Color(0xFFDFA55D),
    sage = Color(0xFF83AA97),
    azure = Color(0xFF7EAAC3),
    violet = Color(0xFFA18CC0),
    gold = Color(0xFFC39A4A),
    onInk = Color.White,
    map = Color(0xFFF9F7F0),
    mapLine = Color(0xFF8A7B60),
    star = Color(0xFF17140F),
    starGlow = Color(0xFF17140F),
    danger = Color(0xFFB23A48),
    planetColors = listOf(Color(0xFFE58B8F), Color(0xFFDFA55D), Color(0xFF83AA97), Color(0xFF7EAAC3), Color(0xFFA18CC0)),
)

private val DarkTokens = PaletteTokens(
    paper = Color(0xFF12100E),
    paperDeep = Color(0xFF0A0908),
    paperShade = Color(0xFF1B1814),
    card = Color(0xFF211D18),
    ink = Color(0xFFF4EDDF),
    muted = Color(0xFFB4AA96),
    faint = Color(0xFF7A7264),
    hairline = Color(0xFF342F27),
    hairlineStrong = Color(0xFF4B4337),
    rose = Color(0xFFEF9DA2),
    amber = Color(0xFFE8B36F),
    sage = Color(0xFF92BBAA),
    azure = Color(0xFF8AB9D4),
    violet = Color(0xFFB0A1D0),
    gold = Color(0xFFD6B162),
    onInk = Color(0xFF1A1610),
    map = Color(0xFF191612),
    mapLine = Color(0xFF5A4F3E),
    star = Color(0xFFF6E8C6),
    starGlow = Color(0xFFF0C77C),
    danger = Color(0xFFF28B82),
    planetColors = listOf(Color(0xFFEF9DA2), Color(0xFFE8B36F), Color(0xFF92BBAA), Color(0xFF8AB9D4), Color(0xFFB0A1D0)),
)

object OrbitPalette {
    private val darkState = mutableStateOf(false)
    val isDark: Boolean get() = darkState.value
    fun setDarkMode(dark: Boolean) { darkState.value = dark }
    private val tokens: PaletteTokens get() = if (isDark) DarkTokens else LightTokens

    val Paper: Color get() = tokens.paper
    val PaperDeep: Color get() = tokens.paperDeep
    val PaperShade: Color get() = tokens.paperShade
    val Card: Color get() = tokens.card
    val Ink: Color get() = tokens.ink
    val Muted: Color get() = tokens.muted
    val Faint: Color get() = tokens.faint
    val Hairline: Color get() = tokens.hairline
    val HairlineStrong: Color get() = tokens.hairlineStrong
    val Rose: Color get() = tokens.rose
    val Amber: Color get() = tokens.amber
    val Sage: Color get() = tokens.sage
    val Azure: Color get() = tokens.azure
    val Violet: Color get() = tokens.violet
    val Gold: Color get() = tokens.gold
    val OnInk: Color get() = tokens.onInk
    val Map: Color get() = tokens.map
    val MapLine: Color get() = tokens.mapLine
    val Star: Color get() = tokens.star
    val StarGlow: Color get() = tokens.starGlow
    val Danger: Color get() = tokens.danger
    val PlanetColors: List<Color> get() = tokens.planetColors
    private val lightPlanetInts = intArrayOf(
        0xFFE58B8F.toInt(), 0xFFDFA55D.toInt(), 0xFF83AA97.toInt(), 0xFF7EAAC3.toInt(), 0xFFA18CC0.toInt(),
    )
    private val darkPlanetInts = intArrayOf(
        0xFFEF9DA2.toInt(), 0xFFE8B36F.toInt(), 0xFF92BBAA.toInt(), 0xFF8AB9D4.toInt(), 0xFFB0A1D0.toInt(),
    )
    val planetColorInts: IntArray get() = if (isDark) darkPlanetInts else lightPlanetInts
}

private fun lightOrbitScheme() = lightColorScheme(
    primary = OrbitPalette.Ink,
    onPrimary = OrbitPalette.OnInk,
    primaryContainer = Color(0xFFE8E0D0),
    onPrimaryContainer = OrbitPalette.Ink,
    secondary = OrbitPalette.Amber,
    onSecondary = OrbitPalette.Ink,
    secondaryContainer = Color(0xFFF0E4C9),
    onSecondaryContainer = OrbitPalette.Ink,
    tertiary = OrbitPalette.Sage,
    onTertiary = OrbitPalette.Ink,
    background = OrbitPalette.Paper,
    onBackground = OrbitPalette.Ink,
    surface = OrbitPalette.Card,
    onSurface = OrbitPalette.Ink,
    surfaceVariant = OrbitPalette.PaperShade,
    onSurfaceVariant = OrbitPalette.Muted,
    outline = OrbitPalette.HairlineStrong,
    outlineVariant = OrbitPalette.Hairline,
    error = OrbitPalette.Danger,
    onError = Color.White,
    errorContainer = Color(0xFFFBE7E9),
    onErrorContainer = Color(0xFF5B1620),
)

private fun darkOrbitScheme() = darkColorScheme(
    primary = OrbitPalette.Ink,
    onPrimary = OrbitPalette.OnInk,
    primaryContainer = Color(0xFF3A3226),
    onPrimaryContainer = OrbitPalette.Ink,
    secondary = OrbitPalette.Amber,
    onSecondary = OrbitPalette.OnInk,
    secondaryContainer = Color(0xFF3D3120),
    onSecondaryContainer = OrbitPalette.Ink,
    tertiary = OrbitPalette.Sage,
    onTertiary = OrbitPalette.OnInk,
    background = OrbitPalette.Paper,
    onBackground = OrbitPalette.Ink,
    surface = OrbitPalette.Card,
    onSurface = OrbitPalette.Ink,
    surfaceVariant = OrbitPalette.PaperShade,
    onSurfaceVariant = OrbitPalette.Muted,
    outline = OrbitPalette.HairlineStrong,
    outlineVariant = OrbitPalette.Hairline,
    error = OrbitPalette.Danger,
    onError = Color.Black,
    errorContainer = Color(0xFF5B1620),
    onErrorContainer = Color(0xFFFBE7E9),
)

private val orbitTypography = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 46.sp, lineHeight = 50.sp, letterSpacing = 2.sp),
    displayMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = 1.sp),
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 23.sp, lineHeight = 29.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 24.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 11.sp, lineHeight = 15.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 13.sp),
)

private val orbitShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun OrbitTheme(content: @Composable () -> Unit) {
    val isDark = OrbitPalette.isDark
    val colorScheme = remember(isDark) { if (isDark) darkOrbitScheme() else lightOrbitScheme() }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = orbitTypography,
        shapes = orbitShapes,
        content = content,
    )
}
