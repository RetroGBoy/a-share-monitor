package com.workbuddy.ashare.monitor.feature.calendar

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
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
import com.workbuddy.ashare.monitor.domain.analysis.NodeCategory
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.domain.analysis.explainWindow
import com.workbuddy.ashare.monitor.domain.analysis.windowExpectation
import com.workbuddy.ashare.monitor.domain.analysis.NodeStrategyEngine
import com.workbuddy.ashare.monitor.domain.calc.currentWindow
import com.workbuddy.ashare.monitor.domain.calc.calcRecurring
import java.util.Calendar

/** 财经日历：权威节点 + 实时市场环境 + 季节窗口 + 确定性事件推算。 */
@Composable
fun CalendarScreen(vm: CalendarViewModel) {
    val calState by vm.ui.collectAsState()
    val now = remember { Calendar.getInstance() }
    val month = remember { now.get(Calendar.MONTH) + 1 }
    val year = remember { now.get(Calendar.YEAR) }
    val day = remember { now.get(Calendar.DAY_OF_MONTH) }
    val cw = remember { currentWindow(month, day) }
    val windows = remember { StaticRepo.arr("windows") }
    val axis = remember { StaticRepo.arr("axisMonths") }
    val recurRules = remember { StaticRepo.arr("recurringRules") }
    val recurring = remember { calcRecurring(year, month, recurRules) }
    // 受控展开：月份轴点击可驱动对应窗口卡展开；点击卡片标题也能切换。
    var openWin by remember { mutableStateOf(cw.win ?: "") }
    // 点击月份后在此处内联展开该月解读（含专业名词/术语/预期判断）。
    var selectedMonth by remember { mutableStateOf<Int?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // ===== 权威节点日历（顶部 · 实时动态）=====
        item { AuthorityCalendarSection(vm, calState) }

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
        // 年度窗口轴
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("年度窗口轴", FinColors.Blue)
                Spacer(Modifier.height(4.dp))
                Text("点击任一月份，下方展开该月窗口的专业解读与预期影响判断", color = FinColors.Faint, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    axis.forEach { el ->
                        val m = el.asJsonObject.intOf("m")
                        val t = el.asJsonObject.str("t").replace("<br>", " ")
                        val win = el.asJsonObject.str("win")
                        val isNow = m == month && win.isNotEmpty()
                        val isSelected = selectedMonth == m || (win.isNotEmpty() && win == openWin)
                        Column(
                            Modifier.width(58.dp).clip(RoundedCornerShape(9.dp))
                                .background(if (isSelected) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                                .border(1.dp, if (isSelected) FinColors.Gold else FinColors.Line, RoundedCornerShape(9.dp))
                                .clickable {
                                    selectedMonth = if (selectedMonth == m) null else m
                                    if (win.isNotEmpty()) openWin = win
                                }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("${m}月", color = if (isNow) FinColors.Gold else FinColors.Text,
                                fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(t, color = FinColors.Muted, fontSize = 9.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center, lineHeight = 12.sp)
                        }
                    }
                }
                // 点击月份后立即内联展开该月解读（专业名词/术语/预期判断）
                selectedMonth?.let { sm ->
                    val el = axis.firstOrNull { it.asJsonObject.intOf("m") == sm }?.asJsonObject
                    val winId = el?.str("win").orEmpty()
                    val winObj = windows.firstOrNull { it.asJsonObject.str("id") == winId }?.asJsonObject
                    Spacer(Modifier.height(10.dp))
                    MonthDetailCard(sm, el, winObj)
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
        item { SectionTitle("季节窗口详解（${windows.size()}）", FinColors.Gold) }
        items(windows.toList()) { el ->
            val w = el.asJsonObject
            val id = w.str("id")
            CollapsibleCard(
                title = {
                    Text(w.str("no"), color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    Column(Modifier.weight(1f)) {
                        Text(w.str("title"), color = FinColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(w.str("range"), color = FinColors.Faint, fontSize = 10.sp)
                    }
                },
                // 受控展开：外部 openWin 与卡片点击双向同步
                controlledOpen = (openWin == id),
                onToggle = { openWin = if (openWin == id) "" else id },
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
                Spacer(Modifier.height(10.dp))
                // 节点建仓策略（真实历史回测，样本内外验证）
                NodeStrategyBlock(id)
                Spacer(Modifier.height(10.dp))
                // 专业名词/事件解读 + 行业术语指标关联 + 预期影响判断
                WindowExplainBlock(w)
                Spacer(Modifier.height(8.dp))
                Tag(when (w.str("src")) {
                    "原文" -> "口播原文整理"
                    "归纳" -> "逻辑归纳"
                    "权威规则归纳" -> "权威规则归纳"
                    else -> w.str("src").ifEmpty { "归纳" }
                }, FinColors.Faint)
                Spacer(Modifier.height(8.dp))
            }
        }
        // ===== 实时资讯流（底部 · 新闻/政策动态刷新）=====
        item { LiveNewsSection(vm, calState) }

        item { Text("权威节点=监管/交易所规则推算 · 行情=交易所一手 · 规律=静态归纳 · 解读=规则归纳，非实时新闻",
            color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(bottom = 8.dp)) }
    }
}

/** 实时资讯流：新闻/政策滚动 + 一手公告，实时刷新。 */
@Composable
private fun LiveNewsSection(vm: CalendarViewModel, st: CalendarUiState) {
    SectionCard(accent = FinColors.Orange) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("实时资讯流", FinColors.Orange)
            Text(if (st.newsLoading) "刷新中…" else "刷新", color = FinColors.Gold, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.clickable { vm.refreshNews() }
                    .clip(RoundedCornerShape(7.dp)).background(FinColors.Surface2).padding(horizontal = 10.dp, vertical = 5.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text("新闻=新浪财经滚动（媒体渠道）· 公告=巨潮法定披露（一手）；研判为规则推演",
            color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
        if (st.newsAsOf.isNotBlank()) {
            Text("更新于 ${st.newsAsOf}", color = FinColors.Faint, fontSize = 9.5.sp)
        }
        Spacer(Modifier.height(8.dp))
        if (st.news.isEmpty()) {
            EmptyHint(if (st.newsLoading) "正在拉取实时资讯…" else "暂无资讯，点「刷新」重试")
        } else {
            st.news.filter { it.category == "政策" || it.category == "风险" || it.category == "资讯" }
                .take(12).forEach { n ->
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Tag(n.category, when (n.category) {
                            "政策" -> FinColors.Blue
                            "风险" -> FinColors.Down
                            else -> FinColors.Muted
                        })
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Text(n.title, color = FinColors.Text, fontSize = 11.sp, lineHeight = 15.sp)
                            Text("${n.source.take(12)} · ${n.time}", color = FinColors.Faint, fontSize = 9.sp)
                        }
                    }
                }
        }
    }
}

/** 权威节点日历区：实时市场环境 + 临近提醒 + 分类筛选 + 决策参考。 */
@Composable
private fun AuthorityCalendarSection(vm: CalendarViewModel, st: CalendarUiState) {
    val cats = listOf(null, NodeCategory.POLICY, NodeCategory.MACRO, NodeCategory.INSTITUTION,
        NodeCategory.EXCHANGE, NodeCategory.GLOBAL)
    val catLabel = mapOf(
        NodeCategory.POLICY to "政策会议", NodeCategory.MACRO to "经济金融数据",
        NodeCategory.INSTITUTION to "机构业绩", NodeCategory.EXCHANGE to "交易所规则",
        NodeCategory.GLOBAL to "海外宏观"
    )
    var expandedId by remember { mutableStateOf("") }

    SectionCard(accent = FinColors.Gold) {
        SectionTitle("权威节点日历", FinColors.Gold)
        Spacer(Modifier.height(4.dp))
        Text("监管/交易所规则推算 · 日期以官方公告为准", color = FinColors.Faint, fontSize = 10.sp)

        // 实时市场环境条
        if (st.market.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                .background(FinColors.Surface2).padding(10.dp)) {
                st.market.take(3).forEach { idx ->
                    val up = idx.change.startsWith("+")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(idx.name, color = FinColors.Muted, fontSize = 10.sp)
                        Text(idx.value, color = if (up) FinColors.Up else FinColors.Down, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(idx.change, color = if (up) FinColors.Up else FinColors.Down, fontSize = 10.sp)
                    }
                }
            }
            Text("${st.asOf} · 上交所一手", color = FinColors.Faint, fontSize = 9.sp, modifier = Modifier.padding(top = 3.dp))
        }

        // 临近提醒
        if (st.upcoming.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("临近节点", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            st.upcoming.take(3).forEach { n ->
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(catLabel[n.category] ?: "节点", nodeColor(n.category))
                    Text("${n.title} · ${n.whenText}", color = FinColors.Text, fontSize = 11.sp, lineHeight = 15.sp,
                        modifier = Modifier.weight(1f))
                }
            }
        }

        // 分类筛选
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            cats.forEach { c ->
                val label = c?.let { catLabel[it] } ?: "全部"
                val active = st.filter == c
                Text(label, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(7.dp))
                        .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                        .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(7.dp))
                        .clickable { vm.setFilter(c) }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }

        // 节点列表
        val visible = vm.visibleNodes()
        Spacer(Modifier.height(8.dp))
        visible.take(10).forEach { n ->
            val open = expandedId == n.id
            Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)
                .clip(RoundedCornerShape(8.dp)).background(FinColors.Surface2)
                .clickable { expandedId = if (open) "" else n.id }.padding(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${n.title}  ${n.whenText}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f))
                    Text(if (open) "▾" else "▸", color = nodeColor(n.category), fontSize = 12.sp)
                }
                AnimatedVisibility(visible = open,
                    enter = expandVertically(tween(250)) + fadeIn(tween(250))) {
                    Column {
                        Spacer(Modifier.height(6.dp))
                        InfoRow("权威来源", n.authority, valueColor = nodeColor(n.category))
                        InfoRow("推算依据", n.basis)
                        Text("影响：${n.direction}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Text("关注：${n.watch}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Text("决策参考：${n.decision}", color = FinColors.Gold, fontSize = 10.5.sp, lineHeight = 15.sp)
                    }
                }
            }
        }
    }
}

private fun nodeColor(c: NodeCategory): Color = when (c) {
    NodeCategory.POLICY -> FinColors.Up
    NodeCategory.MACRO -> FinColors.Blue
    NodeCategory.INSTITUTION -> FinColors.Purple
    NodeCategory.EXCHANGE -> FinColors.Gold
    NodeCategory.GLOBAL -> FinColors.Orange
}

private fun pillColor(c: String): Color = when (c) {
    "gold" -> FinColors.Gold
    "red" -> FinColors.Up
    "green" -> FinColors.Down
    else -> FinColors.Muted
}

/**
 * 点击月份后内联展开的解读卡：窗口标题 + 专业名词/事件解读 + 行业术语指标关联 + 预期影响判断。
 */
@Composable
private fun MonthDetailCard(month: Int, axisEl: JsonObject?, winObj: JsonObject?) {
    val title = winObj?.str("title")?.ifEmpty { axisEl?.str("t")?.replace("<br>", " ") } ?: (axisEl?.str("t")?.replace("<br>", " ") ?: "该月窗口")
    val range = winObj?.str("range").orEmpty()
    val flow = winObj?.strList("flow").orEmpty()
    val nodes = winObj?.strList("nodes").orEmpty()
    val explanation = remember(month) { explainWindow(title, flow, nodes) }
    val (dir, expectationNote) = remember(month) { windowExpectation(explanation) }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(FinColors.Surface2)
        .border(1.dp, FinColors.Gold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
        .padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text("${month}月 · $title", color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Tag("预期：${dir.name}", when (dir.name) {
                "正面" -> FinColors.Up; "负面" -> FinColors.Down; else -> FinColors.Gold
            })
        }
        if (range.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(range, color = FinColors.Faint, fontSize = 10.sp)
        }
        if (flow.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowChain(flow, color = FinColors.Blue)
        }
        Spacer(Modifier.height(10.dp))
        Text("专业名词 / 事件解读", color = FinColors.Blue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        explanation.forEach { t ->
            Spacer(Modifier.height(7.dp))
            Text("◆ ${t.term}", color = FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("解读：${t.plain}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
            Text("关联指标：${t.indicators}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
            Text("影响行业：${t.affected}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
            Text("预期：${t.expectation.name} · ${t.expectationNote}", color = dirColorOf(t.expectation.name), fontSize = 10.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.height(10.dp))
        Text("综合预期影响判断", color = FinColors.Gold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Text(expectationNote, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
    }
}

/** 季节窗口详解卡片内的「节点建仓策略」区块（真实历史回测，样本内外验证）。 */
@Composable
private fun NodeStrategyBlock(wid: String) {
    val ns = remember { StaticRepo.obj("nodeStrategies") }
    val v = remember(wid) { NodeStrategyEngine.verdictFromNs(ns, wid) }
    if (v.style.isEmpty()) return
    val gradeColor = when (v.grade) {
        "STRONG" -> FinColors.Up
        "MODERATE" -> FinColors.Gold
        else -> FinColors.Muted
    }
    SectionCard(accent = gradeColor) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("节点建仓策略", color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Tag(v.gradeLabelOf(), gradeColor)
        }
        Spacer(Modifier.height(6.dp))
        Text(v.headline, color = gradeColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(3.dp))
        Text("建仓窗口：${v.window}", color = FinColors.Muted, fontSize = 10.5.sp)
        Spacer(Modifier.height(5.dp))
        Text(v.evidence, color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
        if (v.alts.isNotEmpty()) {
            Text("备选：${v.alts.joinToString(" / ")}", color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(v.note, color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
        Spacer(Modifier.height(4.dp))
        Text("依据：18 个真实指数 · 样本内(≤2015)选优 → 样本外(≥2016)验证 · t 检验；非确定性规律",
            color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
    }
}

private fun NodeStrategyEngine.NodeStrategyVerdict.gradeLabelOf(): String = when (grade) {
    "STRONG" -> "样本外稳健"
    "MODERATE" -> "弱稳健参考"
    else -> "衰减·仅观察"
}

/** 季节窗口详解卡片内的专业解读区块。 */
@Composable
private fun WindowExplainBlock(w: JsonObject) {
    val title = w.str("title")
    val flow = w.strList("flow")
    val nodes = w.strList("nodes")
    val explanation = remember(title) { explainWindow(title, flow, nodes) }
    val (dir, expectationNote) = remember(title) { windowExpectation(explanation) }

    Text("专业名词 / 事件解读", color = FinColors.Blue, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    explanation.forEach { t ->
        Spacer(Modifier.height(6.dp))
        Text("◆ ${t.term}", color = FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("解读：${t.plain}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Text("关联指标：${t.indicators}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
        Text("影响行业：${t.affected}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("综合预期影响：", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Tag(dir.name, dirColorOf(dir.name))
    }
    Text(expectationNote, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
}

private fun dirColorOf(dir: String): Color = when (dir) {
    "正面" -> FinColors.Up
    "负面" -> FinColors.Down
    else -> FinColors.Gold
}
