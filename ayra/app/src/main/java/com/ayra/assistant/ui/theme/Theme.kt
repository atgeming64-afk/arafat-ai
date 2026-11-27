package com.ayra.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Arafat AI v3 theme — premium, dark-elegant, soft gradient.
 * Deep plum-purple background + pink + gold accent (a cute companion, not garish).
 * Glassmorphism: cards use a translucent surface over the gradient background.
 * Animations are light (scale / alpha only) so they never slow down replies.
 */
object ArafatAiColors {
    val Purple = Color(0xFF9D7BFF)
    val DeepPurple = Color(0xFF7C5CFF)
    val Pink = Color(0xFFFF7AB8)
    val SoftPink = Color(0xFFFF8FBF)
    val Gold = Color(0xFFF5C66B)
    val DarkBackground = Color(0xFF120E1E)
    val DarkSurface = Color(0xFF1E1830)
    val DarkSurfaceGlass = Color(0xB31E1830) // translucent — glassmorphism
    val DarkOnSurface = Color(0xFFF2EDFF)
    val LightBackground = Color(0xFFFBF7FF)
    val LightSurface = Color(0xFFFFFFFF)
    val LightPrimary = Color(0xFF6D4BD8)
    val LightPink = Color(0xFFE85A9B)
    val LightGold = Color(0xFFB98A1E)
}

val ArafatAiGradient: Brush
    get() = Brush.linearGradient(
        listOf(ArafatAiColors.DeepPurple, ArafatAiColors.Pink, ArafatAiColors.Gold),
    )

val ArafatAiOrbGradient: Brush
    get() = Brush.radialGradient(
        listOf(ArafatAiColors.Purple, ArafatAiColors.Pink),
    )

private val DarkColors = darkColorScheme(
    primary = ArafatAiColors.Purple,
    secondary = ArafatAiColors.Pink,
    tertiary = ArafatAiColors.Gold,
    background = ArafatAiColors.DarkBackground,
    surface = ArafatAiColors.DarkSurface,
    surfaceVariant = Color(0xFF2A2144),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = ArafatAiColors.DarkOnSurface,
    onSurface = ArafatAiColors.DarkOnSurface,
    primaryContainer = Color(0xFF3A2B6B),
    errorContainer = Color(0xFF4A2333),
)

private val LightColors = lightColorScheme(
    primary = ArafatAiColors.LightPrimary,
    secondary = ArafatAiColors.LightPink,
    tertiary = ArafatAiColors.LightGold,
    background = ArafatAiColors.LightBackground,
    surface = ArafatAiColors.LightSurface,
    surfaceVariant = Color(0xFFF1EAFB),
    onPrimary = Color.White,
    onBackground = Color(0xFF1B1230),
    onSurface = Color(0xFF1B1230),
    primaryContainer = Color(0xFFE9DEFF),
)

/** Glassmorphism card: translucent surface + soft border, rounded corners. */
@Composable
fun GlassCard(
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = { androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), content = content) },
    )
}

@Composable
fun ArafatAiTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
        ),
        typography = Typography(
            displayLarge = Typography().displayLarge.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif),
            titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
            titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
            bodyLarge = Typography().bodyLarge.copy(fontSize = 16.sp),
        ),
        content = content,
    )
}

/** Kept so older call sites keep compiling; new code should use [ArafatAiTheme]. */
@Deprecated("Use ArafatAiTheme", ReplaceWith("ArafatAiTheme(darkTheme, content)"))
@Composable
fun AyraTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    ArafatAiTheme(darkTheme, content)
}
