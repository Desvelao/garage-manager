package app.garage_manager.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.garage_manager.R

// Fonts are bundled (res/font) so they work offline; licences in docs/licenses.

val Barlow = FontFamily(
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
)

private fun mono(weight: FontWeight) =
    Font(R.font.jetbrains_mono, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Monospaced digits for odometers, money and other figures that should line up. */
val JetBrainsMono = FontFamily(mono(FontWeight.Medium), mono(FontWeight.Bold))

private val Base = Typography()

internal val AppTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    displayMedium = Base.displayMedium.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    displaySmall = Base.displaySmall.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    headlineLarge = Base.headlineLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    headlineMedium = Base.headlineMedium.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    headlineSmall = Base.headlineSmall.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    titleLarge = Base.titleLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.Bold),
    titleMedium = Base.titleMedium.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold),
    titleSmall = Base.titleSmall.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold),
    bodyLarge = Base.bodyLarge.copy(fontFamily = Barlow),
    bodyMedium = Base.bodyMedium.copy(fontFamily = Barlow),
    bodySmall = Base.bodySmall.copy(fontFamily = Barlow),
    // Small labels are the uppercase captions of the design ("ODOMETER", "NEXT UP"): uppercase the string resource
    // where it is shown (e.g. `text.uppercase()`), the wider tracking is set here.
    labelLarge = Base.labelLarge.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp),
    labelMedium = Base.labelMedium.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
    labelSmall = Base.labelSmall.copy(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
)

/** Figure styles, outside Material's type scale. */
object NumberStyles {
    /** One odometer digit box. */
    val digit = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp)

    /** Headline figure: a total or a stat tile's value. */
    val large = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp)

    /** Inline figure in a list row. */
    val medium = TextStyle(fontFamily = JetBrainsMono, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
}
