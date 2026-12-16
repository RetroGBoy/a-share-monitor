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
                Text("按标准六步法推演：定性 → 传导 → 方向 → 程度时效 → 预期差 → 验证失效。结构化骨架需联网补全实时数据。",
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
        // 分析结果
        if (st.generated) {
            item {
                SectionCard(accent = FinColors.Down) {
                    Text("$stock · $policy 影响分析", color = FinColors.Text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(4.dp))
                    Text("结构化分析骨架 · 按六步法生成 · 需联网补全实时数据", color = FinColors.Faint, fontSize = 10.5.sp)
                    Spacer(Modifier.height(12.dp))
                    AnalysisBlock("① 政策定性（待核查）", "发布主体 / 文件层级 / 力度与覆盖 / 落地时间 / 是否超预期 —— 待联网确认")
                    AnalysisBlock("② 传导路径", p.strList("path").joinToString(" → ") + "\n" + p.str("note"))
                    AnalysisBlock("③ 方向判断", "利好环节：待填 · 利空环节：待填 · 中性/分化：待填（注意同政策对不同环节方向可能相反）")
                    AnalysisBlock("④ 程度与时效", "短期情绪冲击强/中/弱；中长期是否改变盈利预测；影响量级边际扰动/显著改变 —— 待判断")
                    AnalysisBlock("⑤ 预期差", "市场是否已提前反应？超预期→超额收益；符合预期→利好兑现；低于预期→反向杀跌 —— 待核查")
                    AnalysisBlock("⑥ 验证与失效", "验证指标：价格/订单/销量/月度数据；失效条件：出现____则判断被证伪 —— 待列")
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
