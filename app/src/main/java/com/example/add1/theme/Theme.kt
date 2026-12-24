package com.example.add1.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.add1.R

/** The project's own teal and coral, with the teal darkened so that white text on it is readable. */
private val Colors = lightColorScheme(
    primary = Color(0xFF1C6B63),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EFEB),
    onPrimaryContainer = Color(0xFF12403B),
    secondary = Color(0xFF1C6B63),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5EFEB),
    onSecondaryContainer = Color(0xFF12403B),
    tertiary = Color(0xFFA3353B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE3E3),
    onTertiaryContainer = Color(0xFF7A1D22),
    background = Color(0xFFF5FAF9),
    onBackground = Color(0xFF12302D),
    surface = Color.White,
    onSurface = Color(0xFF12302D),
    surfaceVariant = Color(0xFFE9F3F1),
    onSurfaceVariant = Color(0xFF4A6763),
    surfaceTint = Color.White,
    outline = Color(0xFF7C9995),
    outlineVariant = Color(0xFFCFE0DD),
    error = Color(0xFFA3353B),
    onError = Color.White,
    errorContainer = Color(0xFFFFE3E3),
    onErrorContainer = Color(0xFF7A1D22),
)

/** Coral from the first version. Too light for text, so it is only used for decoration and badges. */
val Coral = Color(0xFFFF9C9F)

private val Jost = FontFamily(
    Font(R.font.jost_semibold, FontWeight.SemiBold),
    Font(R.font.jost_bold, FontWeight.Bold),
)
private val Inter = FontFamily(
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

private fun heading(size: Int, line: Int) =
    TextStyle(fontFamily = Jost, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = line.sp)

private fun body(size: Int, line: Int, weight: FontWeight = FontWeight.Medium) =
    TextStyle(fontFamily = Inter, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp)

private val Type = Typography(
    displaySmall = heading(40, 44),
    headlineMedium = heading(30, 36),
    headlineSmall = heading(26, 32),
    titleLarge = heading(22, 28),
    titleMedium = heading(19, 24),
    titleSmall = heading(17, 22),
    bodyLarge = body(16, 24),
    bodyMedium = body(14, 21),
    bodySmall = body(13, 18),
    labelLarge = body(15, 20, FontWeight.SemiBold),
    labelMedium = body(12, 16, FontWeight.SemiBold),
    labelSmall = body(11, 14, FontWeight.SemiBold),
)

private val Corners = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun AddTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Type, shapes = Corners, content = content)
}
