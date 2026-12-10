package com.evolutechs.kilomorph.ui.theme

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
import com.evolutechs.kilomorph.R

object Km {
    val Bg = Color(0xFF0E1B22)
    val Nav = Color(0xFF0B161C)
    val Card = Color(0xFF16272E)
    val Card2 = Color(0xFF13232A)
    val Selected = Color(0xFF1D3540)
    val Line = Color(0xFF24414A)
    val Line2 = Color(0xFF2E4E58)
    val Text = Color(0xFFF2F4F8)
    val Muted = Color(0xFFA7BCC4)
    val Lime = Color(0xFFC6F432)
    val LimeDark = Color(0xFF26301A)
    val Orange = Color(0xFFFF9A70)
    val Blue = Color(0xFF6CCBF2)
    val Strava = Color(0xFFFC5200)
    val Glass = Color(0xD90E1B22)
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val Grotesk = FontFamily(
    Font(R.font.space_grotesk_medium, FontWeight.Medium),
    Font(R.font.space_grotesk_bold, FontWeight.Bold),
)

private val base = TextStyle(fontFamily = Inter, color = Km.Text)

private val KmTypography = Typography(
    headlineLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 33.sp, color = Km.Text),
    headlineMedium = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 28.sp, color = Km.Text),
    titleLarge = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, color = Km.Text),
    titleMedium = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
    titleSmall = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.copy(fontSize = 12.sp, lineHeight = 17.sp, color = Km.Muted),
    labelMedium = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = base.copy(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
)

@Composable
fun KilomorphTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Km.Lime, onPrimary = Km.Bg, background = Km.Bg, surface = Km.Card,
            onBackground = Km.Text, onSurface = Km.Text,
        ),
        typography = KmTypography,
        content = content,
    )
}
