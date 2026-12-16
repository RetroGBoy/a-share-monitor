package com.workbuddy.ashare.monitor.feature.scenario

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.domain.calc.ScenarioEval
import java.util.Calendar

/** 情境预警：12 个情境（6 季节 + 6 启动/转折），数据指纹驱动实时匹配。 */
@Composable
fun ScenarioScreen(vm: ScenarioViewModel) {
    val st by vm.state
    val metrics = StaticRepo.arr("metricDefs")
    var expandedForm by remember { mutableStateOf(false) }
    val month = remember { Calendar.getInstance().get(Calendar.MONTH) + 1 }
    val triggers = st.results.filter { it.status == "trigger" }
    val top = triggers.maxByOrNull { levelRank(it.level) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("情境预警 · ${month}月", FinColors.Purple)
                Spacer(Modifier.height(8.dp))
                if (top != null) {
                    val opp = top.type == "opp"
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background((if (opp) FinColors.Down else FinColors.Up).copy(alpha = 0.14f))
                        .border(1.dp, if (opp) FinColors.Down else FinColors.Up, RoundedCornerShape(10.dp)).padding(12.dp)) {
                        Text("${if (opp) "机会提示" else "风险预警"}（${lvLabel(top.level)}级）：${top.name}",
                            color = if (opp) FinColors.Down else FinColors.Up, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(4.dp))
                        Text(top.signal, color = FinColors.Text, fontSize = 12.sp, lineHeight = 17.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatPill("触发情境", "${triggers.size}", FinColors.Gold, Modifier.weight(1f))
                    StatPill("机会信号", "${triggers.count { it.type == "opp" }}", FinColors.Down, Modifier.weight(1f))
                    StatPill("风险预警", "${triggers.count { it.type == "risk" }}", FinColors.Up, Modifier.weight(1f))
                    StatPill("情境总数", "${st.results.size}", FinColors.Blue, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("判定：季节情境按月自动触发；启动/转折情境需填入数据指纹（覆盖≥60%且命中≥75%触发）。提示为概率研判，不构成投资建议。",
                    color = FinColors.Faint, fontSize = 10.5.sp, lineHeight = 15.sp)
            }
        }
        // 数据指纹表单
        item {
            CollapsibleCard(
                title = {
                    Text("数据指纹输入", color = FinColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Tag(if (st.metrics.isEmpty()) "未填" else "${st.metrics.size} 项已填", if (st.metrics.isEmpty()) FinColors.Faint else FinColors.Gold)
                },
                accent = FinColors.Purple,
                initiallyOpen = expandedForm
            ) {
                Spacer(Modifier.height(8.dp))
                metrics.forEach { el -> MetricField(el.asJsonObject, st.metrics, vm) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("保存并重算", { vm.save() }, modifier = Modifier.weight(1f))
                    GhostButton("清除数据", { vm.clear() }, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        // 筛选
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "全部", "season" to "季节", "pattern" to "启动/转折", "trigger" to "已触发").forEach { (k, label) ->
                    val active = k == st.filter
                    Text(label, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                            .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(8.dp))
                            .clickable { vm.setFilter(k) }.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        val list = st.results.filter {
            when (st.filter) {
                "season" -> it.cat == "season"
                "pattern" -> it.cat == "pattern"
                "trigger" -> it.status == "trigger"
                else -> true
            }
        }.sortedByDescending { (if (it.status == "trigger") 100 else if (it.status == "watch") 50 else 0) + levelRank(it.level) }
        items(list) { ScenarioCard(it) }
    }
}

@Composable
private fun MetricField(d: JsonObjectAlias, metrics: Map<String, Any>, vm: ScenarioViewModel) {
    val k = d.str("k")
    val label = d.str("label")
    val u = d.str("u")
    val type = d.str("type")
    when (type) {
        "select" -> {
            Text("$label${if (u.isNotEmpty()) " ($u)" else ""}", color = FinColors.Muted, fontSize = 11.sp)
            val opts = d.arrOf("opts").mapNotNull { runCatching { val a = it.asJsonArray; a[0].asString to a[1].asString }.getOrNull() }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                opts.forEach { (valKey, optLabel) ->
                    val active = metrics[k]?.toString() == valKey
                    Text(optLabel, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .background(if (active) FinColors.Gold.copy(alpha = 0.14f) else FinColors.Surface2)
                            .clickable { vm.setMetric(k, if (active) null else valKey) }.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        "bool" -> {
            Text(label, color = FinColors.Muted, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("是" to true, "否" to false).forEach { (l, bv) ->
                    val active = metrics[k] == bv || (bv && metrics[k] == 1)
                    Text(l, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 11.sp,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp))
                            .background(if (active) FinColors.Gold.copy(alpha = 0.14f) else FinColors.Surface2)
                            .clickable { vm.setMetric(k, if (active) null else bv) }.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        else -> {
            var text by remember(k) { mutableStateOf(metrics[k]?.toString() ?: "") }
            OutlinedTextField(
                value = text, onValueChange = { text = it; vm.setMetric(k, it.toDoubleOrNull()) },
                label = { Text("$label${if (u.isNotEmpty()) " ($u)" else ""}", fontSize = 11.sp) },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
                colors = TextFieldDefaults.colors(focusedContainerColor = FinColors.Surface2, unfocusedContainerColor = FinColors.Surface2,
                    focusedTextColor = FinColors.Text, unfocusedTextColor = FinColors.Text,
                    focusedLabelColor = FinColors.Gold, unfocusedLabelColor = FinColors.Muted,
                    focusedIndicatorColor = FinColors.Gold, unfocusedIndicatorColor = FinColors.Line)
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ScenarioCard(e: ScenarioEval) {
    var open by remember { mutableStateOf(false) }
    val opp = e.type == "opp"
    val base = when (e.type) { "opp" -> FinColors.Down; "risk" -> FinColors.Up; else -> FinColors.Gold }
    val stColor = when (e.status) { "trigger" -> base; "watch" -> FinColors.Gold; else -> FinColors.Faint }
    val stLabel = when (e.status) { "trigger" -> "已触发"; "watch" -> "接近"; else -> "未触发" }
    CollapsibleCard(
        title = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(if (opp) "↑" else if (e.type == "risk") "!" else "·", color = base, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f)) {
                    Text(e.name, color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("${lvLabel(e.level)}级 · ${typeLabel(e.type)} · $stLabel", color = stColor, fontSize = 10.sp)
                }
                Text("${e.pct}%", color = stColor, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        },
        accent = base,
        initiallyOpen = open
    ) {
        Spacer(Modifier.height(6.dp))
        if (e.months.isNotEmpty()) {
            LabelValue("适用月份", e.months.joinToString("、") { "${it}月" } +
                (e.statWr?.let { " · 历史胜率 ${it.toInt()}% · 均值 ${e.statAvg ?: 0.0}%" } ?: ""))
        }
        if (e.condDetail.isNotEmpty()) {
            Text("匹配条件", color = FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                e.condDetail.forEach { d ->
                    val c = when (d.hit) { true -> FinColors.Down; false -> FinColors.Up; else -> FinColors.Faint }
                    val prefix = when (d.hit) { true -> "✓ "; false -> "✗ "; else -> "" }
                    Text("$prefix${d.label}", color = c, fontSize = 10.sp,
                        modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(c.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 3.dp))
                }
            }
            Text("数据覆盖 ${(e.coverage * 100).toInt()}%，命中率 ${e.pct}%", color = FinColors.Faint, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(4.dp))
        LabelValue("前瞻提示", e.signal, valueColor = base)
        LabelValue("历史依据", e.basis)
        LabelValue("失效条件", e.invalid, valueColor = FinColors.Up)
        LabelValue("应对建议", e.action)
        Spacer(Modifier.height(8.dp))
    }
}

private typealias JsonObjectAlias = com.google.gson.JsonObject

private fun lvLabel(l: String) = when (l) { "h" -> "高"; "m" -> "中"; else -> "低" }
private fun typeLabel(t: String) = when (t) { "opp" -> "机会"; "risk" -> "风险"; else -> "中性" }
private fun levelRank(l: String) = when (l) { "h" -> 3; "m" -> 2; else -> 1 }
