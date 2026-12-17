package com.workbuddy.ashare.monitor.domain.analysis

/**
 * 交易纪律自查清单（纯数据，无 Android 依赖）。
 *
 * App 无交易流水记录，无法统计真实交易频率与持仓周期，故诚实做成"行为纪律自查清单"，
 * 不做任何自动研判或伪造信号。理论依据见 docs/散户生存实战体系_理论论证.md：
 *  - 拒绝频繁交易：Barber & Lee(2000)《Trading Is Hazardous to Your Wealth》——交易最频繁散户净收益显著低于市场。
 *  - 损失厌恶（前景理论）：亏损死扛、盈利早兑现是人性强点，需纪律对抗。
 */

data class DisciplineItem(
    val title: String,
    val rule: String,
    val basis: String
)

object TradingDiscipline {

    /** 诚实声明：这是自查清单，非自动研判；App 无交易流水。 */
    const val disclaimer = "以下为交易纪律自查清单，非自动研判信号。本 App 不记录你的交易流水，" +
        "无法统计真实交易频率与持仓周期，请据实自我检查并遵守纪律。"

    fun checklist(): List<DisciplineItem> = listOf(
        DisciplineItem(
            "单票仓位 ≤20%",
            "任一持仓市值不超过总资金 20%，避免单一黑天鹅导致本金永久损失。",
            "分散化( Markovitz 1952 ) + 凯利公式：单一重仓放大非对称风险"
        ),
        DisciplineItem(
            "止损铁律 -5%~-8%",
            "买入前先设止损线，触发即无脑执行，绝不因'再等等'而拖延。",
            "前景理论损失厌恶：拖延止损源于不愿承认亏损，纪律用于对抗行为偏差"
        ),
        DisciplineItem(
            "拒绝补仓摊平",
            "亏损持仓不得向下补仓摊低成本——那是在无新信息时加倍下注于错误判断。",
            "补仓摊平是散户最大亏损来源；理性决策要求依据新证据而非摊平心理"
        ),
        DisciplineItem(
            "拒绝频繁交易",
            "一年只抓 1-2 次高确定性机会；每天追热点只会反复被手续费与价差磨损。",
            "Barber & Lee(2000)：交易最频繁的散户净收益显著低于市场"
        ),
        DisciplineItem(
            "耐心持仓 / 耐得住寂寞",
            "主力用长期横盘与阴跌洗盘逼你交出筹码；未跌破关键位（如箱体下沿）就耐心持有。",
            "反转与洗盘理论：关键位未破前，离场多是被情绪驱动的追涨杀跌"
        )
    )
}
