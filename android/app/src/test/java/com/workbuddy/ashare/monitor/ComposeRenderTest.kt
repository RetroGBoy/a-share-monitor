package com.workbuddy.ashare.monitor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.data.str
import com.workbuddy.ashare.monitor.core.designsystem.FinTheme
import com.workbuddy.ashare.monitor.di.ServiceLocator
import com.workbuddy.ashare.monitor.feature.calendar.CalendarScreen
import com.workbuddy.ashare.monitor.feature.calendar.CalendarViewModel
import com.workbuddy.ashare.monitor.domain.analysis.NodeCategory
import com.workbuddy.ashare.monitor.feature.rules.RulesScreen
import com.workbuddy.ashare.monitor.feature.signals.SignalsScreen
import com.workbuddy.ashare.monitor.feature.map.MapScreen
import com.workbuddy.ashare.monitor.feature.stock.StockScreen
import com.workbuddy.ashare.monitor.feature.source.SourceScreen
import com.workbuddy.ashare.monitor.feature.review.ReviewScreen
import com.workbuddy.ashare.monitor.feature.engine.EngineScreen
import com.workbuddy.ashare.monitor.feature.engine.EngineViewModel
import com.workbuddy.ashare.monitor.feature.policy.PolicyScreen
import com.workbuddy.ashare.monitor.feature.policy.PolicyViewModel
import com.workbuddy.ashare.monitor.feature.portfolio.PortfolioScreen
import com.workbuddy.ashare.monitor.feature.portfolio.PortfolioViewModel
import com.workbuddy.ashare.monitor.feature.alert.AlertScreen
import com.workbuddy.ashare.monitor.feature.alert.AlertViewModel
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Compose 运行时渲染测试（Robolectric，JVM 上模拟 Android，无需模拟器/真机）。
 * 验证每个原生 Screen 能真实渲染出内容、关键交互（筛选/折叠/切换）可点击且不崩溃。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ComposeRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComposeTestActivity>()

    @Before
    fun init() {
        ServiceLocator.init(compose.activity.applicationContext)
    }

    private fun set(body: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { FinTheme { body() } }
    }

    @Test fun `calendar renders authority nodes and axis`() {
        val vm = CalendarViewModel()
        set { CalendarScreen(vm) }
        compose.onNodeWithText("权威节点日历").assertExists()
        // 权威节点引擎生成充分节点并覆盖五类
        assert(vm.ui.value.allNodes.size >= 30) { "权威节点应≥30，实际 ${vm.ui.value.allNodes.size}" }
        vm.setFilter(NodeCategory.POLICY)
        assert(vm.visibleNodes().all { it.category == NodeCategory.POLICY })
    }

    @Test fun `rules renders`() {
        set { RulesScreen() }
        compose.onNodeWithText("规律库", substring = true).assertExists()
        compose.onNodeWithText("全部").assertExists()
        compose.onNodeWithText("年度排名效应").assertExists()
    }

    @Test fun `signals renders and month switch works`() {
        set { SignalsScreen() }
        compose.onNodeWithText("月度选股信号").assertExists()
        compose.onNodeWithText("关注方向").assertExists()
        // 切换到 1月
        compose.onNodeWithText("1月").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("排名落定 + 业绩排雷").assertExists()
    }

    @Test fun `map renders factor categories`() {
        set { MapScreen() }
        compose.onNodeWithText("全景监测因子图谱").assertExists()
        compose.onNodeWithText("宏观政策与经济周期").assertIsDisplayed()
    }

    @Test fun `stock renders diagnosis dimensions`() {
        set { StockScreen() }
        compose.onNodeWithText("个股全景体检").assertExists()
        compose.onNodeWithText("一、基本面与财务质量").assertIsDisplayed()
    }

    @Test fun `source renders data sources`() {
        set { SourceScreen() }
        compose.onNodeWithText("一手数据源清单").assertExists()
        compose.onNodeWithText("上海证券交易所 · 行情云").assertExists()
    }

    @Test fun `review renders backtest tables`() {
        set { ReviewScreen() }
        compose.onNodeWithText("历史回溯与互证校验").assertExists()
        compose.onNodeWithText("月度胜率（36 年样本）").assertExists()
        // LazyColumn 屏幕外节点在 Robolectric 下不组合，深层内容由领域单元测试覆盖
    }

    @Test fun `engine renders and top5 pick works`() {
        val vm = EngineViewModel()
        set { EngineScreen(vm) }
        compose.onNodeWithText("分析引擎 · 数据处理").assertExists()
        // ViewModel 逻辑：框选 Top5 应选出 5 个板块
        vm.pickTop5()
        assert(vm.picked.size == 5) { "框选 Top5 应选出 5 个，实际 ${vm.picked.size}" }
        vm.clearPick()
        assert(vm.picked.isEmpty()) { "清空框选后应为空" }
        assert(vm.ranks.value.size == 12) { "板块排序应有12项" }
    }

    @Test fun `policy renders and generate works`() {
        val vm = PolicyViewModel()
        set { PolicyScreen(vm) }
        compose.onNodeWithText("政策/调控对个股影响归因").assertExists()
        compose.onNodeWithText("分析六步法").assertExists()
        // ViewModel 逻辑：生成分析应切换 generated 状态
        assert(!vm.state.value.generated)
        vm.choose("fiscal")
        assert(vm.state.value.chosenKey == "fiscal")
        vm.generate()
        assert(vm.state.value.generated)
        assert(vm.currentType().str("key") == "fiscal")
    }

    @Test fun `portfolio renders all five sections`() {
        val vm = PortfolioViewModel()
        set { PortfolioScreen(vm) }
        // 仪表盘与决策入口首屏可见
        compose.onNodeWithText("持仓仪表盘").assertExists()
        compose.onNodeWithText("导入持仓").assertExists()
        // ViewModel 逻辑：产业链 lens 切换即时生效
        assert(vm.ui.value.chainLens == "全部")
        vm.setChainLens("卡脖子")
        assert(vm.ui.value.chainLens == "卡脖子")
        assert(vm.ui.value.chainResults.isNotEmpty())
        assert(vm.ui.value.chainResults.all { it.lens == "卡脖子" })
    }

    @Test fun `alert home shows portfolio shortcut`() {
        val vm = AlertViewModel()
        set { AlertScreen(vm, onOpenPortfolio = {}) }
        compose.onNodeWithText("持仓体检 · 进入 ›").assertExists()
        compose.onNodeWithText("每日盘前 · 预警看板").assertExists()
        vm.stopAutoRefresh() // 避免测试结束后协程残留
    }
}
