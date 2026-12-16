package com.workbuddy.ashare.monitor.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 区块卡片：统一的圆角 + 描边容器。 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    accent: Color = FinColors.Gold,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(FinColors.Surface)
            .border(1.dp, FinColors.Line, RoundedCornerShape(14.dp))
            .padding(16.dp),
        content = content
    )
}

/** 区块标题：左侧色条 + 标题。 */
@Composable
fun SectionTitle(title: String, accent: Color = FinColors.Gold) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(width = 3.dp, height = 16.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Text(title, color = FinColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** 指标胶囊：数值 + 标签。 */
@Composable
fun StatPill(label: String, value: String, color: Color = FinColors.Text, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(FinColors.Surface2)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = color, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(2.dp))
        Text(label, color = FinColors.Muted, fontSize = 11.sp)
    }
}

/** 状态标签。 */
@Composable
fun Tag(text: String, color: Color = FinColors.Gold, modifier: Modifier = Modifier) {
    Text(
        text,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/** 信息行：键-值。 */
@Composable
fun InfoRow(key: String, value: String, valueColor: Color = FinColors.Text) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(key, color = FinColors.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1.4f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** 主按钮。 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, enabled: Boolean = true, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) FinColors.Gold else FinColors.Surface3)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color(0xFF1A1206) else FinColors.Muted,
            fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

/** 次按钮。 */
@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Transparent)
            .border(1.dp, FinColors.Line, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}
