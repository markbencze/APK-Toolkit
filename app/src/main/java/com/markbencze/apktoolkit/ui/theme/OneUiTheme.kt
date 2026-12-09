package com.markbencze.apktoolkit.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

enum class ThemeMode(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("One UI Light"),
    DARK("One UI Dark")
}

@Immutable
data class OneUiColors(
    val background: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val primaryBlue: Color,
    val primaryBlueContainer: Color,
    val onPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val divider: Color,
    val borderSubtle: Color,
    val successGreen: Color,
    val successContainer: Color,
    val warningAmber: Color,
    val warningContainer: Color,
    val errorRed: Color,
    val errorContainer: Color,
    val navBarBackground: Color,
    val pillSelected: Color,
    val isDark: Boolean
)

val OneUiLightColors = OneUiColors(
    background = Color(0xFFF6F6F8),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFFFFFFF),
    surfaceSubtle = Color(0xFFECECEF),
    primaryBlue = Color(0xFF0381FE),
    primaryBlueContainer = Color(0xFFE3F1FF),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF010102),
    textSecondary = Color(0xFF5C5C62),
    textTertiary = Color(0xFF8E8E93),
    divider = Color(0xFFE5E5EA),
    borderSubtle = Color(0xFFDCDCE0),
    successGreen = Color(0xFF1A9E54),
    successContainer = Color(0xFFE4F7EC),
    warningAmber = Color(0xFFD97706),
    warningContainer = Color(0xFFFEF3C7),
    errorRed = Color(0xFFD93025),
    errorContainer = Color(0xFFFCE8E6),
    navBarBackground = Color(0xFFF6F6F8),
    pillSelected = Color(0xFFE6E6EA),
    isDark = false
)

val OneUiDarkColors = OneUiColors(
    background = Color(0xFF010102),
    surfaceCard = Color(0xFF17171A),
    surfaceElevated = Color(0xFF222226),
    surfaceSubtle = Color(0xFF2B2B30),
    primaryBlue = Color(0xFF3E91FF),
    primaryBlueContainer = Color(0xFF132A4A),
    onPrimary = Color(0xFFFFFFFF),
    textPrimary = Color(0xFFFAFAFC),
    textSecondary = Color(0xFFA0A0A8),
    textTertiary = Color(0xFF6E6E77),
    divider = Color(0xFF28282D),
    borderSubtle = Color(0xFF323238),
    successGreen = Color(0xFF34C77B),
    successContainer = Color(0xFF123322),
    warningAmber = Color(0xFFFBBF24),
    warningContainer = Color(0xFF38290A),
    errorRed = Color(0xFFFF5A52),
    errorContainer = Color(0xFF3B1514),
    navBarBackground = Color(0xFF010102),
    pillSelected = Color(0xFF25252A),
    isDark = true
)

@Immutable
data class OneUiTypography(
    val expandedHeader: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    val collapsedHeader: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    val sectionTitle: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    val itemTitle: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    val itemSubtitle: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    val body: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    val codeMono: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    val badge: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

@Immutable
data class OneUiShapes(
    val cardRadius: RoundedCornerShape = RoundedCornerShape(26.dp),
    val subCardRadius: RoundedCornerShape = RoundedCornerShape(18.dp),
    val buttonRadius: RoundedCornerShape = RoundedCornerShape(22.dp),
    val pillRadius: RoundedCornerShape = RoundedCornerShape(50),
    val badgeRadius: RoundedCornerShape = RoundedCornerShape(8.dp)
)

val LocalOneUiColors = staticCompositionLocalOf { OneUiLightColors }
val LocalOneUiTypography = staticCompositionLocalOf { OneUiTypography() }
val LocalOneUiShapes = staticCompositionLocalOf { OneUiShapes() }

object OneUiTheme {
    val colors: OneUiColors
        @Composable get() = LocalOneUiColors.current
    val typography: OneUiTypography
        @Composable get() = LocalOneUiTypography.current
    val shapes: OneUiShapes
        @Composable get() = LocalOneUiShapes.current
}

@Composable
fun ApkToolkitOneUiTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (useDark) OneUiDarkColors else OneUiLightColors
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colors.background.toArgb()
            window.navigationBarColor = colors.navBarBackground.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(
        LocalOneUiColors provides colors,
        LocalOneUiTypography provides OneUiTypography(),
        LocalOneUiShapes provides OneUiShapes()
    ) {
        content()
    }
}
