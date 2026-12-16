package com.workbuddy.ashare.monitor.feature.signals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*
import java.util.Calendar

/** 选股信号：按月份切换关注/回避方向与仓位建议。 */
@Composable
fun SignalsScreen() {
    val data = remember { StaticRepo.arr("signalData") }
    val m = remember { Calendar.getInstance().get(Calendar.MONTH) + 1 }
    val initial = remember { monthToIndex(m) }
    var sel by remember { mutableIntStateOf(initial) }
    val s = data[sel].asJsonObject

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("月度选股信号", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("按月份给出关注/回避方向与仓位建议（示意，非投资建议）。", color = FinColors.Muted, fontSize = 12.sp)
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                data.forEachIndexed { i, el ->
                    val key = el.asJsonObject.str("key")
                    val active = i == sel
                    Text(key, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                            .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(8.dp))
                            .clickable { sel = i }.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
        }
        item {
            SectionCard(accent = FinColors.Gold) {
                Text(s.str("title"), color = FinColors.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(4.dp))
                Text(s.str("meta"), color = FinColors.Faint, fontSize = 11.sp)
                Spacer(Modifier.height(14.dp))
                // 关注 / 回避 双列
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SignalBox("关注方向", s.arrOf("focus"), FinColors.Down, Modifier.weight(1f))
                    SignalBox("回避方向", s.arrOf("avoid"), FinColors.Up, Modifier.weight(1f))
                }
                Spacer(Modifier.height(14.dp))
                val pos = s.intOf("pos")
                val pc = if (pos >= 65) FinColors.Up else if (pos <= 45) FinColors.Down else FinColors.Gold
                BlockTitle("仓位建议（示意，非投资建议）", pc)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(FinColors.Surface2)) {
                        Box(Modifier.fillMaxWidth(fraction = pos / 100f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(pc))
                    }
                    Text("${pos}%", color = pc, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(s.str("posLv"), color = pc, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(s.str("posNote"), color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

@Composable
private fun SignalBox(title: String, items: com.google.gson.JsonArray, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(color))
            Text(title, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        items.forEach { el ->
            val o = el.asJsonObject
            Column(Modifier.padding(bottom = 8.dp)) {
                Text("· ${o.str("t")}", color = FinColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
                Text(o.str("why"), color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

private fun monthToIndex(m: Int) = when (m) {
    11, 12 -> 0
    1 -> 1
    2 -> 2
    3 -> 3
    4 -> 4
    else -> 2
}
