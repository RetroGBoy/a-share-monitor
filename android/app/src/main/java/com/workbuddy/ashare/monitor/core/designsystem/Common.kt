package com.workbuddy.ashare.monitor.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 可折叠卡片：标题栏点击展开/收起。
 * - 非受控：仅用 initiallyOpen 作为初始值，内部自行维护开合。
 * - 受控：传入 controlledOpen 后，开合完全由外部状态决定；点击标题回调 onToggle 由外部更新状态。
 *   这样月份轴等外部入口点击后，对应卡片能立即响应展开。
 */
@Composable
fun CollapsibleCard(
    title: @Composable RowScope.() -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = FinColors.Gold,
    initiallyOpen: Boolean = false,
    controlledOpen: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var internalOpen by remember { mutableStateOf(initiallyOpen) }
    val open = controlledOpen ?: internalOpen
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(FinColors.Surface)
            .border(1.dp, if (open) accent.copy(alpha = 0.5f) else FinColors.Line, RoundedCornerShape(12.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().clickable {
                if (controlledOpen != null) onToggle?.invoke()
                else internalOpen = !internalOpen
            }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            title()
            Text(if (open) "▾" else "▸", color = accent, fontSize = 14.sp)
        }
        AnimatedVisibility(visible = open) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), content = content)
        }
    }
}

/** 键值行（左标签 / 右内容）。 */
@Composable
fun LabelValue(label: String, value: String, labelColor: Color = FinColors.Muted, valueColor: Color = FinColors.Text) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, color = labelColor, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(64.dp))
        Text(value, color = valueColor, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
    }
}

/** 链式节点：A → B → C。 */
@Composable
fun FlowChain(items: List<String>, highlightIndex: Int = -1, color: Color = FinColors.Gold) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { i, item ->
            if (i > 0) Text("→", color = FinColors.Faint, fontSize = 11.sp)
            Box(
                Modifier.clip(RoundedCornerShape(8.dp))
                    .background(if (i == highlightIndex) color.copy(alpha = 0.2f) else FinColors.Surface2)
                    .border(1.dp, if (i == highlightIndex) color else FinColors.Line, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(item, color = if (i == highlightIndex) color else FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** 等级徽章。 */
@Composable
fun LevelBadge(text: String, color: Color) {
    Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(color.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 2.dp))
}

/** 通用子标题（小标题 + 说明）。 */
@Composable
fun BlockTitle(title: String, color: Color = FinColors.Gold) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(width = 3.dp, height = 15.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(title, color = FinColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** 空态/无数据提示。 */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(text, color = FinColors.Faint, fontSize = 12.sp, textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(16.dp))
}
