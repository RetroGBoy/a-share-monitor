package com.workbuddy.ashare.monitor.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 金融主题配色「暗夜流金」：深靛蓝底 + 香槟金主色 + 冷暖分层，A股 红涨绿跌。
 * 层级：Bg(最深) < Surface < Surface2 < Surface3(最亮)，保证视觉重心落在数据卡与金色强调。
 */
object FinColors {
    val Bg = Color(0xFF0A101C)          // 深靛蓝底
    val Surface = Color(0xFF121C2C)     // 卡片
    val Surface2 = Color(0xFF1A273B)    // 卡片内层
    val Surface3 = Color(0xFF243651)    // 高亮层
    val Text = Color(0xFFF2F6FC)        // 主文字
    val Muted = Color(0xFF9DB0C9)       // 次文字
    val Faint = Color(0xFF6B809C)       // 弱文字
    val Line = Color(0xFF2A3B54)        // 描边
    val Up = Color(0xFFFF4D4F)          // 红 = 涨/关注/做多
    val UpSoft = Color(0x26FF4D4F)
    val Down = Color(0xFF17C964)        // 绿 = 跌/回避/风险
    val DownSoft = Color(0x2117C964)
    val Gold = Color(0xFFF7C65A)        // 香槟金主强调
    val GoldSoft = Color(0x2BF7C65A)
    val Blue = Color(0xFF4C9AFF)
    val Purple = Color(0xFFB388FF)
    val Orange = Color(0xFFFFA94D)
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
