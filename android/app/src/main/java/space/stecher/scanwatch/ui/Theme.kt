package space.stecher.scanwatch.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Visual style inspired by the Withings app: warm off-white page, white cards, near-black text,
 * one pastel palette per health category. Colour values follow the original app's design tokens;
 * no fonts, icons or images are taken from it (the original font is commercial – we use the
 * system font with heavier weights for numbers).
 */

/** Colours of one health category: card, hero header, accent (icons/graph), text on card. */
data class CategoryColors(val card: Color, val hero: Color, val accent: Color, val onCard: Color)

enum class HealthCategory { HEART, RESPIRATORY, BODY, ACTIVITY, SLEEP }

private val LightCategories = mapOf(
    HealthCategory.HEART to CategoryColors(Color(0xFFF9DCE4), Color(0xFFF3B9CA), Color(0xFFDC2E5F), Color(0xFF8C1838)),
    HealthCategory.RESPIRATORY to CategoryColors(Color(0xFFB5E1ED), Color(0xFF81CCE1), Color(0xFF2A788C), Color(0xFF164955)),
    HealthCategory.BODY to CategoryColors(Color(0xFFE6CDEF), Color(0xFFC9ACE3), Color(0xFF564AAE), Color(0xFF29295F)),
    HealthCategory.ACTIVITY to CategoryColors(Color(0xFFFFEDBB), Color(0xFFFED557), Color(0xFF876C15), Color(0xFF514009)),
    // Sleep is dark in both modes, like the original app's night-blue category.
    HealthCategory.SLEEP to CategoryColors(Color(0xFF3F4876), Color(0xFF32385E), Color(0xFF9CAADC), Color(0xFFE3E8F5)),
)

private val DarkCategories = mapOf(
    HealthCategory.HEART to CategoryColors(Color(0xFF5E1027), Color(0xFFAE1E47), Color(0xFFF3B9CA), Color(0xFFFCEEF2)),
    HealthCategory.RESPIRATORY to CategoryColors(Color(0xFF123A44), Color(0xFF1C5766), Color(0xFF81CCE1), Color(0xFFE3F4F9)),
    HealthCategory.BODY to CategoryColors(Color(0xFF2B2A63), Color(0xFF3B3985), Color(0xFFC9ACE3), Color(0xFFF4E9F7)),
    HealthCategory.ACTIVITY to CategoryColors(Color(0xFF433506), Color(0xFF624E0D), Color(0xFFE7BC2C), Color(0xFFFFEDBB)),
    HealthCategory.SLEEP to CategoryColors(Color(0xFF2B3155), Color(0xFF3F4876), Color(0xFF9CAADC), Color(0xFFE3E8F5)),
)

val LocalCategories = staticCompositionLocalOf { LightCategories }

@Composable
fun categoryColors(c: HealthCategory): CategoryColors = LocalCategories.current.getValue(c)

private val Light = lightColorScheme(
    primary = Color(0xFF0F0F0F), onPrimary = Color.White,
    secondary = Color(0xFF45413E), onSecondary = Color.White,
    background = Color(0xFFF7F5F3), onBackground = Color(0xFF0F0F0F),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF0F0F0F),
    surfaceVariant = Color(0xFFF2EEEA), onSurfaceVariant = Color(0xFF45413E),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFF2EEEA),
    secondaryContainer = Color(0xFFDDD9D5), onSecondaryContainer = Color(0xFF0F0F0F),
    outline = Color(0xFF918C88), outlineVariant = Color(0xFFDDD9D5),
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF7F5F3), onPrimary = Color(0xFF0F0F0F),
    secondary = Color(0xFFDDD9D5), onSecondary = Color(0xFF0F0F0F),
    background = Color(0xFF0F0F0F), onBackground = Color(0xFFF7F5F3),
    surface = Color(0xFF2D2B28), onSurface = Color(0xFFF7F5F3),
    surfaceVariant = Color(0xFF45413E), onSurfaceVariant = Color(0xFFDDD9D5),
    surfaceContainer = Color(0xFF2D2B28), surfaceContainerHigh = Color(0xFF45413E),
    secondaryContainer = Color(0xFF53504C), onSecondaryContainer = Color(0xFFF7F5F3),
    outline = Color(0xFF918C88), outlineVariant = Color(0xFF53504C),
    error = Color(0xFFF2B8B5),
)

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Big metric numbers. */
val ValueStyle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
val HeroValueStyle = TextStyle(fontSize = 56.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
)

@Composable
fun ScanWatchTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalCategories provides if (dark) DarkCategories else LightCategories) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = AppTypography, shapes = AppShapes,
            content = content)
    }
}
