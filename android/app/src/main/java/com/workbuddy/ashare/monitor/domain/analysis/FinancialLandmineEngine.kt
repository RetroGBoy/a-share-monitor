package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FinancialMetrics

/**
 * 财报排雷引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 理论依据（详见 docs/散户生存实战体系_理论论证.md）：
 *  - 存贷双高：账上高现金 + 高有息负债违背资金成本最小化，康美药业 2018（货币资金399亿/有息负债347亿）为真实暴雷案例。
 *  - 商誉/净资产>30%：并购溢价减值直接吞噬利润，承诺期后1-2年高发（东方财富"财报排雷五个数"）。
 *  - 经营现金流连续两年为负：利润是账面数、现金流是真钱，连负说明主业不造血（康美2017/2018为-48.4亿/-31.9亿）。
 *
 * 诚实边界：排雷只降低踩雷概率、不能保证避开；须连续看3-5年并与同行对比；本引擎是结构化快筛，
 * 不替代阅读财报附注（受限资金/资金占用需读附注确认）。数据缺失不误判。
 */

enum class LandmineType { 存贷双高, 商誉过高, 现金流连负, 无 }

data class LandmineVerdict(
    val risks: List<LandmineType>,
    val riskLevel: String,            // 高 / 中 / 低 / 数据不足
    val details: List<String>,        // 每项的量化说明
    val caveat: String,
    val dataSufficient: Boolean
)

object FinancialLandmineEngine {

    private const val HIGH_CASH_RATIO = 0.50    // 货币资金/净资产 > 50% 视为"现金高"
    private const val HIGH_DEBT_RATIO = 0.50    // 有息负债/净资产 > 50% 视为"负债高"
    private const val GOODWILL_RATIO = 0.30     // 商誉/净资产 > 30%

    /** 对单期财报指标排雷。 */
    fun screen(m: FinancialMetrics): LandmineVerdict {
        val risks = mutableListOf<LandmineType>()
        val details = mutableListOf<String>()
        var sufficient = true

        val equity = m.totalEquity
        if (equity == null || equity <= 0) {
            sufficient = false
            details.add("净资产数据缺失，无法计算占比")
        } else {
            // 存贷双高：需货币资金与有息负债均可得
            if (m.monetaryFunds != null && m.interestBearingDebt != null) {
                val cashRatio = m.monetaryFunds / equity
                val debtRatio = m.interestBearingDebt / equity
                if (cashRatio > HIGH_CASH_RATIO && debtRatio > HIGH_DEBT_RATIO) {
                    risks.add(LandmineType.存贷双高)
                    details.add("存贷双高：货币资金/净资产=${(cashRatio * 100).toInt()}%，有息负债/净资产=${(debtRatio * 100).toInt()}%，违背资金成本最小化逻辑")
                }
            } else {
                sufficient = false
                details.add("货币资金或有息负债数据缺失，未评估存贷双高")
            }

            // 商誉占比
            if (m.goodwill != null) {
                val gr = m.goodwill / equity
                if (gr > GOODWILL_RATIO) {
                    risks.add(LandmineType.商誉过高)
                    details.add("商誉风险：商誉/净资产=${(gr * 100).toInt()}%（>30%），标的业绩不达预期时减值直接吞噬利润")
                }
            } else {
                sufficient = false
                details.add("商誉数据缺失，未评估商誉占比")
            }
        }

        // 经营现金流连续两年为负：需本期与上期均可得
        if (m.operatingCashFlow != null && m.prevOperatingCashFlow != null) {
            if (m.operatingCashFlow < 0 && m.prevOperatingCashFlow < 0) {
                risks.add(LandmineType.现金流连负)
                details.add("现金流连负：本期经营现金流=${fmtYi(m.operatingCashFlow)}亿、上期=${fmtYi(m.prevOperatingCashFlow)}亿，连续为负说明主业不造血")
            }
        } else {
            sufficient = false
            details.add("经营现金流数据不足（缺本期或上期），未评估连负")
        }

        val uniq = risks.distinct()
        val level = when {
            uniq.size >= 2 -> "高"
            uniq.size == 1 -> "中"
            !sufficient && uniq.isEmpty() -> "数据不足"
            else -> "低"
        }
        if (uniq.isEmpty()) details.add(0, "未发现三项结构性硬伤（不代表财务健康，需结合附注与行业判断）")

        return LandmineVerdict(
            risks = if (uniq.isEmpty()) listOf(LandmineType.无) else uniq,
            riskLevel = level,
            details = details,
            caveat = "排雷只降低踩雷概率、不能保证一定避开；须连续看3-5年并与同行业对比，" +
                "单项异常不下结论、多项共振才警惕。本结果为结构化指标快筛，不替代阅读财报附注（受限资金/资金占用需读附注确认），非投资建议。",
            dataSufficient = sufficient
        )
    }

    private fun fmtYi(v: Double): String = String.format("%.2f", v / 1e8)
}
