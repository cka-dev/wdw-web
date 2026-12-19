package net.winedownwednesday.web.composables

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ── Accent / brand colours ────────────────────────────────────────────────
val WdwOrange                 = Color(0xFFFF7F33)  // Vibrant brand decorative accent (icons/bars/rings)
val WdwOrangeLightText        = Color(0xFFA84208)  // ≥ 5.0:1 WCAG AA orange ink on Light canvas/surface/variant/callout
val WdwOrangeButton           = Color(0xFFB84A0A)  // ≥ 5.22:1 WCAG AA orange fill with white text (Light)
val WdwBannerFillLight        = Color(0xFFB84A0A)  // 5.22:1 WCAG AA white-text banner & primary CTA fill (Light)
val WdwBannerFillDark         = Color(0xFFC24E10)  // 4.78:1 WCAG AA white-text banner & primary CTA fill (Dark)
val WdwAccentSurfaceLight     = Color(0xFFFCECE2)  // Tinted callout surface (Light)
val WdwAccentSurfaceDark      = Color(0xFF2B1B12)  // Tinted callout surface (Dark)
val WdwSuccessLight           = Color(0xFF2E7D32)  // ≥ 4.5:1 WCAG AA success text/icon & white-text button fill (Light)
val WdwSuccessDark            = Color(0xFF4CAF50)  // ≥ 7.0:1 WCAG AA success text/icon on Dark surface
val WdwSuccessSurfaceLight    = Color(0xFFE8F5E9)  // Tinted verified-email surface (Light)
val WdwSuccessSurfaceDark     = Color(0xFF132615)  // Tinted verified-email surface (Dark)
val WdwDangerLight            = Color(0xFFC62828)  // ≥ 4.8:1 WCAG AA danger text/icon (Light)
val WdwDangerDark             = Color(0xFFFF6B6B)  // ≥ 6.2:1 WCAG AA danger text/icon (Dark)
val WdwDangerSurfaceLight     = Color(0xFFFDECEC)  // Error banner surface (Light)
val WdwDangerSurfaceDark      = Color(0xFF2A1111)  // Error banner surface (Dark)
val WdwDisabledFillLight      = Color(0xFFDFD5CA)  // Disabled button fill (Light)
val WdwDisabledTextLight      = Color(0xFF5C4F4C)  // ≥ 5.0:1 WCAG AA disabled button label (Light)
val WdwDisabledFillDark       = Color(0xFF352E31)  // Disabled button fill (Dark)
val WdwDisabledTextDark       = Color(0xFFB2A7A2)  // ≥ 5.2:1 WCAG AA disabled button label (Dark)
val WdwBurgundy               = Color(0xFF800020)
val WdwBurgundyLight          = Color(0xFF7A1830)
val WdwWineBackdrop           = Color(0xFFF7F3EC)  // Editorial warm ivory showcase frame for bottle photography
const val VinoAvatarUrl =
    "https://storage.googleapis.com/" +
    "wdw-app-52a3c.firebasestorage.app/" +
    "vino_avatar.png"

// ── Dark palette (obsidian & warm espresso — zero Material You purple leaks) ──
private val DarkBackground            = Color(0xFF000000)
private val DarkSurface               = Color(0xFF1A1A1A)
private val DarkSurfaceVariant        = Color(0xFF2D2A2B)
private val DarkPrimary               = Color(0xFF181617)
private val DarkPrimaryContainer      = Color(0xFF2D1E16)
private val DarkOnPrimaryContainer    = Color(0xFFFFE0C2)
private val DarkSecondaryContainer    = Color(0xFF2B2426)
private val DarkOnBackground          = Color(0xFFFFFFFF)
private val DarkOnSurface             = Color(0xFFFFFFFF)
private val DarkOnSurfaceVariant      = Color(0xFFC8C0BC)
private val DarkOnPrimary             = Color(0xFFFFFFFF)
private val DarkOutline               = Color(0xFF5A5052)
private val DarkOutlineVariant        = Color(0xFF342E30)
private val DarkError                 = Color(0xFFFF6B6B)
private val DarkOnError               = Color(0xFF330000)
private val DarkErrorContainer        = Color(0xFF4D1A1A)
private val DarkOnErrorContainer      = Color(0xFFFFDAD6)

// ── Light palette (editorial ivory / champagne linen) ───────────────────────
val LightBackground             = Color(0xFFFAF6EE)  // warm editorial ivory parchment
val LightSurface                = Color(0xFFFFFFFF)  // clean crisp card surface
val LightSurfaceVariant         = Color(0xFFF0E8DA)  // warm linen tonal surface
val LightPrimary                = Color(0xFFF3ECDF)  // champagne-linen header & nav bar
val LightOnBackground           = Color(0xFF1C1714)  // deep espresso ink
val LightOnSurface              = Color(0xFF1C1714)
val LightOnSurfaceVariant       = Color(0xFF5C5048)
val LightOnPrimary              = Color(0xFF1C1714)
val LightPrimaryContainer       = Color(0xFFF8DFC7)  // soft warm apricot-linen highlight
val LightOnPrimaryContainer     = Color(0xFF3B1E08)  // rich espresso-brown ink
val LightSecondaryContainer     = Color(0xFFEBE1D1)
val LightOutline                = Color(0xFF8C7E70)
val LightOutlineVariant         = Color(0xFFDFD5C5)
val LightError                  = Color(0xFFB3261E)
val LightOnError                = Color(0xFFFFFFFF)
val LightErrorContainer         = Color(0xFFFCE8E6)
val LightOnErrorContainer       = Color(0xFF410E0B)

// Subtle champagne accent stops (retained for compatibility where gentle warm highlights are desired)
val ChampagneLight              = Color(0xFFFAF6EE)
val ChampagneDark               = Color(0xFFF0E6D4)

private fun wdwDarkColorScheme() = darkColorScheme(
    primary                 = DarkPrimary,
    onPrimary               = DarkOnPrimary,
    primaryContainer        = DarkPrimaryContainer,
    onPrimaryContainer      = DarkOnPrimaryContainer,
    secondary               = DarkSurfaceVariant,
    onSecondary             = DarkOnSurface,
    secondaryContainer      = DarkSecondaryContainer,
    onSecondaryContainer    = DarkOnSurface,
    tertiary                = WdwBurgundy,
    onTertiary              = Color.White,
    tertiaryContainer       = Color(0xFF47101E),
    onTertiaryContainer     = Color(0xFFFFD9DE),
    background              = DarkBackground,
    onBackground            = DarkOnBackground,
    surface                 = DarkSurface,
    onSurface               = DarkOnSurface,
    surfaceVariant          = DarkSurfaceVariant,
    onSurfaceVariant        = DarkOnSurfaceVariant,
    surfaceContainerLowest  = Color(0xFF0A0909),
    surfaceContainerLow     = Color(0xFF141213),
    surfaceContainer        = Color(0xFF1A1819),
    surfaceContainerHigh    = Color(0xFF232021),
    surfaceContainerHighest = Color(0xFF2D292A),
    outline                 = DarkOutline,
    outlineVariant          = DarkOutlineVariant,
    error                   = DarkError,
    onError                 = DarkOnError,
    errorContainer          = DarkErrorContainer,
    onErrorContainer        = DarkOnErrorContainer,
)

private fun wdwLightColorScheme() = lightColorScheme(
    primary                 = LightPrimary,
    onPrimary               = LightOnPrimary,
    primaryContainer        = LightPrimaryContainer,
    onPrimaryContainer      = LightOnPrimaryContainer,
    secondary               = LightSurfaceVariant,
    onSecondary             = LightOnSurface,
    secondaryContainer      = LightSecondaryContainer,
    onSecondaryContainer    = LightOnSurface,
    tertiary                = WdwBurgundyLight,
    onTertiary              = Color.White,
    tertiaryContainer       = Color(0xFFF6DCE1),
    onTertiaryContainer     = Color(0xFF440B19),
    background              = LightBackground,
    onBackground            = LightOnBackground,
    surface                 = LightSurface,
    onSurface               = LightOnSurface,
    surfaceVariant          = LightSurfaceVariant,
    onSurfaceVariant        = LightOnSurfaceVariant,
    surfaceContainerLowest  = Color(0xFFFFFFFF),
    surfaceContainerLow     = Color(0xFFFCF9F3),
    surfaceContainer        = Color(0xFFF7F2E8),
    surfaceContainerHigh    = Color(0xFFF1EADC),
    surfaceContainerHighest = Color(0xFFEBE2D1),
    outline                 = LightOutline,
    outlineVariant          = LightOutlineVariant,
    error                   = LightError,
    onError                 = LightOnError,
    errorContainer          = LightErrorContainer,
    onErrorContainer        = LightOnErrorContainer,
)

private val WdwDarkColorScheme = wdwDarkColorScheme()
private val WdwLightColorScheme = wdwLightColorScheme()
private val WdwDarkTextSelectionColors = TextSelectionColors(
    handleColor     = WdwOrange,
    backgroundColor = WdwOrange.copy(alpha = 0.35f),
)
private val WdwLightTextSelectionColors = TextSelectionColors(
    handleColor     = WdwOrangeLightText,
    backgroundColor = WdwOrange.copy(alpha = 0.28f),
)

// ── CompositionLocal so any composable can read the current mode ───────────
val LocalIsDarkTheme = staticCompositionLocalOf { true }

/**
 * Returns a WCAG AA compliant WDW orange text/link/active-icon accent for the
 * active theme (`#FF7F33` on dark surfaces, `#A84208` on light ivory surfaces).
 */
@Composable
fun wdwAccentColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwOrange else WdwOrangeLightText

/**
 * Mandatory WCAG AA (`>= 4.5:1`) fill for ALL white-text (`#FFFFFF`) orange
 * banners and primary CTAs (`#B84A0A` Light [5.22:1] / `#C24E10` Dark [4.78:1]).
 */
@Composable
fun wdwBannerFill(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwBannerFillDark else WdwBannerFillLight

@Composable
fun wdwAccentSurface(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwAccentSurfaceDark else WdwAccentSurfaceLight

@Composable
fun wdwSuccessColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwSuccessDark else WdwSuccessLight

@Composable
fun wdwSuccessSurface(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwSuccessSurfaceDark else WdwSuccessSurfaceLight

@Composable
fun wdwDangerColor(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwDangerDark else WdwDangerLight

@Composable
fun wdwDangerSurface(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwDangerSurfaceDark else WdwDangerSurfaceLight

@Composable
fun wdwDisabledButtonFill(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwDisabledFillDark else WdwDisabledFillLight

@Composable
fun wdwDisabledButtonText(isDark: Boolean = LocalIsDarkTheme.current): Color =
    if (isDark) WdwDisabledTextDark else WdwDisabledTextLight

/**
 * Primary filled CTA button colors with ≥ 4.78:1 WCAG AA contrast in both Dark
 * and Light modes, and ≥ 4.5:1 contrast for disabled states.
 */
@Composable
fun wdwPrimaryButtonColors(isDark: Boolean = LocalIsDarkTheme.current): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = wdwBannerFill(isDark),
        contentColor = Color.White,
        disabledContainerColor = wdwDisabledButtonFill(isDark),
        disabledContentColor = wdwDisabledButtonText(isDark),
    )

/**
 * Secondary burgundy CTA button colors with high contrast in both themes.
 */
@Composable
fun wdwBurgundyButtonColors(isDark: Boolean = LocalIsDarkTheme.current): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = WdwBurgundy,
        contentColor = Color.White,
        disabledContainerColor = wdwDisabledButtonFill(isDark),
        disabledContentColor = wdwDisabledButtonText(isDark),
    )

/**
 * Theme-aware `OutlinedTextField` colors that adapt cleanly between Dark Mode
 * and Editorial Ivory Light Mode with accessible labels, borders, and text.
 */
@Composable
fun wdwOutlinedTextFieldColors(
    isDark: Boolean = LocalIsDarkTheme.current,
): TextFieldColors {
    val accent = wdwAccentColor(isDark)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outline
    return OutlinedTextFieldDefaults.colors(
        focusedBorderColor = accent,
        unfocusedBorderColor = outline,
        focusedLabelColor = accent,
        unfocusedLabelColor = onSurfaceVariant,
        cursorColor = accent,
        focusedTextColor = onSurface,
        unfocusedTextColor = onSurface,
        disabledTextColor = onSurface.copy(alpha = 0.55f),
        disabledBorderColor = outline.copy(alpha = 0.4f),
        disabledLabelColor = onSurfaceVariant.copy(alpha = 0.55f),
        focusedPlaceholderColor = onSurfaceVariant.copy(alpha = 0.7f),
        unfocusedPlaceholderColor = onSurfaceVariant.copy(alpha = 0.7f),
        focusedTrailingIconColor = onSurfaceVariant,
        unfocusedTrailingIconColor = onSurfaceVariant,
        focusedLeadingIconColor = accent,
        unfocusedLeadingIconColor = onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwTheme(
    isDark: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (isDark) WdwDarkColorScheme else WdwLightColorScheme
    val selectionColors = if (isDark) WdwDarkTextSelectionColors else WdwLightTextSelectionColors
    val isTouchDevice = isTouchDeviceCurrent()
    val focusRingIndication = rememberWdwFocusRingIndication(isDark = isDark)
    CompositionLocalProvider(
        LocalIsDarkTheme provides isDark,
        LocalIsTouchDevice provides isTouchDevice,
        LocalTextSelectionColors provides selectionColors,
    ) {
        MaterialExpressiveTheme(
            colorScheme  = colorScheme,
            motionScheme = MotionScheme.expressive(),
            content      = {
                CompositionLocalProvider(
                    LocalTextSelectionColors provides selectionColors,
                    LocalIndication provides focusRingIndication,
                ) {
                    WdwTextContextMenuProvider(content = content)
                }
            }
        )
    }
}
