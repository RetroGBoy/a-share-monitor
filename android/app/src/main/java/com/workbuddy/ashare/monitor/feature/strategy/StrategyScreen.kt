package com.workbuddy.ashare.monitor.feature.strategy

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.core.model.AdaptProfile

@Composable
fun StrategyScreen(vm: StrategyViewModel) {
    val state by vm.ui.collectAsState()
    val result = state.result

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("实时策略 · 数据驱动推断")
                PrimaryButton(if (state.loading) "抓取中…" else "抓取实时数据",
                    onClick = { vm.refresh() }, enabled = !state.loading)
            }
        }

        state.message?.let { item { Tag(it, FinColors.Blue) } }

        // 状态横幅
        item {
            if (result == null) {
                SectionCard {
                    Text("点击「抓取实时数据」从交易所一手日线计算指标并推断策略。",
                        color = FinColors.Muted, fontSize = 13.sp)
                    if (state.cached != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("已有本地缓存：${state.cached?.asOf}", color = FinColors.Faint, fontSize = 11.sp)
                    }
                }
            } else {
                val posColor = runCatching { Color(android.graphics.Color.parseColor(result.pos.colorHex)) }
                    .getOrDefault(FinColors.Gold)
                SectionCard(accent = posColor) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(result.state, color = posColor, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Text("综合评分 ${result.score} · ${result.indicators.asOf}", color = FinColors.Muted, fontSize = 11.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(result.pos.range, color = posColor, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text("建议仓位", color = FinColors.Muted, fontSize = 10.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(result.pos.note, color = FinColors.Muted, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatPill("价 / MA20", "${result.indicators.price.toInt()}/${result.indicators.ma20.toInt()}",
                            FinColors.Text, Modifier.weight(1f))
                        StatPill("20日涨跌", "${result.indicators.r20}%",
                            if (result.indicators.r20 >= 0) FinColors.Up else FinColors.Down, Modifier.weight(1f))
                        StatPill("量比", "${result.indicators.volRatio}",
                            FinColors.Blue, Modifier.weight(1f))
                    }
                }
            }
        }

        // 五维信号
        if (result != null) {
            item {
                SectionCard(accent = FinColors.Blue) {
                    SectionTitle("五维信号", FinColors.Blue)
                    Spacer(Modifier.height(8.dp))
                    result.signals.forEach { s ->
                        val c = when { s.direction > 0 -> FinColors.Up; s.direction < 0 -> FinColors.Down; else -> FinColors.Muted }
                        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(s.name, color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(s.value, color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(s.note, color = FinColors.Muted, fontSize = 11.sp)
                        }
                    }
                }
            }

            // 量能与资金结构
            state.volumeFund?.let { vf ->
                item {
                    SectionCard(accent = FinColors.Blue) {
                        SectionTitle("量能与资金结构", FinColors.Blue)
                        Spacer(Modifier.height(8.dp))
                        // 量能比概览
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("量能比(量/波)", "${vf.volume.vvRatio}", FinColors.Gold, Modifier.weight(1f))
                            StatPill("量价状态", vf.volume.label,
                                if (vf.volume.state.contains("健康") || vf.volume.state.contains("蓄势")) FinColors.Up else FinColors.Muted,
                                Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(vf.volume.note, color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 17.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("应对：${vf.volume.strategy}", color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                        Spacer(Modifier.height(10.dp))
                        // 增量 / 缩量结论
                        SectionTitle("资金增量 / 缩量", FinColors.Gold)
                        Spacer(Modifier.height(5.dp))
                        Text(vf.increment, color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 17.sp)
                        Spacer(Modifier.height(10.dp))
                        // 资金来源来龙去脉
                        SectionTitle("资金来源 · 来龙去脉", FinColors.Purple)
                        Spacer(Modifier.height(5.dp))
                        vf.sources.forEach { s ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.name, color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Tag(s.side, when (s.side) { "增量" -> FinColors.Up; "缩量" -> FinColors.Down; else -> FinColors.Gold })
                                }
                                Spacer(Modifier.height(3.dp))
                                Text("脉络 ${s.trace}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                                Text("核查 ${s.verify}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(vf.basis, color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }
            }

            item {
                SectionCard(accent = FinColors.Gold) {
                    SectionTitle("操作要点")
                    Spacer(Modifier.height(6.dp))
                    result.actions.forEach { Text("• $it", color = FinColors.Text, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }

            item {
                SectionCard(accent = FinColors.Orange) {
                    SectionTitle("升级 / 降级触发", FinColors.Orange)
                    Spacer(Modifier.height(6.dp))
                    result.triggers.forEach { Text("• $it", color = FinColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 3.dp)) }
                }
            }
        }

        // 参与者适配
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("策略适配 · 把「人」纳入决策", FinColors.Purple)
                Spacer(Modifier.height(10.dp))
                ChipRow("参与者", listOf("retail" to "散户", "hotmoney" to "游资", "fund" to "公募",
                    "private" to "私募", "industrial" to "产业", "foreign" to "外资", "insurance" to "保险"),
                    state.profile.participant) { key -> vm.updateProfile { it.copy(participant = key) } }
                ChipRow("风险偏好", listOf("conservative" to "保守", "moderate" to "稳健", "aggressive" to "激进"),
                    state.profile.risk) { key -> vm.updateProfile { it.copy(risk = key) } }
                ChipRow("操作手法", listOf("trend" to "趋势", "swing" to "波段", "dip" to "低吸",
                    "board" to "打板", "dca" to "定投", "arbitrage" to "套利"),
                    state.profile.style) { key -> vm.updateProfile { it.copy(style = key) } }

                state.adapted?.let { ad ->
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Tag("适配仓位 ${ad.position}", FinColors.Gold)
                        Tag("手法${ad.fitLabel}", FinColors.Blue)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("${ad.participantName} · ${ad.riskName} · ${ad.styleName}",
                        color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    ad.actions.forEach { Text("• $it", color = FinColors.Muted, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    if (ad.ruleChecks.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("硬性规则（${ad.ruleChecks.size}）", color = FinColors.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        ad.ruleChecks.forEach { (name, note) -> Text("· $name：$note", color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                    if (ad.biases.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("心理风险与对策", color = FinColors.Purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        ad.biases.forEach { (name, risk, counter) ->
                            Text("· $name：$risk", color = FinColors.Faint, fontSize = 10.sp)
                            Text("  对策：$counter", color = FinColors.Down, fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        item {
            Text("论断基于实时数据推断，仅供学习参考，不构成投资建议。",
                color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/** 选择芯片行（带回调值）。 */
@Composable
private fun ChipRow(label: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit) {
    Spacer(Modifier.height(4.dp))
    Text(label, color = FinColors.Faint, fontSize = 11.sp)
    Spacer(Modifier.height(6.dp))
    Column {
        options.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (key, text) ->
                    val active = key == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) FinColors.Gold else FinColors.Surface2)
                            .clickable { onPick(key) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text, color = if (active) Color(0xFF1A1206) else FinColors.Muted,
                            fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
