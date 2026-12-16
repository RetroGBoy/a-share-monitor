package com.workbuddy.ashare.monitor.feature.portfolio

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.core.model.ChainLink
import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.model.HoldingQuote
import com.workbuddy.ashare.monitor.core.model.ImpactAnalysis
import com.workbuddy.ashare.monitor.domain.analysis.POLICY_RULES
import com.workbuddy.ashare.monitor.feature.portfolio.PortfolioViewModel

/** 首页「持仓体检」：截图识别导入 + 一手行情 + 重大变动 + 影响分析 + 产业链关键环节。 */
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
        if (uri != null) {
            try {
                val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                if (bmp != null) vm.recognize(bmp) else vm.consumeMessage()
            } catch (e: Exception) {
                // 识别失败状态由 ViewModel 处理；此处仅忽略读取异常
            }
        }
    }

    LaunchedEffect(st.message) {
        if (st.message != null) {
            kotlinx.coroutines.delay(4500)
            vm.consumeMessage()
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {

        // 顶部说明
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("持仓体检 · 首页", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("支持券商持仓截图 OCR 识别导入；行情与公告取自交易所/法定披露一手源，拿不到即标注缺失、绝不填二手数据。政策/事件影响与产业链筛选为结构化规则推演，需以官方原文核查。",
                    color = FinColors.Muted, fontSize = 11.5.sp, lineHeight = 16.sp)
                Text("A股红涨绿跌 · 仅供学习参考，不构成投资建议", color = FinColors.Faint, fontSize = 10.sp)
            }
        }

        // OCR 导入
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("① 截图识别导入持仓", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("选择持仓截图", { pickImage.launch("image/*") },
                        enabled = !st.ocrRunning)
                    GhostButton("手动添加", { vm.addManual(Holding(code = "600519", name = "示例茅台", qty = 100.0, cost = 1500.0, source = "manual")) })
                }
                if (st.ocrRunning) {
                    Spacer(Modifier.height(10.dp))
                    Text("正在离线识别截图文字…", color = FinColors.Gold, fontSize = 12.sp)
                }
                if (st.ocrRawText.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("识别原文（可核对）：", color = FinColors.Faint, fontSize = 10.sp)
                    Text(st.ocrRawText.take(280), color = FinColors.Muted, fontSize = 10.sp, lineHeight = 14.sp)
                }
                st.candidates.forEachIndexed { idx, h ->
                    Spacer(Modifier.height(8.dp))
                    CandidateEditor(h, idx, vm)
                }
                if (st.candidates.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton("确认导入 ${st.candidates.size} 只", { vm.confirmCandidates() },
                        modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(6.dp))
                Text("OCR 仅做文字识别，代码/数量/成本请逐条核对；识别模型随包离线运行，截图不上传网络。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
            }
        }

        // 持仓 + 一手行情
        item {
            SectionCard(accent = FinColors.Up) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("② 持仓实时行情", FinColors.Up)
                    GhostButton(if (st.quotesLoading) "刷新中" else "刷新行情", { vm.refreshQuotes() })
                }
                Spacer(Modifier.height(8.dp))
                if (st.holdings.isEmpty()) {
                    EmptyHint("暂无持仓，请先通过截图识别或手动添加")
                } else {
                    st.holdings.forEach { h -> HoldingRow(h, st.quotes[h.code], st.holdingTags[h.code].orEmpty(), vm) }
                }
            }
        }

        // 重大变动
        item {
            SectionCard(accent = FinColors.Orange) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("③ 即将到来 / 重大变动", FinColors.Orange)
                    GhostButton(if (st.noticesLoading) "拉取中" else "拉取公告", { vm.loadNotices() })
                }
                Spacer(Modifier.height(8.dp))
                Text("来源：巨潮资讯法定披露平台（近 90 天一手公告标题）。方向提示为结构化归类，需点开原文核查金额与占比。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                if (st.notices.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    EmptyHint("点击「拉取公告」查看持仓个股法定披露事项")
                } else {
                    st.holdings.forEach { h ->
                        val list = st.notices[h.code].orEmpty()
                        if (list.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text("${h.name.ifEmpty { h.code }}（${h.code}）", color = FinColors.Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            list.take(5).forEach { n ->
                                Spacer(Modifier.height(5.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    Tag(n.category, FinColors.Blue)
                                    Spacer(Modifier.width(6.dp))
                                    Text("${n.time} ${n.title}", color = FinColors.Text, fontSize = 11.sp, lineHeight = 15.sp,
                                        modifier = Modifier.weight(1f))
                                }
                                Text(n.impactHint(), color = FinColors.Muted, fontSize = 10.sp,
                                    modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
            }
        }

        // 政策/事件影响分析
        item {
            SectionCard(accent = FinColors.Purple) {
                SectionTitle("④ 政策 / 事件影响与操作策略", FinColors.Purple)
                Spacer(Modifier.height(8.dp))
                Text("选择或输入事件关键词，系统按规则库推演对每只持仓的传导、关联项、正反面与操作策略。结论均为条件句，非实时新闻抓取。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    POLICY_RULES.forEach { r ->
                        Text(r.name, color = if (st.policyInput == r.name) FinColors.Gold else FinColors.Muted,
                            fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(7.dp))
                                .background(if (st.policyInput == r.name) FinColors.Gold.copy(alpha = 0.16f) else FinColors.Surface2)
                                .border(1.dp, if (st.policyInput == r.name) FinColors.Gold else FinColors.Line, RoundedCornerShape(7.dp))
                                .clickable { vm.setPolicyInput(r.name) }.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = st.policyInput, onValueChange = vm::setPolicyInput,
                    label = { Text("事件关键词 / 一手原文摘要", fontSize = 11.sp) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("生成持仓影响分析", { vm.runImpact() }, modifier = Modifier.fillMaxWidth())
                st.analyses.forEach { a ->
                    Spacer(Modifier.height(12.dp))
                    ImpactCard(a)
                }
            }
        }

        // 产业链筛选
        item {
            SectionCard(accent = FinColors.Down) {
                SectionTitle("⑤ 产业链关键环节筛选", FinColors.Down)
                Spacer(Modifier.height(8.dp))
                Text("按关键环节维度筛选：卡脖子（替代空间）、利润池（议价与毛利）、资源占位（稀缺定价）、国产替代、景气传导。环节为静态样本库，验证指标列于每项。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
                Spacer(Modifier.height(8.dp))
                val lenses = listOf("全部", "卡脖子", "利润池", "资源占位", "国产替代", "景气传导")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    lenses.forEach { l ->
                        Tag(l, if (st.chainLens == l) FinColors.Gold else FinColors.Faint,
                            modifier = Modifier.clickable { vm.setChainLens(l) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = st.chainKeyword, onValueChange = vm::setChainKeyword,
                    label = { Text("按产业链/环节名过滤（如：半导体、光模块）", fontSize = 11.sp) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(), colors = tfColors)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("筛选关键环节", { vm.runChainScreen() }, modifier = Modifier.fillMaxWidth())
                st.chainResults.take(12).forEach { link -> ChainRow(link) }
                if (st.holdingTags.values.any { it.isNotEmpty() }) {
                    Spacer(Modifier.height(10.dp))
                    Text("持仓可能关联环节（按名称静态匹配，需人工确认）：", color = FinColors.Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    st.holdingTags.filter { it.value.isNotEmpty() }.forEach { (code, tags) ->
                        Text("$code：${tags.joinToString("；")}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                    }
                }
            }
        }

        item {
            Text("数据分层：行情/公告=实时一手；政策影响/产业链=结构化规则推演。缺失项一律标注，不以媒体转述或历史论断替代。",
                color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CandidateEditor(h: Holding, idx: Int, vm: PortfolioViewModel) {
    val tfColors = TextFieldDefaults.colors(
        focusedContainerColor = FinColors.Surface2, unfocusedContainerColor = FinColors.Surface2,
        focusedTextColor = FinColors.Text, unfocusedTextColor = FinColors.Text,
        focusedLabelColor = FinColors.Gold, unfocusedLabelColor = FinColors.Muted,
        focusedIndicatorColor = FinColors.Gold, unfocusedIndicatorColor = FinColors.Line)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2).padding(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = h.code, onValueChange = { vm.updateCandidate(idx, h.copy(code = it)) },
                label = { Text("代码", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1f), colors = tfColors)
            OutlinedTextField(value = h.name, onValueChange = { vm.updateCandidate(idx, h.copy(name = it)) },
                label = { Text("名称", fontSize = 10.sp) }, singleLine = true, modifier = Modifier.weight(1.2f), colors = tfColors)
            IconButton(onClick = { vm.removeCandidate(idx) }) {
                Icon(Icons.Filled.Delete, contentDescription = "删除候选", tint = FinColors.Up)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = if (h.qty == 0.0) "" else h.qty.toString(),
                onValueChange = { vm.updateCandidate(idx, h.copy(qty = it.toDoubleOrNull() ?: 0.0)) },
                label = { Text("数量", fontSize = 10.sp) }, singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f), colors = tfColors)
            OutlinedTextField(value = if (h.cost == 0.0) "" else h.cost.toString(),
                onValueChange = { vm.updateCandidate(idx, h.copy(cost = it.toDoubleOrNull() ?: 0.0)) },
                label = { Text("成本", fontSize = 10.sp) }, singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f), colors = tfColors)
        }
    }
}

@Composable
private fun HoldingRow(h: Holding, q: HoldingQuote?, tags: List<String>, vm: PortfolioViewModel) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2)
        .padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${h.name.ifEmpty { q?.name.orEmpty() }}", color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Tag(h.code, FinColors.Blue)
            }
            IconButton(onClick = { vm.removeHolding(h.code) }) {
                Icon(Icons.Filled.Close, contentDescription = "移除", tint = FinColors.Faint, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(4.dp))
        when {
            q == null -> Text("行情加载中…", color = FinColors.Faint, fontSize = 11.sp)
            q.status == "ok" -> {
                val c = if (q.isUp) FinColors.Up else FinColors.Down
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("现价 ${String.format(java.util.Locale.CHINA, "%.2f", q.price)}", color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("涨跌 ${com.workbuddy.ashare.monitor.core.util.Format.signed(q.changePct)}%", color = c, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text("成本 ${String.format(java.util.Locale.CHINA, "%.2f", h.cost)} · 数量 ${h.qty.toInt()} · ${q.source} ${q.asOf}",
                    color = FinColors.Faint, fontSize = 10.sp)
            }
            else -> {
                Tag("一手数据缺失", FinColors.Orange)
                Spacer(Modifier.height(4.dp))
                Text(q.note, color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 14.sp)
            }
        }
        if (tags.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text("关联环节：${tags.joinToString("；")}", color = FinColors.Faint, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ImpactCard(a: ImpactAnalysis) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(FinColors.Surface2).padding(12.dp)) {
        Text("${a.holdingName} × ${a.policyName}", color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        val dirColor = if (a.direction.contains("正面")) FinColors.Up else if (a.direction.contains("负面")) FinColors.Down else FinColors.Gold
        Tag(a.direction, dirColor)
        Spacer(Modifier.height(8.dp))
        if (a.relatedTags.isNotEmpty()) Text("关联项：${a.relatedTags.joinToString("、")}", color = FinColors.Gold, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Text("传导链：${a.paths.joinToString(" → ")}", color = FinColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
        if (a.positiveNotes.isNotEmpty()) Text("正面方向：${a.positiveNotes.joinToString("、")}", color = FinColors.Up, fontSize = 11.sp, lineHeight = 15.sp)
        if (a.negativeNotes.isNotEmpty()) Text("负面方向：${a.negativeNotes.joinToString("、")}", color = FinColors.Down, fontSize = 11.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text("短期：${a.shortTerm}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Text("中长期：${a.longTerm}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Text("预期差：${a.expectationGap}", color = FinColors.Orange, fontSize = 10.5.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text("操作策略：${a.strategy}", color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text(a.basis, color = FinColors.Faint, fontSize = 9.5.sp, lineHeight = 13.sp)
    }
}

@Composable
private fun ChainRow(link: ChainLink) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${link.chain} · ${link.link}", color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Tag(link.lens, when (link.lens) {
                "卡脖子" -> FinColors.Up; "利润池" -> FinColors.Gold; "资源占位" -> FinColors.Blue; else -> FinColors.Purple
            })
        }
        Text("为何关键：${link.whyKey}", color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
        Text("验证指标：${link.verify}", color = FinColors.Faint, fontSize = 10.sp, lineHeight = 14.sp)
    }
}
