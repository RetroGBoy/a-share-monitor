package com.workbuddy.ashare.monitor.feature.map

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.google.gson.JsonObject

/** 全景监测：7 大类 55 个监测因子，按核心/辅助/观察分级。 */
@Composable
fun MapScreen() {
    val cats = remember { StaticRepo.arr("factorMap") }
    val total = remember { cats.sumOf { it.asJsonObject.arrOf("items").size() } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("全景监测因子图谱", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                Text("覆盖 ${cats.size()} 大类、${total} 个影响市场情绪与行情波动的因子。点击分类展开。",
                    color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        items(cats.toList()) { el -> FactorCategory(el.asJsonObject) }
    }
}

@Composable
private fun FactorCategory(c: JsonObject) {
    val accent = parseColor(c.str("color"), FinColors.Blue)
    val items = c.arrOf("items")
    CollapsibleCard(
        title = {
            Box(Modifier.size(30.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(c.str("icon"), color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(c.str("name"), color = FinColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text("${items.size()} 个监测因子", color = FinColors.Faint, fontSize = 10.sp)
            }
        },
        accent = accent
    ) {
        Spacer(Modifier.height(6.dp))
        items.forEach { it ->
            val o = it.asJsonObject
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Text(o.str("n"), color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Tag(o.str("f"), if (o.str("f") == "每日" || o.str("f") == "实时") FinColors.Up else FinColors.Faint)
                    }
                    Text(o.str("d"), color = FinColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                }
                LevelBadge(impactLabel(o.str("i")), impactColor(o.str("i")))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun impactLabel(i: String) = when (i) { "core" -> "核心"; "help" -> "辅助"; else -> "观察" }
private fun impactColor(i: String) = when (i) { "core" -> FinColors.Gold; "help" -> FinColors.Blue; else -> FinColors.Faint }

fun parseColor(hex: String, default: Color): Color = try {
    if (hex.startsWith("#") && hex.length >= 7) Color(android.graphics.Color.parseColor(hex.take(7))) else default
} catch (_: Exception) { default }
