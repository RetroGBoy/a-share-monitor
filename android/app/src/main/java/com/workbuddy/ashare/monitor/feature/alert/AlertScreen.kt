package com.workbuddy.ashare.monitor.feature.alert

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.workbuddy.ashare.monitor.core.designsystem.*
import kotlinx.coroutines.awaitCancellation

@Composable
fun AlertScreen(vm: AlertViewModel, onOpenPortfolio: () -> Unit = {}) {
    val state by vm.ui.collectAsState()
    val snapshot = state.snapshot
    val lifecycleOwner = LocalLifecycleOwner.current

    // 前台可见即自动刷新；进入后台暂停轮询省电。打开 App 第一时间就会拉一次。
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.startAutoRefresh()
            try { awaitCancellation() } finally { vm.stopAutoRefresh() }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 首页快捷入口：持仓体检（截图识别导入 + 一手行情 + 影响分析 + 产业链筛选）
        item {
            SectionCard(accent = FinColors.Gold) {
                Row(Modifier.fillMaxWidth().clickable { onOpenPortfolio() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(FinColors.Gold.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Text("持", color = FinColors.Gold, fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("持仓体检 · 进入 ›", color = FinColors.Text, fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Text("截图识别导入 · 一手行情 · 重大变动 · 政策影响 · 产业链关键环节",
                            color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("每日盘前 · 预警看板")
                PrimaryButton(if (state.loading) "刷新中…" else "立即刷新",
                    onClick = { vm.refresh() }, enabled = !state.loading)
            }
        }

        // 自动刷新状态条
        item {
            SectionCard(accent = FinColors.Down) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(if (state.autoRunning) "自动刷新中" else "自动刷新已暂停",
                        if (state.autoRunning) FinColors.Down else FinColors.Faint)
                    Text("每 ${state.autoRefreshMs} ms", color = FinColors.Text, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
                Text("打开即联网刷新，前台定时轮询，切到后台自动暂停以省电。间隔可在「系统中心」调整。",
                    color = FinColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                if (state.lastAutoAt.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("最近自动刷新：${state.lastAutoAt}", color = FinColors.Faint, fontSize = 10.sp)
                }
                Text("提示：交易所指数快照约 2–3 秒更新一次，低于 1000ms 拿不到新数据且易被限流，故最小间隔为 1000ms。",
                    color = FinColors.Gold, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }

        state.message?.let { msg ->
            item { Tag(msg, if (msg.contains("失败")) FinColors.Up else FinColors.Down) }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill("高风险预警", snapshot?.alerts?.count { it.level == "高" }?.toString() ?: "—",
                    FinColors.Up, Modifier.weight(1f))
                StatPill("关注级预警", snapshot?.alerts?.count { it.level == "中" }?.toString() ?: "—",
                    FinColors.Gold, Modifier.weight(1f))
                StatPill("指数快照", snapshot?.indices?.size?.toString() ?: "—",
                    FinColors.Blue, Modifier.weight(1f))
            }
        }

        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("行情速览 · 交易所一手")
                Spacer(Modifier.height(10.dp))
                if (snapshot == null || snapshot.indices.isEmpty()) {
                    Text("正在自动从交易所一手源抓取，请稍候…", color = FinColors.Muted, fontSize = 13.sp)
                } else {
                    Text("数据时间：${snapshot.asOf}", color = FinColors.Faint, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    snapshot.indices.forEach { q ->
                        val up = q.change.startsWith("+")
                        InfoRow(q.name, "${q.value}  ${q.change}",
                            if (up) FinColors.Up else FinColors.Down)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("来源：${snapshot.completenessText}",
                        color = if (snapshot.missingCount > 0) FinColors.Gold else FinColors.Faint, fontSize = 10.sp)
                }
            }
        }

        item {
            SectionCard(accent = FinColors.Up) {
                SectionTitle("预警摘要", FinColors.Up)
                Spacer(Modifier.height(10.dp))
                if (snapshot == null || snapshot.alerts.isEmpty()) {
                    Text("预警需导入外部数据后显示，绝不编造数字。", color = FinColors.Muted, fontSize = 13.sp)
                } else {
                    snapshot.alerts.forEach { a ->
                        val c = when (a.level) { "高" -> FinColors.Up; "中" -> FinColors.Gold; else -> FinColors.Down }
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                            Tag(a.level, c)
                            Spacer(Modifier.width(8.dp))
                            Text(a.text, color = FinColors.Text, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        item {
            Text("本内容仅供学习参考，不构成投资建议。A股红涨绿跌。",
                color = FinColors.Faint, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
