package com.workbuddy.ashare.monitor.feature.alert

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.workbuddy.ashare.monitor.core.designsystem.*

@Composable
fun AlertScreen(vm: AlertViewModel) {
    val state by vm.ui.collectAsState()
    val snapshot = state.snapshot

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("每日盘前 · 预警看板")
                PrimaryButton(if (state.loading) "刷新中…" else "联网刷新",
                    onClick = { vm.refresh() }, enabled = !state.loading)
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
                    Text("尚未获取行情，点击右上角「联网刷新」从交易所一手源抓取。",
                        color = FinColors.Muted, fontSize = 13.sp)
                } else {
                    Text("数据时间：${snapshot.asOf}", color = FinColors.Faint, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    snapshot.indices.forEach { q ->
                        val up = q.change.startsWith("+")
                        InfoRow(q.name, "${q.value}  ${q.change}",
                            if (up) FinColors.Up else FinColors.Down)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("来源：${snapshot.source}", color = FinColors.Faint, fontSize = 10.sp)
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
