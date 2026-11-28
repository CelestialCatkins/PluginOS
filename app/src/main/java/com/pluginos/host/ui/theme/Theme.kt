package com.pluginos.host.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 字体层级（《界面设计》§3.2.2）：系统字体栈，不引入外部中文字体（门禁 12.2-8 免检）。
 * Display 28/600 · H1 22/600 · H2 18/600 · Body-L 16/400 · Body-M 14/400
 * Label 13/500 · Caption 12/400
 */
val PluginOsTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp, lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp, lineHeight = 26.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 26.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 22.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 13.sp, lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 16.sp
    )
)

private val LightScheme = lightColorScheme(
    primary = PluginOsTokens.Colors.brand,
    onPrimary = PluginOsTokens.Colors.brandTextOn,
    primaryContainer = PluginOsTokens.Colors.brandSoft,
    onPrimaryContainer = PluginOsTokens.Colors.brand,
    background = PluginOsTokens.Colors.bgCanvas,
    onBackground = PluginOsTokens.Colors.textPrimary,
    surface = PluginOsTokens.Colors.bgSurface,
    onSurface = PluginOsTokens.Colors.textPrimary,
    surfaceVariant = PluginOsTokens.Colors.bgSubtle,
    onSurfaceVariant = PluginOsTokens.Colors.textSecondary,
    outline = PluginOsTokens.Colors.border,
    outlineVariant = PluginOsTokens.Colors.borderStrong,
    error = PluginOsTokens.Colors.error,
    onError = PluginOsTokens.Colors.textInverse,
    errorContainer = PluginOsTokens.Colors.errorSoft,
    onErrorContainer = PluginOsTokens.Colors.error
)

/**
 * MVP 声明：默认浅色主题，未声明暗色适配。
 * 系统切暗色时仍使用浅色 Token（themes.xml 已关闭 forceDark），
 * 保证不出现不可读内容（《界面设计》§3.1.4-6 / 门禁 12.4-6）。
 */
@Composable
fun PluginOsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightScheme,
        typography = PluginOsTypography,
        content = content
    )
}
