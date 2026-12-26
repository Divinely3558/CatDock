package com.catdock.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.catdock.app.data.ThemeMode

/**
 * 唯一渲染入口：支持「跟随系统 / 浅色 / 深色」三档，运行时实时切换。
 * 页面统一从 LocalPalette / LocalSpec 取色取值，不直接引用 Material 颜色。
 */
@Composable
fun CatdockTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }
    val palette = paletteFor(themeMode, systemDark)
    val spec = specOf()
    val view = LocalView.current
    val activityWindow = (LocalContext.current as? Activity)?.window

    if (!view.isInEditMode && activityWindow != null) {
        SideEffect {
            // 浅底：状态栏与手势条用品深色图标；深底反之
            WindowCompat.getInsetsController(activityWindow, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorSchemeOf(palette, dark),
        typography = catTypography(),
        shapes = Shapes(
            extraSmall = radiusShape(spec.controlRadius),
            small = radiusShape(spec.controlRadius),
            medium = radiusShape(spec.groupRadius),
            large = radiusShape(spec.groupRadius),
            extraLarge = radiusShape(spec.dialogRadius),
        ),
        content = {
            CompositionLocalProvider(
                LocalPalette provides palette,
                LocalSpec provides spec,
                content = content,
            )
        },
    )
}

private fun radiusShape(radius: Float): CornerBasedShape = RoundedCornerShape(radius.dp)

private fun colorSchemeOf(p: CatPalette, dark: Boolean) =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.primary,
        onPrimary = p.onPrimary,
        primaryContainer = p.surface,
        onPrimaryContainer = p.primary,
        secondary = p.accent,
        onSecondary = p.text,
        secondaryContainer = p.surface,
        onSecondaryContainer = p.text,
        tertiary = p.danger,
        onTertiary = p.onPrimary,
        background = p.bg,
        onBackground = p.text,
        surface = p.surface,
        onSurface = p.text,
        surfaceVariant = p.surface,
        onSurfaceVariant = p.text2,
        inverseSurface = p.text,
        inverseOnSurface = p.surface,
        outline = p.hairline,
        outlineVariant = p.hairline,
        error = p.danger,
        onError = p.onPrimary,
        errorContainer = p.surface,
        onErrorContainer = p.danger,
        scrim = p.scrim,
    )

/** 正文基准 16sp；标题靠字号与字重分层，不靠彩色 */
private fun catTypography() = Typography().let { base ->
    fun TextStyle.at(size: Int, weight: FontWeight? = null, line: Float = 1.4f) = copy(
        fontFamily = FontFamily.Default,
        fontWeight = weight ?: fontWeight,
        fontSize = size.sp,
        lineHeight = (size * line).sp,
    )
    base.copy(
        displaySmall = base.displaySmall.at(28, FontWeight.Medium),
        headlineMedium = base.headlineMedium.at(22, FontWeight.Medium),
        headlineSmall = base.headlineSmall.at(19, FontWeight.Medium),
        titleLarge = base.titleLarge.at(17, FontWeight.Medium),
        titleMedium = base.titleMedium.at(16),
        titleSmall = base.titleSmall.at(13),
        bodyLarge = base.bodyLarge.at(16),
        bodyMedium = base.bodyMedium.at(14),
        bodySmall = base.bodySmall.at(13),
        labelLarge = base.labelLarge.at(17, FontWeight.Medium),
        labelMedium = base.labelMedium.at(13),
        labelSmall = base.labelSmall.at(10),
    )
}
