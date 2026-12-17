package com.workbuddy.ashare.monitor.feature.policy

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*

/** 政策归因：标准六步法 + 政策类型传导路径 + 结构化分析骨架。 */
@Composable
fun PolicyScreen(vm: PolicyViewModel) {
    val st by vm.state
    val p = remember(st.chosenKey) { vm.currentType() }
    val policy = st.policyInput.ifEmpty { p.str("name") }
    val stock = st.stockInput.ifEmpty { "目标个股" }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("政策/调控对个股影响归因", FinColors.Purple)
                Spacer(Modifier.height(8.dp))
                Text("基于信源核实、海内外识别与业务/行业/供应链/基本面/未来预期五维打分，输出确定方向（正面/负面/分化）与操作倾向，作为提高决策胜率的参考。",
                    color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        // 六步法
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("分析六步法", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                vm.steps.forEachIndexed { i, s ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(FinColors.Gold.copy(alpha = 0.16f)), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Text("${i + 1}", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(s.asJsonObject.str("h"), color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(s.asJsonObject.str("d"), color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        // 政策类型
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("选择政策类型（${vm.types.size()}）", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.types.forEach {
                        val t = it.asJsonObject; val active = t.str("key") == st.chosenKey
                        Text(t.str("name"), color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp))
                                .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                                .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(7.dp))
                                .clickable { vm.choose(t.str("key")) }.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("默认传导路径", color = FinColors.Faint, fontSize = 10.5.sp)
                Spacer(Modifier.height(6.dp))
                FlowChain(p.strList("path"), color = FinColors.Blue)
                Spacer(Modifier.height(6.dp))
                Text(p.str("note"), color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
            }
        }
        // 输入
        item {
            SectionCard(accent = FinColors.Gold) {
                val tfColors = TextFieldDefaults.colors(
                    focusedContainerColor = FinColors.Surface2, unfocusedContainerColor = FinColors.Surface2,
                    focusedTextColor = FinColors.Text, unfocusedTextColor = FinColors.Text,
                    focusedLabelColor = FinColors.Gold, unfocusedLabelColor = FinColors.Muted,
                    focusedIndicatorColor = FinColors.Gold, unfocusedIndicatorColor = FinColors.Line)
                OutlinedTextField(value = st.policyInput, onValueChange = vm::setPolicy,
                    label = { Text("政策名称（留空用选中类型）", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = st.stockInput, onValueChange = vm::setStock,
                    label = { Text("目标个股（留空用「目标个股」）", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("生成结构化分析", { vm.generate() }, modifier = Modifier.fillMaxWidth())
            }
        }
        // 分析结果（确定性方向研判）
        if (st.generated) {
            item {
                SectionCard(accent = if (st.verdict?.direction?.name == "负面") FinColors.Down else FinColors.Up) {
                    Text("$stock · $policy 影响研判", color = FinColors.Text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    st.verdict?.let { v ->
                        Tag("方向：${v.direction.name}", when (v.direction.name) {
                            "正面" -> FinColors.Up; "负面" -> FinColors.Down; else -> FinColors.Gold
                        })
                        Spacer(Modifier.height(6.dp))
                        AnalysisBlock("确定结论", v.headline)
                        AnalysisBlock("传导路径", p.strList("path").joinToString(" → ") + "\n" + p.str("note"))
                        AnalysisBlock("海内外 / 信源", "区域：${v.region} · 信源核实：${v.grade.label}")
                        Spacer(Modifier.height(6.dp))
                        Text("五维影响研判", color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        v.dimensions.forEach { d ->
                            AnalysisBlock("${d.name} · ${d.direction.name}", d.reason)
                        }
                        Spacer(Modifier.height(6.dp))
                        AnalysisBlock("主导驱动", v.dominate)
                        AnalysisBlock("操作倾向", v.action)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisBlock(k: String, v: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(k, color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text(v, color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}
