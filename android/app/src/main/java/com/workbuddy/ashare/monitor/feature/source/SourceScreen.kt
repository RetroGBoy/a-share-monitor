package com.workbuddy.ashare.monitor.feature.source

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.data.*
import com.workbuddy.ashare.monitor.core.designsystem.*
import com.workbuddy.ashare.monitor.feature.map.parseColor

/** 数据源：交易所/监管/上市公司一手源清单，宁缺毋滥原则。 */
@Composable
fun SourceScreen() {
    val groups = remember { StaticRepo.arr("sourceGroups") }
    val rows = remember { groups.flatMap { it.asJsonObject.arrOf("rows") } }
    val ok = remember { rows.count { it.asJsonObject.str("stat") == "ok" } }
    val warn = remember { rows.count { it.asJsonObject.str("stat") == "warn" } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(accent = FinColors.Gold) {
                SectionTitle("一手数据源清单", FinColors.Gold)
                Spacer(Modifier.height(8.dp))
                Text("坚持交易所/监管机构/上市公司法定披露原数据，不用媒体二次加工数据。共 ${rows.size} 个源：可直连 ${ok}、受限 ${warn}。",
                    color = FinColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        item {
            SectionCard(accent = FinColors.Blue) {
                SectionTitle("行情兜底 · 第三方真实行情", FinColors.Blue)
                Spacer(Modifier.height(8.dp))
                Text("行情优先取交易所一手（上交所行情云 / 深交所官网）；一手未返回时，回落腾讯财经、新浪财经发布的真实成交数据（非媒体二手结论），并在每条行情的来源字段明确标注「第三方真实行情，非交易所一手」。全部失败才标注缺失。",
                    color = FinColors.Muted, fontSize = 11.5.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text("腾讯 qt.gtimg.cn · 新浪 hq.sinajs.cn（覆盖沪深北 A 股与场内基金）",
                    color = FinColors.Blue, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
        items(groups.toList()) { el -> SourceGroup(el.asJsonObject) }
        item {
            SectionCard(accent = FinColors.Orange) {
                SectionTitle("动态资讯源 · 实时刷新", FinColors.Orange)
                Spacer(Modifier.height(8.dp))
                Text("APP 内数据链路全部动态：持仓页与财经日历进入即联网拉取、可手动刷新，新闻/政策/公告不写死、不展示过期结论。",
                    color = FinColors.Muted, fontSize = 11.5.sp, lineHeight = 17.sp)
                Spacer(Modifier.height(6.dp))
                Text("• 新闻 / 政策：新浪财经滚动 feed.mix.sina.com.cn（真实发布的资讯，媒体渠道，非交易所一手，界面标注来源）。",
                    color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
                Text("• 减持 / 解禁 / 风险重大事项：巨潮资讯 hisAnnouncement 按关键词检索（法定披露一手公告原文，带代码与时间）。",
                    color = FinColors.Text, fontSize = 10.5.sp, lineHeight = 15.sp)
                Text("• 研判 / 策略 / 产业链：基于上述实时数据与交易所一手行情的规则推演，仅作提高决策胜率的参考，非确定性结论，需以官方原文核查。",
                    color = FinColors.Faint, fontSize = 10.sp, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun SourceGroup(g: JsonObject) {
    val accent = parseColor(g.str("color"), FinColors.Muted)
    val rows = g.arrOf("rows")
    SectionCard(accent = accent) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(g.str("name"), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Tag(g.str("badge"), accent)
        }
        Spacer(Modifier.height(8.dp))
        rows.forEach { it ->
            val r = it.asJsonObject
            Column(Modifier.padding(vertical = 7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(r.str("plat"), color = FinColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    LevelBadge(when (r.str("stat")) { "ok" -> "可直连"; "warn" -> "受限"; else -> "不接入" },
                        when (r.str("stat")) { "ok" -> FinColors.Down; "warn" -> FinColors.Gold; else -> FinColors.Faint })
                }
                Spacer(Modifier.height(3.dp))
                Text(r.str("d"), color = FinColors.Muted, fontSize = 10.5.sp, lineHeight = 15.sp)
                Spacer(Modifier.height(3.dp))
                Text(r.str("url"), color = FinColors.Blue, fontSize = 10.sp)
            }
        }
    }
}
