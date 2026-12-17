package com.workbuddy.ashare.monitor.feature.engine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import com.workbuddy.ashare.monitor.domain.analysis.corePositionNames
import com.workbuddy.ashare.monitor.domain.analysis.cycleTypeNames
import com.workbuddy.ashare.monitor.domain.analysis.RegimeBias
import com.workbuddy.ashare.monitor.domain.usecase.RegimeVerdictWithInput
import com.workbuddy.ashare.monitor.feature.map.parseColor

/** 分析引擎：数据处理口径、银行指标、信贷传导、四周期/康波、板块打分框选、产业链。 */
@Composable
fun EngineScreen(vm: EngineViewModel) {
    val processMetrics = remember { StaticRepo.arr("processMetrics") }
    val bankMetrics = remember { StaticRepo.arr("bankMetrics") }
    val bankChains = remember { StaticRepo.arr("bankChains") }
    val cycles = remember { StaticRepo.arr("cycles") }
    val waves = remember { StaticRepo.arr("waves") }
    val presets = remember { StaticRepo.arr("sectorPresets") }
    val sectorFactors = remember { StaticRepo.arr("sectorFactors") }
    val industries = remember { StaticRepo.arr("industries") }
    val ranks by vm.ranks
    val cycleBoards by vm.cycleBoards
    val coreStocks by vm.coreStocks
    val chainResults by vm.chainResults
    val regime by vm.regime
    val regimeLoading by vm.regimeLoading
    val regimeError by vm.regimeError

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 周期尾数 × 规律综合评分（真实数据 → 确定方向）
        item { RegimeCard(regime, regimeLoading, regimeError) { vm.loadRegime() } }
        item { SectionCard(accent = FinColors.Blue) { SectionTitle("分析引擎 · 数据处理", FinColors.Blue); Spacer(Modifier.height(8.dp));
            Text("统一口径处理原始数据，避免口径敏感导致的结论反转。", color = FinColors.Muted, fontSize = 12.sp) } }
        // 处理口径 + 银行指标
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("数据处理口径", FinColors.Blue); Spacer(Modifier.height(8.dp))
                processMetrics.forEach { val m = it.asJsonObject; LabelValue(m.str("n"), m.str("s")); Spacer(Modifier.height(2.dp)) }
                Spacer(Modifier.height(10.dp))
                SectionTitle("银行与信用指标", FinColors.Gold); Spacer(Modifier.height(8.dp))
                bankMetrics.forEach {
                    val m = it.asJsonObject
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(m.str("n"), color = FinColors.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("${m.str("v")} ${m.str("chg")}", color = when (m.str("lv")) { "pos" -> FinColors.Down; "neg" -> FinColors.Up; else -> FinColors.Gold },
                            fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(m.str("sig"), color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
        // 信贷传导链
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("信用周期传导链", FinColors.Gold); Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    bankChains.forEach {
                        val b = it.asJsonObject; val active = b.str("k") == vm.bankChainKey.value
                        Text(b.str("name"), color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp))
                                .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                                .clickable { vm.setBankChain(b.str("k")) }.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                val cur = bankChains.firstOrNull { it.asJsonObject.str("k") == vm.bankChainKey.value }?.asJsonObject ?: bankChains[0].asJsonObject
                FlowChain(cur.strList("chain"), highlightIndex = cur.intOf("act"), color = FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text(cur.str("detail"), color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        // 四周期
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("经济周期定位", FinColors.Purple); Spacer(Modifier.height(8.dp))
                cycles.forEach {
                    val c = it.asJsonObject
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.width(100.dp)) {
                            Text(c.str("name"), color = phaseColor(c.str("pc")), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(c.str("yrs"), color = FinColors.Faint, fontSize = 9.5.sp)
                        }
                        Column(Modifier.weight(1f)) {
                            Tag(c.str("phase"), phaseColor(c.str("pc")))
                            Spacer(Modifier.height(4.dp))
                            Text(c.str("d"), color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }
        }
        // 康波长波
        item {
            SectionCard(accent = FinColors.Orange) {
                SectionTitle("康波周期 · 技术革命长波", FinColors.Orange); Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    waves.forEachIndexed { i, w ->
                        Box(Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(4.dp))
                            .background(parseColor(w.asJsonObject.str("col"), FinColors.Surface3).copy(alpha = if (i == 5) 1f else 0.8f)),
                            contentAlignment = Alignment.Center) {
                            Text(w.asJsonObject.str("n").replace("波", ""), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                waves.forEach {
                    val w = it.asJsonObject; val c = parseColor(w.str("col"), FinColors.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.width(72.dp)) { Text(w.str("n"), color = c, fontSize = 10.5.sp, fontWeight = FontWeight.Bold); Text(w.str("yr"), color = FinColors.Faint, fontSize = 9.sp) }
                        Column(Modifier.weight(1f)) { Text(w.str("tech"), color = FinColors.Text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Text("主导：${w.str("lead")}", color = FinColors.Muted, fontSize = 9.5.sp) }
                    }
                    Spacer(Modifier.height(3.dp))
                }
                Spacer(Modifier.height(6.dp))
                Text("长波视角：当前处于第五波（信息技术）尾声与第六波（AI/新能源）孕育的交替期，这解释了「每年领涨板块在轮动」的本质——长波产业主线的代际更替。",
                    color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        // 周期 × 产业板块 × 核心标的
        item {
            SectionCard(accent = FinColors.Down) {
                SectionTitle("周期 · 产业板块 · 核心标的", FinColors.Down)
                Spacer(Modifier.height(6.dp))
                Text("信用/经济/康波周期各自对应的受益产业板块，及处于关键核心位置/核心利润池的 A 股标的（静态样本，非推荐，需核查最新披露）。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(9.dp))
                // 周期类型筛选
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cycleTypeNames().forEach { t ->
                        EngineChip(t, vm.cycleType.value == t) { vm.setCycleType(t) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                // 产业板块（按周期分组展示）
                cycleBoards.groupBy { it.cycleType }.forEach { (type, list) ->
                    Text(type, color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    list.forEach { b ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Tag(b.sector, FinColors.Blue)
                                Text("· ${b.phase}", color = FinColors.Muted, fontSize = 10.5.sp)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text("传导 ${b.logic}", color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
                            Text("核查 ${b.verify}", color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 14.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
        // 核心标的（关键核心位置 / 核心利润池）
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("核心标的 · 关键位置 / 核心利润池", FinColors.Gold)
                Spacer(Modifier.height(6.dp))
                Text("A 股真实代码，静态结构化示例，非实时推荐；需以交易所披露与最新财报核查。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    corePositionNames().forEach { p ->
                        EngineChip(p, vm.corePosition.value == p) { vm.setCorePosition(p) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = vm.coreKeyword.value, onValueChange = { vm.setCoreKeyword(it) },
                    label = { Text("过滤：代码 / 名称 / 产业链", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                coreStocks.forEach { s ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                        .background(FinColors.Surface2).padding(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("${s.name} ${s.code}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Tag(s.position, when (s.position) {
                                "核心利润池" -> FinColors.Gold; "卡脖子" -> FinColors.Up
                                "资源占位" -> FinColors.Blue; else -> FinColors.Purple
                            })
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("${s.chain} · ${s.logic}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Text("核查 ${s.verify}", color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 14.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                }
                if (coreStocks.isEmpty()) EmptyHint("无匹配标的，试试其他位置或关键词")
            }
        }
        // 板块打分
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("板块五维打分与框选", FinColors.Gold); Spacer(Modifier.height(8.dp))
                // 预设
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p ->
                        Text(p.asJsonObject.str("n"), color = FinColors.Muted, fontSize = 11.sp,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(FinColors.Surface2).clickable {
                                vm.applyPreset(p.asJsonObject.objOf("w")?.entrySet()?.associate { it.key to it.value.asInt } ?: emptyMap())
                            }.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                // 权重滑块
                sectorFactors.forEach { f ->
                    val k = f.asJsonObject.str("k")
                    var w by remember { mutableFloatStateOf((vm.weights[k] ?: 0).toFloat()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(f.asJsonObject.str("name"), color = FinColors.Muted, fontSize = 11.sp, modifier = Modifier.width(74.dp))
                        Slider(value = w, onValueChange = { w = it; vm.setWeight(k, it.toInt()) }, valueRange = 0f..50f,
                            colors = SliderDefaults.colors(thumbColor = FinColors.Gold, activeTrackColor = FinColors.Gold),
                            modifier = Modifier.weight(1f))
                        Text("${w.toInt()}%", color = FinColors.Gold, fontSize = 11.sp, modifier = Modifier.width(38.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("框选 Top5", { vm.pickTop5() }, modifier = Modifier.weight(1f))
                    GhostButton("清空框选", { vm.clearPick() }, modifier = Modifier.weight(1f))
                }
            }
        }
        item { SectionTitle("板块排序（${ranks.size}）", FinColors.Gold) }
        items(ranks) { s ->
            val picked = s.name in vm.picked
            val sc = if (s.total >= 15) FinColors.Down else if (s.total >= 11) FinColors.Gold else FinColors.Faint
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(if (picked) FinColors.Gold.copy(alpha = 0.1f) else FinColors.Surface)
                .border(1.dp, if (picked) FinColors.Gold else FinColors.Line, RoundedCornerShape(10.dp))
                .clickable { vm.togglePick(s.name) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${ranks.indexOf(s) + 1}", color = FinColors.Faint, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.name + if (picked) " ✓已框选" else "", color = FinColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text(s.brief, color = FinColors.Faint, fontSize = 10.sp)
                }
                Text(s.factors.entries.joinToString(" · ") { "${it.key}${it.value}" }, color = FinColors.Faint, fontSize = 9.sp, modifier = Modifier.width(120.dp))
                Text(String.format("%.1f", s.total), color = sc, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        // 产业链关键环节（从持仓体检迁移至此）
        item {
            SectionCard(accent = FinColors.Down) {
                SectionTitle("产业链关键环节", FinColors.Down)
                Spacer(Modifier.height(6.dp))
                Text("按关键环节视角（卡脖子/利润池/资源占位/国产替代/景气传导）筛选。静态样本，需以一手信息核查。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(9.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("全部", "卡脖子", "利润池", "资源占位", "国产替代", "景气传导").forEach { l ->
                        EngineChip(l, vm.chainLens.value == l) { vm.setChainLens(l) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = vm.chainKeyword.value, onValueChange = { vm.setChainKeyword(it) },
                    label = { Text("过滤：产业链 / 环节名", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                chainResults.take(14).forEach { link ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${link.chain}·${link.link}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Tag(link.lens, when (link.lens) {
                                "卡脖子" -> FinColors.Up; "利润池" -> FinColors.Gold
                                "资源占位" -> FinColors.Blue; else -> FinColors.Purple
                            })
                        }
                        Text(link.whyKey, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Text("核查 ${link.verify}", color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 14.sp)
                    }
                }
                if (chainResults.isEmpty()) EmptyHint("无匹配环节，试试其他视角或关键词")
            }
        }
        // 产业链传导结构
        item { SectionTitle("产业链传导结构", FinColors.Gold) }
        items(industries.toList()) { ind -> IndustryCard(ind.asJsonObject) }
    }
}

/** 分析引擎内部的小筛选芯片。 */
@Composable
private fun EngineChip(label: String, active: Boolean, onClick: () -> Unit) {
    Text(label, color = if (active) FinColors.Gold else FinColors.Muted,
        fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(7.dp))
            .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
            .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick).padding(horizontal = 9.dp, vertical = 6.dp))
}

@Composable
private fun IndustryCard(ind: com.google.gson.JsonObject) {
    SectionCard(accent = FinColors.Gold) {
        Text(ind.str("n"), color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(ind.str("desc"), color = FinColors.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChainCol("↑ 上游（先动）", ind.strList("up"), FinColors.Up, Modifier.weight(1f))
            ChainCol("⇄ 中游（扩散）", ind.strList("mid"), FinColors.Gold, Modifier.weight(1f))
            ChainCol("↓ 下游（兑现）", ind.strList("dn"), FinColors.Down, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ChainCol(title: String, items: List<String>, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(8.dp)).background(FinColors.Surface2).padding(8.dp)) {
        Text(title, color = color, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        items.forEach { Text("· $it", color = FinColors.Text, fontSize = 10.sp, lineHeight = 15.sp) }
    }
}

private fun phaseColor(p: String) = when (p) { "spring" -> FinColors.Down; "summer" -> FinColors.Up; "autumn" -> FinColors.Gold; else -> FinColors.Blue }

/** 周期尾数 × 规律综合评分卡：位置分位/节点/月度/相位四因子 → 确定方向。 */
@Composable
private fun RegimeCard(
    data: RegimeVerdictWithInput?,
    loading: Boolean,
    error: String,
    onLoad: () -> Unit
) {
    SectionCard(accent = FinColors.Gold) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("周期尾数 · 规律综合评分", FinColors.Gold)
            GhostButton(if (loading) "计算中…" else (if (data == null) "开始评估" else "刷新"), onLoad)
        }
        Text("位置分位40% + 节点25% + 月度20% + 周期相位15% · 真实数据 · 确定方向",
            color = FinColors.Faint, fontSize = 10.sp)
        if (error.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("评估失败：$error", color = FinColors.Up, fontSize = 11.sp)
        }
        if (data == null && !loading) {
            Spacer(Modifier.height(6.dp))
            Text("点击「开始评估」拉取上证真实日线算位置分位，并结合当前季节窗口的已有回测结论。",
                color = FinColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        data?.let { d ->
            val v = d.verdict
            Spacer(Modifier.height(10.dp))
            val (biasText, biasColor) = when (v.bias) {
                RegimeBias.积极 -> "积极" to FinColors.Down
                RegimeBias.谨慎 -> "谨慎" to FinColors.Up
                RegimeBias.中性偏谨慎 -> "中性偏谨慎" to FinColors.Gold
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${d.month}月 · ${d.wid}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f))
                Tag("综合 ${v.score}", biasColor)
                Spacer(Modifier.width(6.dp))
                Tag(biasText, biasColor)
            }
            Spacer(Modifier.height(6.dp))
            Text(v.suggestion, color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(8.dp))
            v.factors.sortedByDescending { it.weight }.forEach { f ->
                val fc = if (f.score > 0) FinColors.Down else if (f.score < 0) FinColors.Up else FinColors.Faint
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.name, color = FinColors.Text, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Tag("${f.weight}%", FinColors.Faint)
                    Spacer(Modifier.width(4.dp))
                    Tag("${if (f.score > 0) "+" else ""}${f.score}", fc)
                }
                Text(f.basis, color = FinColors.Muted, fontSize = 9.5.sp, lineHeight = 13.sp)
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(v.caveat, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        }
    }
}
