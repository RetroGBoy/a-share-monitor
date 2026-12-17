package com.workbuddy.ashare.monitor.feature.portfolio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.core.model.ChainLink
import com.workbuddy.ashare.monitor.core.model.FeedItem
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.HoldingQuote
import com.workbuddy.ashare.monitor.core.model.ImpactAnalysis
import com.workbuddy.ashare.monitor.core.model.MonthlyEvent
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.domain.strategy.PortfolioStrategyResult
import com.workbuddy.ashare.monitor.domain.analysis.POLICY_RULES
import com.workbuddy.ashare.monitor.domain.analysis.riskCategories
import com.workbuddy.ashare.monitor.domain.analysis.cycleTypeNames
import com.workbuddy.ashare.monitor.domain.analysis.corePositionNames
import com.workbuddy.ashare.monitor.domain.analysis.VolumeFundAnalysis
import com.workbuddy.ashare.monitor.domain.analysis.decide
import com.workbuddy.ashare.monitor.domain.analysis.PositionSafetyEngine
import com.workbuddy.ashare.monitor.domain.analysis.TradingDiscipline
import com.workbuddy.ashare.monitor.domain.analysis.LandmineType
import com.workbuddy.ashare.monitor.domain.analysis.FakeSignalType
import com.workbuddy.ashare.monitor.domain.analysis.WatchAction
import com.workbuddy.ashare.monitor.domain.analysis.WatchVerdict
import java.io.File

/**
 * 持仓体检 —— 投资行情仪表盘 + 决策树。
 * 视觉重心：顶部仪表盘（市值/盈亏/持仓）→ 决策树（市场环境→仓位→风格）→ 数据明细。
 * 数据分层：行情/公告为实时一手；政策影响/产业链/策略为后台规则推演，均标注核查。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortfolioScreen(vm: PortfolioViewModel) {
    val st by vm.ui.collectAsState()
    val context = LocalContext.current
    // 手动录入空白表单状态（不再写死示例持仓）
    var showManualForm by remember { mutableStateOf(false) }
    var mCode by remember { mutableStateOf("") }
    var mName by remember { mutableStateOf("") }
    var mQty by remember { mutableStateOf("") }
    var mCost by remember { mutableStateOf("") }
    val tfColors = TextFieldDefaults.colors(
        focusedContainerColor = FinColors.Surface2, unfocusedContainerColor = FinColors.Surface2,
        focusedTextColor = FinColors.Text, unfocusedTextColor = FinColors.Text,
        focusedLabelColor = FinColors.Gold, unfocusedLabelColor = FinColors.Muted,
        focusedIndicatorColor = FinColors.Gold, unfocusedIndicatorColor = FinColors.Line,
        cursorColor = FinColors.Gold
    )
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) decodeImage(context, uri)?.let { vm.recognize(it) }
    }
    val cameraUri = remember {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(context.cacheDir, "ocr_capture.jpg"))
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) decodePhoto(context.cacheDir, "ocr_capture.jpg")?.let { vm.recognize(it) }
    }

    LaunchedEffect(st.message) {
        if (st.message != null) { kotlinx.coroutines.delay(4000); vm.consumeMessage() }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {

        // 仪表盘（视觉重心）
        item { Dashboard(summarize(st.holdings, st.quotes), st.strategy, st.strategyLoading) }

        // 决策树
        item {
            val showTree = st.strategy != null
            androidx.compose.animation.AnimatedVisibility(
                visible = showTree,
                enter = fadeIn(tween(380)) + expandVertically(tween(380))
            ) { st.strategy?.let { DecisionTree(it) } }
        }

        // 持仓组合策略（基于用户实际持仓逐票评估）
        item {
            val agg = st.portfolioStrategy
            if (agg != null) PortfolioStrategyCard(agg) else {
                SectionCard(accent = FinColors.Gold) {
                    SectionTitle("持仓组合策略", FinColors.Gold)
                    Spacer(Modifier.height(6.dp))
                    Text("导入持仓后，将逐票评估并聚合成组合仓位建议（大盘仅作背景）。",
                        color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                }
            }
        }

        // ① 导入
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("导入持仓", FinColors.Blue)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("拍照识别", { takePhoto.launch(cameraUri) }, enabled = !st.ocrRunning)
                    GhostButton("相册", { pickImage.launch("image/*") })
                    GhostButton("手动", { showManualForm = !showManualForm })
                }
                androidx.compose.animation.AnimatedVisibility(visible = showManualForm,
                    enter = fadeIn(tween(250)) + expandVertically(tween(250))) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(mCode, { mCode = it }, label = { Text("股票代码") }, singleLine = true, colors = tfColors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(mName, { mName = it }, label = { Text("名称（可留空，行情回填）") }, singleLine = true, colors = tfColors, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(mQty, { mQty = it }, label = { Text("数量") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = tfColors, modifier = Modifier.weight(1f))
                            OutlinedTextField(mCost, { mCost = it }, label = { Text("成本价") }, singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = tfColors, modifier = Modifier.weight(1f))
                        }
                        PrimaryButton("确认添加", {
                            val code = mCode.trim()
                            val qty = mQty.toDoubleOrNull() ?: 0.0
                            val cost = mCost.toDoubleOrNull() ?: 0.0
                            if (code.isNotBlank() && qty > 0 && cost > 0) {
                                vm.addManual(Holding(code = code, name = mName.trim(), qty = qty, cost = cost, source = "manual"))
                                mCode = ""; mName = ""; mQty = ""; mCost = ""; showManualForm = false
                            } else vm.consumeMessage()
                        })
                    }
                }
                if (st.ocrRunning) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = FinColors.Gold, trackColor = FinColors.Surface3)
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = st.candidates.isNotEmpty(),
                    enter = fadeIn(tween(300)) + expandVertically(tween(300))
                ) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("识别到 ${st.candidates.size} 只 · 请核对", color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("股票 / 基金", color = FinColors.Faint, fontSize = 10.sp)
                        }
                        st.candidates.forEachIndexed { idx, h ->
                            Spacer(Modifier.height(8.dp))
                            CandidateEditor(h, idx, vm, tfColors)
                        }
                        Spacer(Modifier.height(12.dp))
                        PrimaryButton("确认导入", { vm.confirmCandidates() }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // ② 持仓行情
        item {
            SectionCard(accent = FinColors.Up) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("持仓行情", FinColors.Up)
                    GhostButton(if (st.quotesLoading) "…" else "刷新", { vm.refreshQuotes() })
                }
                Spacer(Modifier.height(6.dp))
                if (st.holdings.isEmpty()) EmptyHint("拍照或选择持仓截图开始")
                else st.holdings.forEach { h ->
                    HoldingRow(h, st.quotes[h.code], vm)
                    val diag = st.stockDiagnosis[h.code]
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        GhostButton(
                            if (st.diagnosingCode == h.code) "诊断中…" else if (diag != null) "重新排雷识假" else "财报排雷·技术识假",
                            { if (st.diagnosingCode != h.code) vm.diagnoseStock(h.code) }
                        )
                    }
                    if (diag != null) StockDiagnosisCard(diag)
                }
            }
        }

        // ②-B 仓位保命诊断（持仓真实算术：单票占比 / 止损线 / 集中度）
        item {
            val priceMap = st.holdings.associate { h -> h.code to (st.quotes[h.code]?.price ?: h.cost) }
            val safety = PositionSafetyEngine.evaluate(st.holdings, priceMap, stopLossPct = 8.0)
            SectionCard(accent = FinColors.Down) {
                SectionTitle("仓位保命诊断", FinColors.Down)
                Text("单票≤20% · 止损线-8% · 集中度——护本金优先于博收益",
                    color = FinColors.Faint, fontSize = 10.sp)
                Spacer(Modifier.height(8.dp))
                if (st.holdings.isEmpty()) {
                    EmptyHint("导入持仓后显示仓位风险诊断")
                } else {
                    safety.items.sortedByDescending { it.weightPct }.forEach { it2 ->
                        val warn = it2.overLimit || it2.stopLossTriggered
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(it2.name, color = FinColors.Text, fontSize = 12.sp,
                                fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Tag("占比 ${it2.weightPct.toInt()}%", if (it2.overLimit) FinColors.Up else FinColors.Down)
                            Spacer(Modifier.width(4.dp))
                            Tag("止损 ${it2.stopLossPrice}", if (it2.stopLossTriggered) FinColors.Up else FinColors.Faint)
                        }
                        Text("现价盈亏 ${it2.lossPct}% · 止损线=${it2.stopLossPrice}" +
                            (if (it2.stopLossTriggered) " ⚠已跌破，机械执行" else ""),
                            color = if (it2.stopLossTriggered) FinColors.Up else FinColors.Faint, fontSize = 10.sp)
                        Spacer(Modifier.height(6.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    safety.notes.forEach { note ->
                        Text("· $note", color = FinColors.Gold, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(safety.caveat, color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }

        // ②-B2 观察仓建仓纪律（真实日线+财报 → 确定性裁定，不荐股）
        item { WatchlistCard(st, vm, tfColors) }

        // ②-C 交易纪律自查清单（App 无交易流水，诚实标注为行为清单）
        item {
            var show by remember { mutableStateOf(false) }
            SectionCard(accent = FinColors.Gold) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("交易纪律 · 反脆弱", FinColors.Gold)
                    GhostButton(if (show) "收起" else "查看", { show = !show })
                }
                if (show) {
                    Spacer(Modifier.height(6.dp))
                    TradingDiscipline.checklist().forEach { d ->
                        Text("▪ ${d.title}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("   ${d.rule}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                        Text("   依据：${d.basis}", color = FinColors.Gold, fontSize = 10.sp, lineHeight = 14.sp)
                        Spacer(Modifier.height(5.dp))
                    }
                    Text(TradingDiscipline.disclaimer, color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                }
            }
        }

        // ③ 重大变动
        item {
            SectionCard(accent = FinColors.Orange) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("重大变动", FinColors.Orange)
                    GhostButton(if (st.noticesLoading) "…" else "拉取", { vm.loadNotices() })
                }
                if (st.notices.isEmpty()) EmptyHint("巨潮法定披露 · 拉取近 90 天公告")
                else st.holdings.forEach { h ->
                    st.notices[h.code].orEmpty().take(4).forEach { n ->
                        Spacer(Modifier.height(7.dp))
                        Row(Modifier.fillMaxWidth()) {
                            Tag(n.category, FinColors.Blue)
                            Spacer(Modifier.width(6.dp))
                            Text("${n.time} ${n.title}", color = FinColors.Text, fontSize = 11.sp, lineHeight = 15.sp,
                                modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // ④ 政策/事件影响 + 持仓策略（关联到具体持仓股）
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("持仓策略 · 事件关联", FinColors.Purple)
                Spacer(Modifier.height(9.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    POLICY_RULES.forEach { r -> Chip(r.name, st.policyInput == r.name) { vm.setPolicyInput(r.name) } }
                }
                Spacer(Modifier.height(9.dp))
                OutlinedTextField(value = st.policyInput, onValueChange = vm::setPolicyInput,
                    label = { Text("事件 / 政策关键词", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("关联持仓并生成策略", { vm.runImpact() }, modifier = Modifier.fillMaxWidth())
                st.analyses.forEach { a -> Spacer(Modifier.height(12.dp)); ImpactCard(a) }
            }
        }

        // ⑤ 产业链关键环节已迁移至「分析引擎」页；此处仅保留持仓关联环节提示
        if (st.holdingTags.values.any { it.isNotEmpty() }) {
            item {
                SectionCard(accent = FinColors.Down) {
                    SectionTitle("持仓关联产业链环节", FinColors.Down)
                    Spacer(Modifier.height(8.dp))
                    Text("静态匹配 · 需确认；完整的关键环节筛选与核心标的见「分析引擎」。",
                        color = FinColors.Faint, fontSize = 10.5.sp, lineHeight = 15.sp)
                    Spacer(Modifier.height(6.dp))
                    st.holdingTags.filter { it.value.isNotEmpty() }.forEach { (code, tags) ->
                        Text("$code ${tags.joinToString("；")}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                    }
                }
            }
        }

        // ⑥ 月度重大事项与风险全景（动态资讯 + 一手公告，实时刷新）
        item {
            SectionCard(accent = FinColors.Orange) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("月度重大事项与风险", FinColors.Orange)
                    GhostButton(if (st.feedLoading) "…" else "刷新", { vm.refreshFeed() })
                }
                Spacer(Modifier.height(6.dp))
                Text("仅展示与持仓相关的重大事项 · 新闻/政策实时滚动 · 减持/解禁/风险为巨潮一手公告 · 输出确定方向研判",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                if (st.feedAsOf.isNotBlank()) {
                    Text("更新于 ${st.feedAsOf}", color = FinColors.Faint, fontSize = 9.5.sp)
                }
                Spacer(Modifier.height(9.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    riskCategories().forEach { c -> Chip(c, st.feedCategory == c) { vm.setFeedCategory(c) } }
                }
                Spacer(Modifier.height(8.dp))
                if (st.monthlyEvents.isEmpty()) {
                    EmptyHint(if (st.feedLoading) "正在拉取实时资讯与一手公告…" else "暂无动态资讯，点刷新重试")
                } else {
                    st.monthlyEvents.forEach { ev -> MonthEventBlock(ev, vm) }
                }
            }
        }

        // ⑦ 分析报告（周期产业 / 核心标的 / 量能资金结构）
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("分析报告 · 决策参考", FinColors.Gold)
                Spacer(Modifier.height(6.dp))
                Text("数据来自实时行情与一手资讯；策略思路随市场优化，仅作提高胜率的参考，非确定性结论",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                Spacer(Modifier.height(10.dp))

                Text("周期 × 产业板块", color = FinColors.Blue, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cycleTypeNames().forEach { t -> Chip(t, st.cycleType == t) { vm.setCycleType(t) } }
                }
                Spacer(Modifier.height(8.dp))
                st.cycleBoards.take(12).forEach { b ->
                    Spacer(Modifier.height(7.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(FinColors.Surface2).padding(10.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${b.cycleType} · ${b.phase}", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(b.sector, color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(b.logic, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                        Text("核查：${b.verify}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("关键核心位置 / 核心利润标的", color = FinColors.Up, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    corePositionNames().forEach { p -> Chip(p, st.corePosition == p) { vm.setCorePosition(p) } }
                }
                Spacer(Modifier.height(8.dp))
                st.coreStocks.take(10).forEach { s ->
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${s.name} ${s.code}", color = FinColors.Text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f))
                        Tag(s.position, FinColors.Gold)
                    }
                    Text("${s.chain} · ${s.logic}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 14.sp)
                }

                st.volumeFund?.let { vf -> Spacer(Modifier.height(12.dp)); VolumeFundBlock(vf) }
            }
        }

        item { Text("行情/公告/资讯=真实抓取并标注来源 · 研判/策略/产业链=规则推演，需以官方原文核查",
            color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(bottom = 8.dp)) }
    }
}

private fun decodeImage(context: Context, uri: Uri): Bitmap? = try {
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
} catch (e: Exception) { null }

private fun decodePhoto(cacheDir: File, name: String): Bitmap? = try {
    BitmapFactory.decodeFile(File(cacheDir, name).absolutePath)
} catch (e: Exception) { null }

/** 仪表盘：市值 / 浮动盈亏 / 持仓数，渐变高亮卡。 */
@Composable
private fun Dashboard(s: PortfolioSummary, strategy: StrategyResult?, loading: Boolean) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(listOf(FinColors.Surface2, FinColors.Surface)))
            .border(1.dp, FinColors.Gold.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(18.dp)
    ) {
        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("持仓仪表盘", color = FinColors.Gold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Tag("A股 红涨绿跌", FinColors.Faint)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DashMetric("参考市值", if (s.pricedCount > 0) "¥${fmt(s.marketValue)}" else "—", FinColors.Text)
                DashMetric("浮动盈亏", if (s.pricedCount > 0) "${if (s.floatPnl >= 0) "+" else ""}${fmt(s.floatPnl)}" else "—",
                    if (s.floatPnl >= 0) FinColors.Up else FinColors.Down)
                DashMetric("已更新/缺失", "${s.pricedCount}/${s.missingCount}", FinColors.Blue)
            }
            if (strategy != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FinColors.Bg.copy(alpha = 0.6f)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(strategy.state, color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${strategy.score}分", color = scoreColor(strategy.score), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                }
            } else if (loading) {
                Spacer(Modifier.height(12.dp))
                Text("正在分析市场环境…", color = FinColors.Faint, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun DashMetric(label: String, value: String, color: Color) {
    val c by animateColorAsState(color, tween(400))
    Column {
        Text(label, color = FinColors.Muted, fontSize = 11.sp)
        Spacer(Modifier.height(3.dp))
        Text(value, color = c, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

private fun scoreColor(score: Int): Color = when {
    score >= 70 -> FinColors.Up
    score >= 45 -> FinColors.Gold
    else -> FinColors.Down
}

private fun fmt(v: Double): String = String.format(java.util.Locale.CHINA, "%,.0f", v)

/** 决策树：市场环境 → 仓位 → 风格，逐层收敛。 */
@Composable
private fun DecisionTree(r: StrategyResult) {
    SectionCard(accent = FinColors.Gold) {
        SectionTitle("决策树", FinColors.Gold)
        Spacer(Modifier.height(10.dp))
        TreeStep("1", "市场环境", "${r.state} · ${r.score}分", FinColors.Gold)
        TreeLink()
        TreeStep("2", "仓位建议", r.pos.range, scoreColor(r.score))
        TreeLink()
        TreeStep("3", "风格偏向", r.style, FinColors.Blue)
        if (r.actions.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("行动要点", color = FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            r.actions.take(3).forEach { Text("· $it", color = FinColors.Text, fontSize = 11.sp, lineHeight = 16.sp) }
        }
    }
}

/** 持仓组合策略卡：基于用户实际持仓逐票评估，木桶效应取最保守档。 */
@Composable
private fun PortfolioStrategyCard(agg: PortfolioStrategyResult) {
    SectionCard(accent = FinColors.Blue) {
        SectionTitle("持仓组合策略（逐票评估）", FinColors.Blue)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(FinColors.Blue.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                Text("组", color = FinColors.Blue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text("综合状态：${agg.combinedState}", color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text("组合仓位：${agg.positionRange}", color = FinColors.Gold, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(agg.note, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        if (agg.stateCounts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("持仓状态分布", color = FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            val label = mapOf("attack" to "进攻", "lean" to "偏多", "range" to "震荡", "left" to "左侧", "defend" to "防守", "avoid" to "避险")
            agg.stateCounts.toList().sortedByDescending { it.second }.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${label[k] ?: k}：$v 只", color = FinColors.Text, fontSize = 10.5.sp)
                }
            }
        }
        if (agg.perStock.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("逐票结论", color = FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            val label = mapOf("attack" to "进攻", "lean" to "偏多", "range" to "震荡", "left" to "左侧", "defend" to "防守", "avoid" to "避险")
            agg.perStock.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(r.indicators.index, color = FinColors.Text, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
                    Text("${label[r.stateKey] ?: r.stateKey} ${r.score}分", color = scoreColor(r.score), fontSize = 10.5.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("个股日线来源：新浪财经（第三方真实行情，非交易所一手）；抓取失败个股已跳过。",
                color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        }
    }
}

@Composable
private fun TreeStep(n: String, label: String, value: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(color.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Text(n, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, color = FinColors.Muted, fontSize = 12.sp, modifier = Modifier.width(60.dp))
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TreeLink() { Spacer(Modifier.height(6.dp)) }

@Composable
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
    Text(label, color = if (active) FinColors.Gold else FinColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(7.dp))
            .background(if (active) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
            .border(1.dp, if (active) FinColors.Gold else FinColors.Line, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidateEditor(h: Holding, idx: Int, vm: PortfolioViewModel, tf: TextFieldColors) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2).padding(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = h.code, onValueChange = { vm.updateCandidate(idx, h.copy(code = it)) },
                label = { Text("代码", fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true, colors = tf)
            OutlinedTextField(value = h.name, onValueChange = { vm.updateCandidate(idx, h.copy(name = it)) },
                label = { Text("名称", fontSize = 10.sp) }, modifier = Modifier.weight(1.1f), singleLine = true, colors = tf)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = if (h.qty == 0.0) "" else h.qty.toString(),
                onValueChange = { vm.updateCandidate(idx, h.copy(qty = it.toDoubleOrNull() ?: 0.0)) },
                label = { Text("数量", fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = tf)
            OutlinedTextField(value = if (h.cost == 0.0) "" else h.cost.toString(),
                onValueChange = { vm.updateCandidate(idx, h.copy(cost = it.toDoubleOrNull() ?: 0.0)) },
                label = { Text("成本", fontSize = 10.sp) }, modifier = Modifier.weight(1f), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = tf)
        }
    }
}

/** 个股实战诊断卡：财报排雷 + 技术识假（真实数据 + 诚实边界）。 */
@Composable
private fun StockDiagnosisCard(d: StockDiagnosis) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp)
        .clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2).padding(10.dp)) {
        Text("${d.name} · 实战诊断 ${d.asOf}", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        d.landmine?.let { lm ->
            Spacer(Modifier.height(6.dp))
            val riskColor = when (lm.riskLevel) { "高" -> FinColors.Up; "中" -> FinColors.Orange; else -> FinColors.Down }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("财报排雷", color = FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Tag("风险:${lm.riskLevel}", riskColor)
            }
            lm.details.forEach { Text("· $it", color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp) }
            Text(lm.caveat, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        }
        d.fakeSignal?.let { fs ->
            Spacer(Modifier.height(6.dp))
            val fakeColor = if (fs.type == FakeSignalType.疑似假突破) FinColors.Up else FinColors.Down
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("技术识假", color = FinColors.Text, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(6.dp))
                Tag(when (fs.type) { FakeSignalType.疑似假突破 -> "疑似假突破"; FakeSignalType.洗盘观察 -> "洗盘观察"; else -> "趋势延续" }, fakeColor)
            }
            Text(fs.advice, color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
            if (fs.hitConditions.isNotEmpty()) Text("命中：${fs.hitConditions.joinToString(" + ")}", color = FinColors.Gold, fontSize = 10.sp)
            Text(fs.l2Note, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
            Text(fs.caveat, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        }
        if (d.error.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text("数据提示：${d.error}（缺失项不编造）", color = FinColors.Orange, fontSize = 10.sp, lineHeight = 14.sp)
        }
    }
}

/** 观察仓建仓纪律卡：真实日线(位置/连板)+财报(业绩/排雷) → 确定性裁定，不荐股。 */
@Composable
private fun WatchlistCard(st: PortfolioUiState, vm: PortfolioViewModel, tf: TextFieldColors) {
    var pureTheme by remember { mutableStateOf(false) }
    var isEtf by remember { mutableStateOf(false) }
    SectionCard(accent = FinColors.Blue) {
        SectionTitle("观察仓建仓纪律", FinColors.Blue)
        Text("不追高 · 等回踩 · 题材≤3% · 财报排雷一票否决（非荐股）",
            color = FinColors.Faint, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = st.watchInput,
            onValueChange = { vm.setWatchInput(it) },
            label = { Text("6位证券代码", fontSize = 11.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = tf,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = pureTheme, onCheckedChange = { pureTheme = it })
            Text("纯题材/概念（含公司已澄清无相关业务）", color = FinColors.Text, fontSize = 10.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isEtf, onCheckedChange = { isEtf = it })
            Text("ETF（代码51/56/58/15/16开头的场内基金）", color = FinColors.Text, fontSize = 10.sp)
        }
        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            text = if (st.watchLoading) "评估中…" else "评估建仓纪律",
            enabled = !st.watchLoading,
            onClick = { vm.evaluateWatch(st.watchInput, pureTheme, isEtf) },
            modifier = Modifier.fillMaxWidth()
        )
        st.watchVerdict?.let { WatchVerdictCard(it) }
        Spacer(Modifier.height(6.dp))
        Text("位置/连板来自新浪真实日线，业绩/排雷来自东方财富真实财报；" +
            "纯题材与ETF属性无法从行情判定，由你据实勾选。",
            color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun WatchVerdictCard(v: WatchVerdict) {
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
        .background(FinColors.Surface2).padding(10.dp)) {
        val (actionText, actionColor) = when (v.action) {
            WatchAction.AVOID -> "一票否决 · 不建仓" to FinColors.Up
            WatchAction.WAIT_PULLBACK -> "禁止追高 · 等回踩" to FinColors.Orange
            WatchAction.SMALL_PROBE -> "回踩到位 · 可小仓试探" to FinColors.Down
            WatchAction.OBSERVE -> "信息不足 · 仅观察" to FinColors.Faint
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${v.name} · ${v.code}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            Tag(actionText, actionColor)
        }
        Spacer(Modifier.height(6.dp))
        Row {
            Tag("仓位上限 ${v.maxPositionPct.toInt()}%", FinColors.Gold)
            Spacer(Modifier.width(6.dp))
            Tag("止损 -${v.stopLossPct.toInt()}%", FinColors.Gold)
            Spacer(Modifier.width(6.dp))
            Tag("档位 ${v.tier.name}", FinColors.Faint)
        }
        Spacer(Modifier.height(6.dp))
        v.reasons.forEach { Text("· $it", color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp) }
        Spacer(Modifier.height(6.dp))
        Text(v.caveat, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun HoldingRow(h: Holding, q: HoldingQuote?, vm: PortfolioViewModel) {
    // 名称优先取行情一手返回值，其次本地录入，最后回退代码
    val displayName = q?.name?.takeIf { it.isNotBlank() }
        ?: h.name.takeIf { it.isNotBlank() }
        ?: h.code
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("$displayName ${h.code}", color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            val sub = when {
                q?.status == "ok" -> {
                    val price = String.format(java.util.Locale.CHINA, "%.3f", q.price)
                    val chg = if (q.changePct != 0.0) String.format(java.util.Locale.CHINA, "%+.2f%%", q.changePct) else "收盘"
                    val asOf = q.asOf.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                    "现价 $price · $chg$asOf"
                }
                q?.status == "missing" -> q.note
                else -> "行情加载中"
            }
            val subColor = when {
                q?.status == "ok" -> if (q.isUp) FinColors.Up else FinColors.Down
                q?.status == "missing" -> FinColors.Faint
                else -> FinColors.Muted
            }
            Text(sub, color = subColor, fontSize = 11.sp, lineHeight = 15.sp, maxLines = 2)
        }
        IconButton(onClick = { vm.removeHolding(h.code) }) {
            Icon(Icons.Filled.Close, contentDescription = "移除", tint = FinColors.Faint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ImpactCard(a: ImpactAnalysis) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(FinColors.Surface2).padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${a.holdingName} · ${a.policyName}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val c = if (a.direction.contains("正面")) FinColors.Up else if (a.direction.contains("负面")) FinColors.Down else FinColors.Gold
            Tag(a.direction, c)
        }
        if (a.linkBasis.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text("关联 ${a.linkBasis}", color = FinColors.Gold, fontSize = 10.5.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text("传导 ${a.paths.joinToString("→")}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text("策略 ${a.strategy}", color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun ChainRow(link: ChainLink) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${link.chain}·${link.link}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Tag(link.lens, when (link.lens) {
                "卡脖子" -> FinColors.Up; "利润池" -> FinColors.Gold; "资源占位" -> FinColors.Blue; else -> FinColors.Purple
            })
        }
        Text(link.whyKey, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
    }
}

/** 单个月份的重大事项分组。 */
@Composable
private fun MonthEventBlock(ev: MonthlyEvent, vm: PortfolioViewModel) {
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(FinColors.Surface3).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text("📅 ${ev.month}", color = FinColors.Gold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text("${ev.items.size} 项", color = FinColors.Faint, fontSize = 10.sp)
    }
    ev.items.take(8).forEach { item -> FeedRow(item, vm) }
}

/** 单条动态资讯：标题 + 信源/海内外 + 关联标识 + 确定方向五维研判。 */
@Composable
private fun FeedRow(item: FeedItem, vm: PortfolioViewModel) {
    val v = remember(item.title) { decide(item) }
    val dirColor = when (v.direction.name) {
        "正面" -> FinColors.Up
        "负面" -> FinColors.Down
        else -> FinColors.Gold
    }
    Spacer(Modifier.height(7.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
        .background(FinColors.Surface3)
        .border(1.dp, dirColor.copy(alpha = 0.5f), RoundedCornerShape(9.dp))
        .padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag("方向：${v.direction.name}", dirColor)
            Spacer(Modifier.width(6.dp))
            Tag(item.category, FinColors.Muted)
            Spacer(Modifier.width(6.dp))
            Tag("关联持仓", FinColors.Gold)
            if (item.code.isNotBlank()) {
                Spacer(Modifier.width(6.dp))
                Text("${item.name} ${item.code}", color = FinColors.Gold, fontSize = 10.sp)
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(item.title, color = FinColors.Text, fontSize = 11.5.sp, lineHeight = 16.sp)
        Spacer(Modifier.height(4.dp))
        Text("信源：${v.grade.label} · 区域：${v.region} · ${item.time}", color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        Spacer(Modifier.height(4.dp))
        Text(v.dimensions.joinToString("  ") { "${it.name}${it.direction.name}" },
            color = FinColors.Blue, fontSize = 9.5.sp, lineHeight = 13.sp)
        Text(vm.assess(item), color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
    }
}

/** 量能与资金结构区块。 */
@Composable
private fun VolumeFundBlock(vf: VolumeFundAnalysis) {
    Text("量能与资金结构", color = FinColors.Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(7.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(FinColors.Surface2).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("量能比 ${String.format(java.util.Locale.CHINA, "%.2f", vf.volume.vvRatio)}", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Tag(vf.volume.label, if (vf.volume.state.contains("健康") || vf.volume.state.contains("蓄势")) FinColors.Up else FinColors.Gold)
        }
        Spacer(Modifier.height(5.dp))
        Text(vf.volume.note, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Text("策略：${vf.volume.strategy}", color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text("增量/缩量研判", color = FinColors.Up, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(vf.increment, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(8.dp))
        Text("资金来源 · 来龙去脉", color = FinColors.Blue, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        vf.sources.forEach { s ->
            Spacer(Modifier.height(5.dp))
            Text("• ${s.name}［${s.side}］", color = FinColors.Text, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            Text("  ${s.trace}", color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
            Text("  核查：${s.verify}", color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(vf.basis, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
    }
}
