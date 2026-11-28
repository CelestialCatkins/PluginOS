package com.pluginos.host.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 设计 Token 集中管理（《界面设计》§3）。
 * 业务代码禁止散落魔法值：颜色/间距/圆角/动效一律引用本文件。
 */
object PluginOsTokens {

    // ---- 3.1 颜色（浅色主题，默认；MVP 未声明暗色，forceDark 已显式关闭）----
    object Colors {
        val bgCanvas = Color(0xFFF6F6F3)
        val bgSurface = Color(0xFFFFFFFF)
        val bgSubtle = Color(0xFFEFEFEA)
        val bgHover = Color(0xFFE9E9E3)
        val border = Color(0xFFDEDED6)
        val borderStrong = Color(0xFFB8B8AE)
        val textPrimary = Color(0xFF1A1A17)
        val textSecondary = Color(0xFF5A5A54)
        val textTertiary = Color(0xFF8A8A82)   // 仅占位符/时间戳，不得用于关键信息
        val textInverse = Color(0xFFFFFFFF)

        val brand = Color(0xFF0E7C66)
        val brandHover = Color(0xFF0A6655)
        val brandSoft = Color(0xFFE3F2EE)
        val brandTextOn = Color(0xFFFFFFFF)

        val success = Color(0xFF15803D)
        val successSoft = Color(0xFFE7F5EC)
        val warning = Color(0xFFB45309)
        val warningSoft = Color(0xFFFDF1E3)
        val error = Color(0xFFB91C1C)
        val errorSoft = Color(0xFFFBE9E9)
        val info = Color(0xFF1D4ED8)
        val infoSoft = Color(0xFFE8EEFC)
    }

    // ---- 3.3 间距与网格：基准 4dp，主节奏 8dp ----
    object Space {
        val s1: Dp = 4.dp
        val s2: Dp = 8.dp
        val s3: Dp = 12.dp
        val s4: Dp = 16.dp
        val s5: Dp = 24.dp
        val s6: Dp = 32.dp
        val s7: Dp = 48.dp
    }

    // ---- 3.4 圆角 ----
    object Radius {
        val xs: Dp = 6.dp
        val sm: Dp = 8.dp
        val md: Dp = 12.dp
        val lg: Dp = 16.dp
        val full: Dp = 999.dp
    }

    // ---- 3.5 阴影层级 ----
    object Elevation {
        val e1: Dp = 1.dp
        val e2: Dp = 4.dp
        val e3: Dp = 8.dp
    }

    // ---- 3.6 动效 ----
    object Motion {
        const val FAST = 120
        const val BASE = 200
        const val SLOW = 280
    }

    // ---- 触控目标（§8-5：≥48dp）----
    val minTouchTarget: Dp = 48.dp
    val disabledAlpha = 0.38f
}
