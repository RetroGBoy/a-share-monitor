package com.workbuddy.ashare.monitor.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*

/** 回溯校验：月度胜率、分时段稳定性、策略回溯、规则评级、关联与方法论局限。 */
@Composable
fun ReviewScreen() {
    val bt = remember { StaticRepo.obj("backtest") }
    val monthStats = remember { bt.objOf("monthStats") }
    val strategies = remember { bt.arrOf("strategies") }
    val rules = remember { StaticRepo.arr("reviewRules") }
    val caveats = remember { StaticRepo.arr("reviewCaveats") }
    val periods = remember { bt.strList("periods") }
    val stability = remember { bt.objOf("stability") }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("历史回溯与互证校验", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text(bt.str("asOf"), color = FinColors.Faint, fontSize = 10.5.sp)
                Spacer(Modifier.height(6.dp))
                Text("以专业投资家视角审视口播稿规律的客观性、可复用性与关联；红涨绿跌口径。", color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        // 月度胜率
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("月度胜率（36 年样本）", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                for (m in 1..12) {
                    val s = monthStats?.getAsJsonObject(m.toString())
                    val wr = s?.num("wr") ?: 0.0
                    val avg = s?.num("avg") ?: 0.0
                    val med = s?.num("med") ?: 0.0
                    val c = if (wr >= 60) FinColors.Down else if (wr >= 48) FinColors.Gold else FinColors.Up
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${m}月", color = FinColors.Text, fontSize = 11.sp, modifier = Modifier.width(34.dp))
                        Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(FinColors.Surface2)) {
                            Box(Modifier.fillMaxWidth(fraction = (wr / 100.0).coerceIn(0.0, 1.0).toFloat()).height(8.dp).clip(RoundedCornerShape(4.dp)).background(c))
                        }
                        Text("${wr.toInt()}%", color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(42.dp))
                        Text("均${sign(avg)}${avg}%", color = if (avg >= 0) FinColors.Down else FinColors.Up, fontSize = 10.sp, modifier = Modifier.width(58.dp))
                        Text("中${sign(med)}${med}%", color = if (med >= 0) FinColors.Down else FinColors.Up, fontSize = 10.sp, modifier = Modifier.width(58.dp))
                    }
                }
            }
        }
        // 分时段稳定性
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("分时段稳定性（样本外衰减检验）", FinColors.Purple)
                Spacer(Modifier.height(8.dp))
                listOf(2, 3, 12, 1).forEach { m ->
                    val vals = stability?.getAsJsonArray(m.toString())?.map { it.asDouble } ?: emptyList()
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${m}月", color = FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp))
                        vals.forEachIndexed { i, v ->
                            val c = if (v >= 70) FinColors.Down else if (v >= 50) FinColors.Gold else FinColors.Up
                            Box(Modifier.weight(1f).padding(horizontal = 2.dp).clip(RoundedCornerShape(5.dp)).background(c.copy(alpha = 0.14f)).padding(vertical = 5.dp),
                                contentAlignment = Alignment.Center) {
                                Text("${v.toInt()}%", color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val twoStable = (stability?.getAsJsonArray("2")?.map { it.asDouble } ?: emptyList()).all { it >= 60 }
                Text("专业判断：只有 2月 在四个时代全部 ≥60%（${if (twoStable) "稳定性通过" else "存疑"}），是唯一可复用规律；3月从早期70%衰减到近六年33%，呈明显样本外失效。",
                    color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        // 策略回溯
        item { SectionTitle("策略回溯", FinColors.Gold) }
        items(strategies.toList()) { el -> StrategyCard(el.asJsonObject) }
        // 关联
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("关联的正确读法", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatPill("春躁↔全年相关*", "+${bt.num("corrSpringYear")}", FinColors.Gold, Modifier.weight(1f))
                    StatPill("2月涨但全年跌", bt.str("springUpYearFall"), FinColors.Up, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Text("春季躁动与信贷开门红、政策预期同时发生，统计上相关但相关≠因果。把它们当必然因果并据此重仓，是要避免的归因错误。",
                    color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(6.dp))
                Text(bt.str("corrSpringYearNote"), color = FinColors.Up, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
        // 规则评级
        item { SectionTitle("口播稿规则评级", FinColors.Gold) }
        items(rules.toList()) { el -> ReviewRuleCard(el.asJsonObject) }
        // 方法论局限
        item {
            SectionCard(accent = FinColors.Up) {
                SectionTitle("方法论局限（务必阅读）", FinColors.Up)
                Spacer(Modifier.height(8.dp))
                caveats.forEachIndexed { i, c ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${i + 1}.", color = FinColors.Up, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(c.asString, color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Spacer(Modifier.height(8.dp))
                // 本次严谨性复核新增：逐条披露统计真相（伪相关 / 样本外失效 / 基准扭曲 / 策略边界 / 左侧子策略）
                listOf(
                    "样本外失效" to bt.str("sampleOutsideNote"),
                    "基准口径" to bt.str("baselineNote"),
                    "策略引擎边界" to bt.str("strategyEngineNote"),
                    "超跌左侧纠偏" to bt.str("leftNote")
                ).forEach { (label, note) ->
                    if (note.isNotBlank()) {
                        Text("● $label", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(note, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StrategyCard(s: com.google.gson.JsonObject) {
    val pass = s.str("grade") == "pass"
    val fail = s.str("grade") == "fail"
    val c = if (pass) FinColors.Down else if (fail) FinColors.Up else FinColors.Muted
    SectionCard(accent = c) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.str("n"), color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Tag(if (pass) "优于随机" else if (fail) "弱/无意义" else "基准", c)
        }
        Spacer(Modifier.height(4.dp))
        Text("${s.str("desc")} · ${s.intOf("nSample")}年样本", color = FinColors.Faint, fontSize = 10.5.sp)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatPill("胜率", "${s.num("wr")}%", if (s.num("wr") >= 65) FinColors.Down else if (s.num("wr") < 53) FinColors.Up else FinColors.Gold, Modifier.weight(1f))
            StatPill("平均收益", "${sign(s.num("avg"))}${s.num("avg")}%", if (s.num("avg") >= 0) FinColors.Down else FinColors.Up, Modifier.weight(1f))
            StatPill("中位数", "${sign(s.num("med"))}${s.num("med")}%", if (s.num("med") >= 0) FinColors.Down else FinColors.Up, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReviewRuleCard(r: com.google.gson.JsonObject) {
    val pass = r.str("g") == "pass"
    val warn = r.str("g") == "warn"
    val c = if (pass) FinColors.Down else if (warn) FinColors.Gold else FinColors.Up
    CollapsibleCard(
        title = {
            Text(r.str("n"), color = FinColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Tag(if (pass) "数据支持" else if (warn) "部分成立" else "被证伪", c)
        },
        accent = c
    ) {
        Spacer(Modifier.height(6.dp))
        Text(r.str("d"), color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(4.dp))
        LabelValue("证据", r.str("ev"), valueColor = FinColors.Blue)
        Text(stripTags(r.str("judge")), color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(8.dp))
    }
}

private fun sign(v: Double) = if (v >= 0) "+" else ""
private fun stripTags(s: String) = s.replace("<b>", "").replace("</b>", "")
