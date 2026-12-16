package com.workbuddy.ashare.monitor.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 金融主题配色：沿用原 APP 深色金融盘面风格，A股 红涨绿跌。 */
object FinColors {
    val Bg = Color(0xFF0D1420)
    val Surface = Color(0xFF151F2E)
    val Surface2 = Color(0xFF1C293A)
    val Surface3 = Color(0xFF243449)
    val Text = Color(0xFFE9F0F7)
    val Muted = Color(0xFF93A7BD)
    val Faint = Color(0xFF647A92)
    val Line = Color(0xFF28394E)
    val Up = Color(0xFFF0453A)     // 红 = 涨/关注/做多
    val UpSoft = Color(0x24F0453A)
    val Down = Color(0xFF1DB673)   // 绿 = 跌/回避/风险
    val DownSoft = Color(0x211DB673)
    val Gold = Color(0xFFF4B942)
    val Blue = Color(0xFF4A90FF)
    val Purple = Color(0xFFA879F0)
    val Orange = Color(0xFFFF9A3C)
}

private val DarkScheme = darkColorScheme(
    primary = FinColors.Gold,
    onPrimary = Color(0xFF1A1206),
    secondary = FinColors.Blue,
    background = FinColors.Bg,
    onBackground = FinColors.Text,
    surface = FinColors.Surface,
    onSurface = FinColors.Text,
    surfaceVariant = FinColors.Surface2,
    onSurfaceVariant = FinColors.Muted,
    outline = FinColors.Line,
    error = FinColors.Up
)

@Composable
fun FinTheme(content: @Composable () -> Unit) {
    // 金融盘面固定深色，保证专业一致的观感
    MaterialTheme(colorScheme = DarkScheme, content = content)
}
