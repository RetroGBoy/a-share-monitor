package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FinancialMetrics

/**
 * 观察仓建仓纪律引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 来源：对一份 2026-11-06 盘面荐股分享的真实性核验 + 真实日线回测后固化。
 * 核验与回测证据见 docs/观察仓纪律_核验与落地.md、backtest/verify_observation_position.py。
 *
 * 真实验证结论（样本：德业股份/永臻股份/浙文影业/四川黄金/光伏ETF/传媒ETF/黄金ETF）：
 *  - 荐股当日（11-06）追高买入，20 个交易日 7/7 全跌，区间 -7%~-35%：
 *    永臻股份(4连板)-34.67%、浙文影业(5连板)-34.25%、四川黄金-16.18%、
 *    光伏ETF-13.64%、传媒ETF-12.60%、黄金ETF-10.00%、德业股份-7.41%。
 *  - 等回踩（较基准回落≥10% 且收阳）再买，多数转正或大幅减亏：
 *    四川黄金+10.41%、黄金ETF+2.18%、光伏ETF+0.78%、传媒ETF+0.41%。
 *  - 结论：纪律（不追高/等回踩/控仓位）远比"选哪只票"重要，故本引擎只固化纪律，不预测涨跌、不荐股。
 *
 * 硬风险优先（与 ImportanceEngine / ContrarianSignalEngine 一致）：财报排雷"高"一票否决，
 * 绝不用"低位""业绩"把硬风险包装成观察机会。
 *
 * 诚实边界：本引擎输出的是纪律裁定与仓位上限，不是买卖建议；App 不代下单，
 * 是否执行由用户自己决定；仓位纪律只能降低本金永久损失概率，不能保证盈利。
 */

/** 建仓动作（确定性裁定）。 */
enum class WatchAction {
    AVOID,          // 一票否决：硬风险
    WAIT_PULLBACK,  // 只观察、等回踩到位再介入，禁止追高
    SMALL_PROBE,    // 可小仓试探（须用户自行执行）
    OBSERVE         // 仅观察：信息不足，不建仓
}

/** 档位：决定仓位上限与止损线。 */
enum class WatchTier(val maxPositionPct: Double, val stopLossPct: Double) {
    THEME(3.0, 5.0),    // 主题概念：≤3%、-5% 快损（浙文影业已公告"无AI短剧业务"）
    ETF(5.0, 8.0),      // 防御/行业 ETF：≤5%、规避个股财务暗雷、可分批
    GROWTH(5.0, 8.0),   // 业绩成长：≤5%、-8% 止损（业绩确认+现金流匹配）
    NONE(0.0, 8.0)      // 未确认：不建仓
}

/** 候选标的输入（全部为可核查的客观量，App 不猜测）。 */
data class WatchCandidate(
    val code: String,
    val name: String,
    val pullbackPct: Double,      // 距近期高点回撤%（≥0，越大位置越低）；需用户据实填写/由行情计算
    val limitUpStreak: Int = 0,   // 连板数（≥2 视为高位追高）
    val earningsConfirmed: Boolean = false,  // 业绩确认：营收/净利同比正增长且经营现金流匹配
    val pureTheme: Boolean = false,          // 纯题材/概念（含公司已澄清"无相关业务"）
    val isEtf: Boolean = false,              // 是否 ETF（规避个股财务暗雷）
    val landmineLevel: String = "数据不足"   // 财报排雷等级：高/中/低/数据不足
)

/** 裁定结果。 */
data class WatchVerdict(
    val code: String,
    val name: String,
    val action: WatchAction,
    val tier: WatchTier,
    val maxPositionPct: Double,
    val stopLossPct: Double,
    val reasons: List<String>,
    val caveat: String
)

object ObservationWatchlistEngine {

    private const val PULLBACK_READY = 10.0   // 回踩到位阈值：距高点回撤≥10%（真实回测验证）
    private const val LIMIT_UP_HIGH = 2        // 连板≥2 视为高位

    fun evaluate(c: WatchCandidate): WatchVerdict {
        val reasons = mutableListOf<String>()

        // 1) 硬风险一票否决：财报排雷"高"绝不包装为机会
        if (c.landmineLevel == "高") {
            reasons.add("财报排雷命中高风险（存贷双高/商誉过高/现金流连负），一票否决，不建观察仓")
            return verdict(c, WatchAction.AVOID, WatchTier.NONE, reasons)
        }

        // 2) 题材优先级最高：纯题材即使业绩未确认也按主题档，但仓位封顶 3%
        val tier = when {
            c.pureTheme -> WatchTier.THEME
            c.isEtf -> WatchTier.ETF
            c.earningsConfirmed -> WatchTier.GROWTH
            else -> WatchTier.NONE
        }

        // 3) 追高拦截：连板≥2 或距高点回撤<10%，禁止追高，只等回踩
        val chasingHigh = c.limitUpStreak >= LIMIT_UP_HIGH || c.pullbackPct < PULLBACK_READY

        when {
            tier == WatchTier.NONE -> {
                reasons.add("未获业绩确认、非 ETF、非明确题材，信息不足，仅观察不建仓")
                reasons.add("业绩确认口径：营收/净利同比正增长且经营现金流匹配（见财报排雷）")
            }
            c.pureTheme -> {
                reasons.add("纯题材/概念（含公司已澄清无相关业务），仓位封顶 ${tier.maxPositionPct.toInt()}%、-${tier.stopLossPct.toInt()}% 快损")
                if (chasingHigh) {
                    reasons.add("当前连板 ${c.limitUpStreak} 或回撤 ${fmt(c.pullbackPct)}%<${PULLBACK_READY.toInt()}%，属高位追涨，禁止介入")
                    reasons.add("历史同类：5连板浙文影业追高20日 -34.25%，等回踩后再介入可大幅减亏")
                } else {
                    reasons.add("已回撤 ${fmt(c.pullbackPct)}%≥${PULLBACK_READY.toInt()}%，回踩到位，可极小仓试探")
                }
            }
            c.isEtf -> {
                reasons.add("ETF 规避个股财务暗雷，仓位上限 ${tier.maxPositionPct.toInt()}%、可分批")
                if (chasingHigh) {
                    reasons.add("近期涨幅过大（连板 ${c.limitUpStreak}/回撤 ${fmt(c.pullbackPct)}%），仍不追高，等回踩")
                } else {
                    reasons.add("回撤 ${fmt(c.pullbackPct)}% 已到位，可分批建立观察仓")
                }
            }
            else -> { // GROWTH
                reasons.add("业绩确认（营收/净利增长+现金流匹配），成长档仓位上限 ${tier.maxPositionPct.toInt()}%、-${tier.stopLossPct.toInt()}% 止损")
                if (chasingHigh) {
                    reasons.add("当前位置偏高（回撤 ${fmt(c.pullbackPct)}%<${PULLBACK_READY.toInt()}%），先等回踩而非追高")
                } else {
                    reasons.add("回撤 ${fmt(c.pullbackPct)}% 到位，可小仓试探并预设止损")
                }
            }
        }

        val action = when {
            tier == WatchTier.NONE -> WatchAction.OBSERVE
            chasingHigh -> WatchAction.WAIT_PULLBACK
            else -> WatchAction.SMALL_PROBE
        }
        return verdict(c, action, tier, reasons)
    }

    private fun verdict(
        c: WatchCandidate,
        action: WatchAction,
        tier: WatchTier,
        reasons: List<String>
    ) = WatchVerdict(
        code = c.code, name = c.name.ifBlank { c.code },
        action = action, tier = tier,
        maxPositionPct = tier.maxPositionPct, stopLossPct = tier.stopLossPct,
        reasons = reasons,
        caveat = "本裁定为纪律约束，非买卖建议；App 不代下单，是否执行由用户自己决定。" +
            "仓位纪律只降低本金永久损失概率，不能保证盈利。请自行核对财报与公告原文。"
    )

    /**
     * 从真实日线构建"位置类"客观量：回撤%、连板数。纯函数。
     * kline 行: [date, open, low, high, close, volume, amount]，索引 4=close。
     * pullbackPct = 距近 N 日最高收盘价的回撤百分比（近高点 - 现价）/ 近高点 *100（与回测口径一致）。
     * limitUpStreak = 从最新一根往前数、单日涨幅≥9.5% 的连续根数（近似连板，创业板/科创≥19.5% 亦计）。
     */
    fun positionFromKline(kline: List<List<Any>>, window: Int = 60): PositionFacts {
        if (kline.size < 2) return PositionFacts(0.0, 0, kline.size)
        fun num(row: List<Any>, idx: Int) = (row.getOrNull(idx) as? Number)?.toDouble() ?: 0.0
        val closes = kline.map { num(it, 4) }
        val last = closes.last()
        // 用收盘价高点口径（与回测脚本一致），避免盘中长上影虚高回撤
        val hh = closes.takeLast(window).maxOrNull() ?: last
        val pullback = if (hh > 0) (hh - last) / hh * 100.0 else 0.0
        var streak = 0
        for (i in closes.size - 1 downTo 1) {
            val prev = closes[i - 1]
            if (prev > 0 && closes[i] / prev - 1 >= 0.095) streak++ else break
        }
        return PositionFacts(
            pullbackPct = Math.round(pullback * 10) / 10.0,
            limitUpStreak = streak,
            bars = kline.size
        )
    }

    /** 业绩确认：营收同比、归母净利同比均为正，且经营现金流为正（真实数据三者齐备）。 */
    fun earningsConfirmed(m: FinancialMetrics): Boolean {
        val rev = m.revenueYoyPct
        val np = m.netProfitYoyPct
        val ocf = m.operatingCashFlow
        return rev != null && np != null && ocf != null && rev > 0 && np > 0 && ocf > 0
    }

    /** 财报排雷等级 → 引擎输入字符串。高/中/低/数据不足。 */
    fun landmineLevel(landmine: LandmineVerdict): String = landmine.riskLevel

    private fun fmt(v: Double): String = String.format(java.util.Locale.CHINA, "%.1f", v)
}

/** 由真实日线计算出的位置客观量。 */
data class PositionFacts(
    val pullbackPct: Double,
    val limitUpStreak: Int,
    val bars: Int
)
