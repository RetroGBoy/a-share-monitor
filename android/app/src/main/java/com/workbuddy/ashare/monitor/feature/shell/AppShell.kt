package com.workbuddy.ashare.monitor.feature.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.workbuddy.ashare.monitor.core.designsystem.FinColors
import com.workbuddy.ashare.monitor.core.designsystem.SectionTitle
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.feature.alert.AlertScreen
import com.workbuddy.ashare.monitor.feature.alert.AlertViewModel
import com.workbuddy.ashare.monitor.feature.strategy.StrategyScreen
import com.workbuddy.ashare.monitor.feature.strategy.StrategyViewModel
import com.workbuddy.ashare.monitor.feature.system.SystemScreen
import com.workbuddy.ashare.monitor.feature.system.SystemViewModel
import com.workbuddy.ashare.monitor.feature.calendar.CalendarScreen
import com.workbuddy.ashare.monitor.feature.calendar.CalendarViewModel
import com.workbuddy.ashare.monitor.feature.rules.RulesScreen
import com.workbuddy.ashare.monitor.feature.signals.SignalsScreen
import com.workbuddy.ashare.monitor.feature.scenario.ScenarioScreen
import com.workbuddy.ashare.monitor.feature.scenario.ScenarioViewModel
import com.workbuddy.ashare.monitor.feature.map.MapScreen
import com.workbuddy.ashare.monitor.feature.stock.StockScreen
import com.workbuddy.ashare.monitor.feature.source.SourceScreen
import com.workbuddy.ashare.monitor.feature.engine.EngineScreen
import com.workbuddy.ashare.monitor.feature.engine.EngineViewModel
import com.workbuddy.ashare.monitor.feature.review.ReviewScreen
import com.workbuddy.ashare.monitor.feature.policy.PolicyScreen
import com.workbuddy.ashare.monitor.feature.policy.PolicyViewModel
import com.workbuddy.ashare.monitor.feature.portfolio.PortfolioScreen
import com.workbuddy.ashare.monitor.feature.portfolio.PortfolioViewModel

/** 全部 13 个模块的统一导航目标。 */
enum class Dest(val route: String, val label: String, val icon: ImageVector, val desc: String) {
    Alert("alert", "预警看板", Icons.Filled.Dashboard, "一手行情与事件预警"),
    Portfolio("portfolio", "持仓体检", Icons.Filled.AccountBalanceWallet, "截图导入·一手行情·影响分析"),
    Calendar("cal", "财经日历", Icons.Filled.CalendarMonth, "季节窗口与确定性事件"),
    Strategy("strategy", "实时策略", Icons.Filled.TrendingUp, "五维打分与个性化适配"),
    Rules("rules", "规律库", Icons.Filled.LibraryBooks, "跨年/春季规律与边界"),
    Signals("sig", "选股信号", Icons.Filled.Lightbulb, "月度关注/回避与仓位"),
    Scenario("scenario", "情境预警", Icons.Filled.NotificationsActive, "数据指纹实时匹配"),
    Engine("engine", "分析引擎", Icons.Filled.Analytics, "数据处理/周期/板块打分"),
    Review("review", "回溯校验", Icons.Filled.FactCheck, "历史胜率与样本外检验"),
    Policy("policy", "政策归因", Icons.Filled.Gavel, "政策对个股影响六步法"),
    Stock("stock", "个股诊断", Icons.Filled.Search, "个股八维全景体检"),
    Map("map", "全景监测", Icons.Filled.Public, "全市场监测因子图谱"),
    Source("source", "数据源", Icons.Filled.Storage, "一手源清单与可达性"),
    System("system", "系统中心", Icons.Filled.Settings, "设备/网络/OTA升级")
}

private val MAIN_TABS = listOf(Dest.Alert, Dest.Portfolio, Dest.Calendar, Dest.Strategy, Dest.Engine, Dest.System)
private val MORE_GRID = Dest.entries.filter { it !in MAIN_TABS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppShell() {
    var current by remember { mutableStateOf("alert") }
    var moreOpen by remember { mutableStateOf(false) }
    val dest = Dest.entries.first { it.route == current }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(dest.label, color = FinColors.Text, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                        Text("行情仪表盘 · 决策树 · 交易所一手数据", color = FinColors.Muted, fontSize = 10.sp)
                    }
                },
                navigationIcon = {
                    if (moreOpen) {
                        IconButton(onClick = { moreOpen = false }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = FinColors.Gold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = FinColors.Surface)
            )
        },
        bottomBar = {
            NavigationBar(containerColor = FinColors.Surface, tonalElevation = 0.dp) {
                MAIN_TABS.forEach { d ->
                    NavigationBarItem(
                        selected = !moreOpen && current == d.route,
                        onClick = { moreOpen = false; current = d.route },
                        icon = { Icon(d.icon, contentDescription = d.label) },
                        label = { Text(d.label, fontSize = 10.sp) },
                        colors = navColors()
                    )
                }
                NavigationBarItem(
                    selected = moreOpen,
                    onClick = { moreOpen = true },
                    icon = { Icon(Icons.Filled.MoreHoriz, contentDescription = "更多") },
                    label = { Text("更多", fontSize = 10.sp) },
                    colors = navColors()
                )
            }
        },
        containerColor = FinColors.Bg
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(FinColors.Bg, Color(0xFF0C1526), FinColors.Bg)
            )
        )) {
            if (moreOpen) {
                MoreHub(onPick = { current = it.route; moreOpen = false })
            } else {
                when (current) {
                    "alert" -> { val vm: AlertViewModel = viewModel(); AlertScreen(vm, onOpenPortfolio = { current = "portfolio" }) }
                    "portfolio" -> { val vm: PortfolioViewModel = viewModel(); PortfolioScreen(vm) }
                    "strategy" -> { val vm: StrategyViewModel = viewModel(); StrategyScreen(vm) }
                    "system" -> { val vm: SystemViewModel = viewModel(); SystemScreen(vm) }
                    "cal" -> { val vm: CalendarViewModel = viewModel(); CalendarScreen(vm) }
                    "rules" -> RulesScreen()
                    "sig" -> SignalsScreen()
                    "scenario" -> { val vm: ScenarioViewModel = viewModel { ScenarioViewModel(ServiceLocator.prefs()) }; ScenarioScreen(vm) }
                    "engine" -> { val vm: EngineViewModel = viewModel(); EngineScreen(vm) }
                    "review" -> ReviewScreen()
                    "policy" -> { val vm: PolicyViewModel = viewModel(); PolicyScreen(vm) }
                    "map" -> MapScreen()
                    "stock" -> StockScreen()
                    "source" -> SourceScreen()
                    else -> { val vm: CalendarViewModel = viewModel(); CalendarScreen(vm) }
                }
            }
        }
    }
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = FinColors.Gold, selectedTextColor = FinColors.Gold,
    unselectedIconColor = FinColors.Faint, unselectedTextColor = FinColors.Faint,
    indicatorColor = FinColors.Surface2
)

/** 更多模块入口：网格列出全部非主Tab模块。 */
@Composable
private fun MoreHub(onPick: (Dest) -> Unit) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        SectionTitle("全部模块（${MORE_GRID.size}）", FinColors.Gold)
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(MORE_GRID) { d ->
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp))
                        .background(FinColors.Surface)
                        .border(1.dp, FinColors.Line, RoundedCornerShape(12.dp))
                        .clickable { onPick(d) }
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(FinColors.Gold.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(d.icon, contentDescription = d.label, tint = FinColors.Gold, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(d.label, color = FinColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(d.desc, color = FinColors.Muted, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                }
            }
        }
    }
}
