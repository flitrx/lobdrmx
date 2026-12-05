package com.duramax.command.ui.theme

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
import com.duramax.command.R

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
    val CyanWash = Color(0x1710D8EB)
    val Amber = Color(0xFFF3A72E)
    val AmberWash = Color(0x17F3A72E)
    val Green = Color(0xFF57D59B)
    val GreenWash = Color(0x1457D59B)
    val GreenBorder = Color(0x2E57D59B)
    val Red = Color(0xFFFB6D67)
    val RedWash = Color(0x0FFB6D67)
    val RedBorder = Color(0x33FB6D67)
    val TrackDark = Color(0xFF182630)
    val GaugeTrack = Color(0xFF1C2B35)
    val OnCyan = Color(0xFF001014)
}

val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed, FontWeight.Medium),
    Font(R.font.barlow_condensed, FontWeight.SemiBold),
    Font(R.font.barlow_condensed, FontWeight.Bold),
    Font(R.font.barlow_condensed, FontWeight.ExtraBold)
)

val InterFont = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

private val DuramaxColorScheme = darkColorScheme(
    primary = DuramaxColors.Cyan,
    onPrimary = DuramaxColors.OnCyan,
    secondary = DuramaxColors.Amber,
    onSecondary = DuramaxColors.OnCyan,
    tertiary = DuramaxColors.Green,
    background = DuramaxColors.Bg,
    surface = DuramaxColors.Panel,
    surfaceVariant = DuramaxColors.PanelHigh,
    onBackground = DuramaxColors.Text,
    onSurface = DuramaxColors.Text,
    onSurfaceVariant = DuramaxColors.Muted,
    outline = DuramaxColors.Line,
    outlineVariant = DuramaxColors.LineBright,
    error = DuramaxColors.Red
)

private val DuramaxTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        letterSpacing = 0.6.sp,
        color = DuramaxColors.Text
    ),
    displayMedium = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        letterSpacing = (-0.5).sp,
        color = DuramaxColors.Text
    ),
    headlineMedium = TextStyle(
        fontFamily = BarlowCondensed,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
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
        letterSpacing = 0.4.sp,
        color = DuramaxColors.Text
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        color = DuramaxColors.Text
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        color = DuramaxColors.Text
    ),
    bodySmall = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        color = DuramaxColors.Muted
    ),
    labelMedium = TextStyle(
        fontFamily = InterFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = DuramaxColors.Muted
    ),
    labelSmall = TextStyle(
        fontFamily = InterFont,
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
