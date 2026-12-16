package com.workbuddy.ashare.monitor.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.workbuddy.ashare.monitor.domain.calc.currentWindow
import com.workbuddy.ashare.monitor.domain.calc.calcRecurring
import java.util.Calendar

/** 财经日历：当前窗口 + 月份轴 + 季节窗口卡 + 确定性事件推算。 */
@Composable
fun CalendarScreen() {
    val now = remember { Calendar.getInstance() }
    val month = remember { now.get(Calendar.MONTH) + 1 }
    val year = remember { now.get(Calendar.YEAR) }
    val day = remember { now.get(Calendar.DAY_OF_MONTH) }
    val cw = remember { currentWindow(month, day) }
    val windows = remember { StaticRepo.arr("windows") }
    val axis = remember { StaticRepo.arr("axisMonths") }
    val recurRules = remember { StaticRepo.arr("recurringRules") }
    val recurring = remember { calcRecurring(year, month, recurRules) }
    var openWin by remember { mutableStateOf(cw.win) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 当前窗口
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("当前季节窗口", FinColors.Gold)
                Spacer(Modifier.height(10.dp))
                Text("${month}/${day} · 今日", color = FinColors.Faint, fontSize = 11.sp)
                Spacer(Modifier.height(4.dp))
                Text(cw.title, color = FinColors.Gold, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(6.dp))
                Text(cw.desc, color = FinColors.Muted, fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        // 月份轴
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("年度窗口轴", FinColors.Blue)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    axis.forEach { el ->
                        val m = el.asJsonObject.intOf("m")
                        val t = el.asJsonObject.str("t").replace("<br>", " ")
                        val win = el.asJsonObject.str("win")
                        val off = el.asJsonObject.bool("off")
                        val isNow = m == month && win.isNotEmpty()
                        Column(
                            Modifier.width(58.dp).clip(RoundedCornerShape(9.dp))
                                .background(if (isNow) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                                .border(1.dp, if (isNow) FinColors.Gold else FinColors.Line, RoundedCornerShape(9.dp))
                                .clickable(enabled = win.isNotEmpty()) { openWin = win }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("${m}月", color = if (off) FinColors.Faint else if (isNow) FinColors.Gold else FinColors.Text,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(t, color = if (off) FinColors.Faint else FinColors.Muted, fontSize = 9.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 12.sp)
                        }
                    }
                }
            }
        }
        // 确定性事件
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("确定性事件日历 · 日期推算", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                recurring.forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.width(76.dp)) {
                            Text(e.whenText, color = FinColors.Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(e.market, color = FinColors.Faint, fontSize = 9.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(e.name, color = FinColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text(e.desc, color = FinColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("按历法规律推算，具体时间以交易所/官方公告为准；不含临时事件。", color = FinColors.Faint, fontSize = 10.sp)
            }
        }
        // 季节窗口卡
        item { SectionTitle("季节窗口详解（7）", FinColors.Gold) }
        items(windows.toList()) { el ->
            val w = el.asJsonObject
            val id = w.str("id")
            val expanded = openWin == id
            CollapsibleCard(
                title = {
                    Text(w.str("no"), color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Column(Modifier.weight(1f)) {
                        Text(w.str("title"), color = FinColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(w.str("range"), color = FinColors.Faint, fontSize = 10.sp)
                    }
                },
                initiallyOpen = expanded,
                accent = FinColors.Gold
            ) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    w.pairs("pills").forEach { (text, color) ->
                        val c = pillColor(color)
                        Text(text, color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                LabelValue("资金传导链", w.strList("flow").joinToString(" → "))
                val nodes = w.strList("nodes")
                if (nodes.isNotEmpty()) {
                    Text("关键节点", color = FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    nodes.forEach { Text("• $it", color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(start = 6.dp, top = 3.dp)) }
                }
                Spacer(Modifier.height(4.dp))
                LabelValue("资金动作", w.str("funds"))
                LabelValue("市场表现", w.str("market"))
                Spacer(Modifier.height(8.dp))
                Tag(if (w.str("src") == "归纳") "归纳内容" else "原文整理", FinColors.Faint)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun pillColor(c: String): Color = when (c) {
    "gold" -> FinColors.Gold
    "red" -> FinColors.Up
    "green" -> FinColors.Down
    else -> FinColors.Muted
}
