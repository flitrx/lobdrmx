package com.duramax.command

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Theme copied from the web app (src/index.css).
 *
 * Fonts: Barlow Condensed (display) + Inter (body). The Barlow Condensed
 * weights are bundled under res/font; body text uses the system sans-serif,
 * which is visually close to Inter.
 *
 * Colors (all from :root in index.css):
 *   bg #05090D, sidebar #080E14, panel #0B1219, panel-high #0E1821,
 *   line #1A2A36, line-bright #263B49, text #EFF7FA, muted #78909D,
 *   dim #4C626E, cyan #10D8EB, cyan-soft #0D9CAD, amber #F3A72E,
 *   green #57D59B, red #FB6D67.
 */
object DuramaxColors {
    val Bg = Color(0xFF05090D)
    val Sidebar = Color(0xFF080E14)
    val Panel = Color(0xFF0B1219)
    val PanelHigh = Color(0xFF0E1821)
    val Line = Color(0xFF1A2A36)
    val LineBright = Color(0xFF263B49)
    val Text = Color(0xFFEFF7FA)
    val Muted = Color(0xFF78909D)
    val Dim = Color(0xFF4C626E)
    val Cyan = Color(0xFF10D8EB)
    val CyanSoft = Color(0xFF0D9CAD)
    /** rgba(16, 216, 235, 0.09) */
    val CyanWash = Color(0x1710D8EB)
    val Amber = Color(0xFFF3A72E)
    /** rgba(243, 167, 46, 0.09) */
    val AmberWash = Color(0x17F3A72E)
    val Green = Color(0xFF57D59B)
    val Red = Color(0xFFFB6D67)
}

val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold)
)

private val DuramaxColorScheme = darkColorScheme(
    primary = DuramaxColors.Cyan,
    secondary = DuramaxColors.Amber,
    tertiary = DuramaxColors.Green,
    background = DuramaxColors.Bg,
    surface = DuramaxColors.Panel,
    surfaceVariant = DuramaxColors.PanelHigh,
    onBackground = DuramaxColors.Text,
    onSurface = DuramaxColors.Text,
    onSurfaceVariant = DuramaxColors.Muted,
    outline = DuramaxColors.Line,
    error = DuramaxColors.Red
)

private val DuramaxTypography = Typography(
    // Display headings use Barlow Condensed, uppercase, like the web app's
    // .topbar h1 / .panel h2 (font: 700 "Barlow Condensed", uppercase).
    displayLarge = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        letterSpacing = 0.5.sp,
        color = DuramaxColors.Text
    ),
    headlineMedium = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        letterSpacing = 0.5.sp,
        color = DuramaxColors.Text
    ),
    titleLarge = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.5.sp,
        color = DuramaxColors.Text
    ),
    titleMedium = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        letterSpacing = 0.5.sp,
        color = DuramaxColors.Text
    ),
    // Big gauge / metric numbers, Barlow Condensed bold like .gauge-readout.
    displayMedium = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        letterSpacing = (-0.5).sp,
        color = DuramaxColors.Text
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        color = DuramaxColors.Text
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        color = DuramaxColors.Muted
    ),
    // Small caps eyebrow labels (.eyebrow in the web app: 8px, 700, .18em).
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 1.8.sp,
        color = DuramaxColors.CyanSoft
    )
)

@Composable
fun DuramaxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DuramaxColorScheme,
        typography = DuramaxTypography,
        content = content
    )
}
