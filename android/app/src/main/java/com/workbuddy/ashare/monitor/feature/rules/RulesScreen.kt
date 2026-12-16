package com.workbuddy.ashare.monitor.feature.rules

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*

/** 规律库：8 条跨年/春季规律，按类别筛选。 */
@Composable
fun RulesScreen() {
    val rules = remember { StaticRepo.arr("rules") }
    val cats = remember { listOf("全部") + rules.map { it.asJsonObject.str("cat") }.distinct() }
    var filter by remember { mutableStateOf("全部") }
    val list = rules.filter { filter == "全部" || it.asJsonObject.str("cat") == filter }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("规律库", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("从口播稿抽取的「时间窗口 → 资金行为 → 市场表现 → 操作提示」规律，共 ${rules.size()} 条。每条附失效边界，避免刻舟求剑。",
                    color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                cats.forEach { c ->
                    val active = c == filter
                    Text(c, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                            .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(8.dp))
                            .clickable { filter = c }.padding(horizontal = 14.dp, vertical = 7.dp))
                }
            }
        }
        item { Text("共 ${list.size} 条 · 点击卡片展开", color = FinColors.Faint, fontSize = 11.sp) }
        items(list) { el -> RuleCard(el.asJsonObject) }
    }
}

@Composable
private fun RuleCard(r: JsonObjectAlias) {
    CollapsibleCard(
        title = {
            Text(r.str("id"), color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            Column(Modifier.weight(1f)) {
                Text(r.str("title"), color = FinColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("适用窗口：${r.str("period")}", color = FinColors.Faint, fontSize = 10.sp)
            }
            Tag(r.str("cat"), catColor(r.str("cat")))
        },
        accent = FinColors.Gold
    ) {
        Spacer(Modifier.height(8.dp))
        LabelValue("识别信号", r.str("sig"))
        LabelValue("底层逻辑", r.str("logic"))
        LabelValue("操作映射", r.str("act"), valueColor = FinColors.Up)
        LabelValue("失效边界", r.str("bound"), valueColor = FinColors.Muted)
        Spacer(Modifier.height(8.dp))
    }
}

private typealias JsonObjectAlias = com.google.gson.JsonObject

private fun catColor(c: String): Color = when (c) {
    "资金" -> FinColors.Blue
    "规则" -> FinColors.Purple
    "流动性" -> FinColors.Orange
    "估值" -> FinColors.Gold
    "政策" -> FinColors.Up
    else -> FinColors.Muted
}
