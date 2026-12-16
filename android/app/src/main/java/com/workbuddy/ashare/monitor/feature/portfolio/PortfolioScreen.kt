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
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.HoldingQuote
import com.workbuddy.ashare.monitor.core.model.ImpactAnalysis
import com.workbuddy.ashare.monitor.core.model.StrategyResult
import com.workbuddy.ashare.monitor.domain.analysis.POLICY_RULES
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

        // ① 导入
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("导入持仓", FinColors.Blue)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton("拍照识别", { takePhoto.launch(cameraUri) }, enabled = !st.ocrRunning)
                    GhostButton("相册", { pickImage.launch("image/*") })
                    GhostButton("手动", { vm.addManual(Holding(code = "510300", name = "300ETF", qty = 1000.0, cost = 3.9, source = "manual")) })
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
                else st.holdings.forEach { h -> HoldingRow(h, st.quotes[h.code], vm) }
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

        // ⑤ 产业链关键环节
        item {
            SectionCard(accent = FinColors.Down) {
                SectionTitle("产业链关键环节", FinColors.Down)
                Spacer(Modifier.height(9.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("全部", "卡脖子", "利润池", "资源占位", "国产替代", "景气传导").forEach { l ->
                        Chip(l, st.chainLens == l) { vm.setChainLens(l) }
                    }
                }
                Spacer(Modifier.height(9.dp))
                OutlinedTextField(value = st.chainKeyword, onValueChange = vm::setChainKeyword,
                    label = { Text("过滤：产业链 / 环节名", fontSize = 11.sp) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("筛选关键环节", { vm.runChainScreen() }, modifier = Modifier.fillMaxWidth())
                st.chainResults.take(12).forEach { ChainRow(it) }
                if (st.holdingTags.values.any { it.isNotEmpty() }) {
                    Spacer(Modifier.height(10.dp))
                    Text("持仓关联环节（静态匹配 · 需确认）", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    st.holdingTags.filter { it.value.isNotEmpty() }.forEach { (code, tags) ->
                        Text("$code ${tags.joinToString("；")}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                    }
                }
            }
        }

        item { Text("行情/公告=一手 · 分析/产业链/策略=规则推演，需以官方原文核查",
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
