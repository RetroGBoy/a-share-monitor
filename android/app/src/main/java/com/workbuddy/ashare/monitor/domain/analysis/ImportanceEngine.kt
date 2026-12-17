package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FeedItem

/**
 * 内容重要性分级引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 目的：对每条动态资讯评估"值不值得打断用户推送"，按重要性分 P0–P3：
 *  - P0 紧急：触及硬性风险（减持/解禁/立案/退市/爆雷/违约等），或持仓相关的重大利空；
 *  - P1 重要：与持仓相关 + 一手法定披露 / 强方向证据；
 *  - P2 一般：非持仓的一手重大政策，或持仓相关但弱证据；
 *  - P3 低：非持仓的一般资讯。
 *
 * 分级维度：持仓关联 × 信源等级 × 事件类型 × 方向强度 × 硬风险优先。
 * 推送纪律：仅 P0/P1 触发通知；硬风险无条件优先，不被任何"利空出尽"逻辑降级。
 * 所有结论为提高决策效率的参考，非投资建议。
 */

enum class ImportanceLevel(val label: String) {
    P0("紧急"), P1("重要"), P2("一般"), P3("低")
}

data class ImportanceVerdict(
    val level: ImportanceLevel,
    val score: Int,                  // 重要性得分（越高越重要）
    val reasons: List<String>,       // 可解释理由
    val shouldNotify: Boolean,       // 是否触发系统通知
    val summary: String              // 一句话结论
)

object ImportanceEngine {

    // 硬性风险词：触及即 P0（优先于任何反常识机会逻辑）
    private val HARD_RISK = listOf(
        "减持", "清仓式", "解禁", "限售上市流通", "立案", "调查", "处罚", "警示",
        "退市", "爆雷", "违约", "冻结", "质押爆仓", "面值退市", "重大违法"
    )
    // 重大正向事件词
    private val MAJOR_POS = listOf("中标", "大单", "业绩预增", "净利润", "重大突破", "获批", "并购重组", "回购", "增持")
    // 政策类高影响词
    private val POLICY_MAJOR = listOf("降准", "降息", "LPR", "国常会", "两会", "专项债", "印花税", "注册制", "资本市场")

    /**
     * 评估一条资讯的重要性。
     * @param item 动态资讯条目
     */
    fun grade(item: FeedItem): ImportanceVerdict {
        val text = "${item.title} ${item.category}"
        val reasons = mutableListOf<String>()
        var score = 0

        // 1) 硬风险优先（最高优先级，直接 P0）
        val hardHit = HARD_RISK.filter { text.contains(it) }
        if (hardHit.isNotEmpty()) {
            reasons.add("硬风险优先：命中 ${hardHit.joinToString("、")}")
            score += 100
        }

        // 2) 持仓关联
        if (item.linked) {
            reasons.add("与持仓直接相关")
            score += 30
        } else {
            reasons.add("非持仓关联")
        }

        // 3) 信源等级
        val grade = gradeSourceOf(item.source)
        score += when (grade) {
            SourceGrade.一手法定披露 -> { reasons.add("一手法定披露信源"); 25 }
            SourceGrade.权威媒体 -> { reasons.add("权威媒体信源"); 15 }
            SourceGrade.一般资讯 -> { reasons.add("一般资讯信源"); 5 }
        }

        // 4) 事件类型/方向强度
        val majorHit = MAJOR_POS.filter { text.contains(it) }
        val policyHit = POLICY_MAJOR.filter { text.contains(it) }
        if (majorHit.isNotEmpty()) { reasons.add("重大事项(${majorHit.joinToString("、")})"); score += 15 }
        if (policyHit.isNotEmpty()) { reasons.add("重大政策(${policyHit.joinToString("、")})"); score += 15 }

        // 强方向证据（与 DecisionEngine 同词表）：|score|>=2 且一手信源。仅加分，不改变硬风险优先级。
        val strongEvidence = kotlin.math.abs(directionScore(text)) >= 2 &&
            grade == SourceGrade.一手法定披露
        if (strongEvidence) { reasons.add("强方向证据"); score += 10 }

        // 分级（硬风险无条件 P0）
        val level = when {
            hardHit.isNotEmpty() -> ImportanceLevel.P0
            item.linked && (grade == SourceGrade.一手法定披露 || majorHit.isNotEmpty()) -> ImportanceLevel.P1
            item.linked -> ImportanceLevel.P2
            grade == SourceGrade.一手法定披露 || policyHit.isNotEmpty() -> ImportanceLevel.P2
            else -> ImportanceLevel.P3
        }

        // P0 必须推送；P1 推送；P2/P3 不推送（仅进 App 内看板）
        val shouldNotify = level == ImportanceLevel.P0 || level == ImportanceLevel.P1

        val summary = when (level) {
            ImportanceLevel.P0 -> "【紧急·必推送】${item.title} —— ${reasons.first()}"
            ImportanceLevel.P1 -> "【重要·推送】持仓相关：${item.title}"
            ImportanceLevel.P2 -> "【一般·看板】${item.title}"
            ImportanceLevel.P3 -> "【低·看板】${item.title}"
        }
        return ImportanceVerdict(level, score, reasons, shouldNotify, summary)
    }

    /** 本地信源分级（与 DecisionEngine.gradeSource 同规则，避免重复暴露）。 */
    private fun gradeSourceOf(source: String): SourceGrade = when {
        source.contains("媒体渠道") || source.contains("新浪财经滚动") -> SourceGrade.一般资讯
        source.contains("巨潮") || source.contains("交易所") || source.contains("上交所") ||
            source.contains("深交所") || source.contains("法定披露") || source.contains("央行") ||
            source.contains("证监会") || source.contains("监管") || source.contains("官网") -> SourceGrade.一手法定披露
        source.contains("权威") || source.contains("新华社") || source.contains("证券时报") ||
            source.contains("上证报") || source.contains("官媒") -> SourceGrade.权威媒体
        else -> SourceGrade.一般资讯
    }
}
