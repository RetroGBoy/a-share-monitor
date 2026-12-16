package com.workbuddy.ashare.monitor.feature.stock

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
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.feature.map.parseColor

/** 个股诊断：8 维度全量体检清单。 */
@Composable
fun StockScreen() {
    val cats = remember { StaticRepo.arr("stockDiagnosis") }
    val total = remember { cats.sumOf { it.asJsonObject.arrOf("items").size() } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("个股全景体检", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("任意个股都从 ${cats.size()} 个维度、${total} 个检查点系统扫描。核心项为必查，辅助/观察项按个股特征取舍。",
                    color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        items(cats.toList()) { el -> DiagnosisCategory(el.asJsonObject) }
    }
}

@Composable
private fun DiagnosisCategory(c: JsonObject) {
    val accent = parseColor(c.str("color"), FinColors.Gold)
    val items = c.arrOf("items")
    CollapsibleCard(
        title = {
            Box(Modifier.size(30.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Text(c.str("icon"), color = accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(c.str("name"), color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("${items.size()} 个检查点", color = FinColors.Faint, fontSize = 10.sp)
            }
        },
        accent = accent
    ) {
        Spacer(Modifier.height(6.dp))
        items.forEach { it ->
            val o = it.asJsonObject
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(o.str("n"), color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(o.str("d"), color = FinColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                }
                LevelBadge(when (o.str("i")) { "core" -> "核心"; "help" -> "辅助"; else -> "观察" },
                    when (o.str("i")) { "core" -> FinColors.Gold; "help" -> FinColors.Blue; else -> FinColors.Faint })
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
