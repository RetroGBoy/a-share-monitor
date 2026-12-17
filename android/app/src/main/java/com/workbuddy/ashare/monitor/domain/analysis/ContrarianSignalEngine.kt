package com.workbuddy.ashare.monitor.domain.analysis

import com.workbuddy.ashare.monitor.core.model.FeedItem

/**
 * 反常识投资信号引擎（纯逻辑，无 Android/网络依赖）。
 *
 * 理论基础（详见 docs/反常识投资信号_理论论证.md）：
 *  - Berkman et al.(2009) "Sell on the News"（JFE）+ Miller 假说：传闻期意见分歧最大→价格高估→
 *    公告落地分歧消失→价格回落，即"利好出尽是利空"。
 *  - Ball & Brown(1968)/Bernard & Thomas(1989) PEAD/SUE：决定公告后方向的是"预期差"而非消息好坏，
 *    即"利空若好于预期反而上涨"。
 *  - De Bondt & Thaler(1985/1987) 过度反应→反转：情绪单边、放量是反转的温床。
 *
 * 触发纪律（缺一不可，杜绝误用）：
 *  C1 字面方向强（DecisionEngine 判正面/负面且证据充分）
 *  C2 预期已充分发酵（priorRumored 或文本含"此前已预计/普遍预计/多次炒作/预期内"）
 *  C3 消息正式落地（officialDisclosure，区别于传闻阶段）
 *  C4 情绪单边或放量（volumeSpike 或文本含"涨停/连板/天量/放量"）
 *  + 利空出尽机会额外门槛：必须出现"好于预期/降幅收窄"等 surprise 证据（A股卖空约束下门槛更高）。
 *  + 硬风险（立案/调查/退市/爆雷/处罚）绝不包装成"利空出尽机会"，硬风险优先。
 *
 * 立场：所有输出为概率倾向的"风险/机会提示"，附证伪边界，非确定性投资结论。
 */

enum class ContrarianType { 利好兑现风险, 利空出尽机会, 无 }

data class ContrarianVerdict(
    val triggered: Boolean,
    val type: ContrarianType,
    val impliedDirection: String,     // 操作倾向（警惕/关注）
    val theoryBasis: String,          // 理论依据标签
    val condition: String,            // 触发条件说明
    val caveat: String,              // 证伪边界（必含"非确定性/概率/参考"）
    val strength: String,            // 证据强度
    val missingConditions: List<String> = emptyList()
)

object ContrarianSignalEngine {

    // 硬风险词：一旦出现，禁止输出"利空出尽机会"
    private val HARD_RISK = listOf("立案", "调查", "处罚", "退市", "爆雷", "违约", "面值退市", "重大违法", "警示函")

    // C2 预期已充分发酵
    private val PRICED_IN = listOf("此前", "已普遍预计", "已充分预计", "市场普遍", "预期内", "多次炒作", "早有传闻", "反复炒作", "此前预计")
    // C4 情绪单边/放量
    private val FEVER = listOf("涨停", "连板", "天量", "放量", "爆炒", "一致性看多", "融资余额新高", "巨量", "热搜")
    // 利空出尽的额外 surprise 证据
    private val BETTER_THAN_FEARED = listOf("好于预期", "好于此前预期", "好于市场预期", "优于预期", "降幅收窄", "幅度好于", "亏损收窄", "没有想象中差", "好于 feared", "降幅明显收窄")

    /**
     * 评估反常识信号。
     * @param item 资讯条目
     * @param decision DecisionEngine 的方向研判
     * @param priorRumored 该事件此前是否已被市场充分传闻/预期（外部结构信号）
     * @param officialDisclosure 是否为正式法定披露（vs 传闻阶段）
     * @param volumeSpike 是否伴随放量/情绪单边（外部量能信号）
     */
    fun evaluate(
        item: FeedItem,
        decision: DecisionVerdict,
        priorRumored: Boolean,
        officialDisclosure: Boolean,
        volumeSpike: Boolean
    ): ContrarianVerdict {
        val text = "${item.title} ${item.category}"

        val caveat = "该信号为概率倾向而非确定性结论，须结合当期大盘量能与政策环境复核；" +
            "反转效应存在时间窗口且历史规律不必然重演，仅供提高胜率参考，不构成投资建议。"

        // 硬风险优先：绝不把立案/退市等包装成"利空出尽机会"
        if (HARD_RISK.any { text.contains(it) }) {
            return ContrarianVerdict(
                triggered = false, type = ContrarianType.无,
                impliedDirection = "硬风险优先，按减持/退市等风险规则减仓，不博弈反转",
                theoryBasis = "硬性风险披露不适用反常识博弈（信息不对称+流动性风险）",
                condition = "命中硬风险词，反转逻辑让位于风险控制",
                caveat = "硬风险可能导致本金永久损失，非概率博弈范畴。",
                strength = "—",
                missingConditions = listOf("硬风险词命中，禁止输出利空出尽机会")
            )
        }

        val missing = mutableListOf<String>()

        // C1 字面方向强：需一手信源 + |directionScore|>=2（与 DecisionEngine 同词表）。
        // 仅方向明确但证据弱（如一般资讯的传闻）不构成"出尽"前提，避免误伤未被 price-in 的真消息。
        val strongEvidence = kotlin.math.abs(directionScore(text)) >= 2 &&
            gradeSource(item.source) == SourceGrade.一手法定披露
        val c1 = decision.direction != Direction.分化 && strongEvidence
        if (!c1) missing.add("字面证据不够强（需一手信源+强方向证据），无出尽前提")

        // C2 预期已充分发酵
        val c2 = priorRumored || PRICED_IN.any { text.contains(it) }
        if (!c2) missing.add("缺乏「已被充分预期」证据，可能是未 price-in 的真消息")

        // C3 正式落地
        val c3 = officialDisclosure
        if (!c3) missing.add("尚未正式落地（仍处传闻/预期阶段）")

        // C4 情绪单边/放量
        val c4 = volumeSpike || FEVER.any { text.contains(it) }
        if (!c4) missing.add("无量能/情绪单边迹象，分歧未必收敛")

        if (!(c1 && c2 && c3 && c4)) {
            return ContrarianVerdict(
                triggered = false, type = ContrarianType.无,
                impliedDirection = "按字面方向常规处理，不触发反常识信号",
                theoryBasis = "反常识信号需 C1+C2+C3+C4 同时成立（Sell on the News / 预期差 / 过度反应反转）",
                condition = "条件未全部满足",
                caveat = caveat, strength = "不足",
                missingConditions = missing
            )
        }

        // 四条件齐备，按字面方向生成反转信号
        return when (decision.direction) {
            Direction.正面 -> ContrarianVerdict(
                triggered = true, type = ContrarianType.利好兑现风险,
                impliedDirection = "警惕冲高回落，不追高、可逢高减仓兑现部分浮盈",
                theoryBasis = "Berkman et al.(2009) Sell on the News + Miller 假说：利好落地、分歧收敛，新增买盘有限",
                condition = "强利好 + 已充分预期 + 正式落地 + 放量/情绪单边（C1-C4齐备）",
                caveat = caveat, strength = "中高"
            )
            Direction.负面 -> {
                // 利空出尽门槛更高：必须出现"好于预期/降幅收窄"的 surprise 证据
                val surprise = BETTER_THAN_FEARED.any { text.contains(it) }
                if (!surprise) {
                    ContrarianVerdict(
                        triggered = false, type = ContrarianType.无,
                        impliedDirection = "按字面利空常规处理，不触发利空出尽机会",
                        theoryBasis = "PEAD/SUE：利空出尽需要「实际好于预期」的 surprise 证据",
                        condition = "四条件齐备但缺 surprise 证据",
                        caveat = caveat, strength = "不足",
                        missingConditions = listOf("缺「好于预期/降幅收窄」的预期差证据（A股卖空约束下门槛更高）")
                    )
                } else {
                    ContrarianVerdict(
                        triggered = true, type = ContrarianType.利空出尽机会,
                        impliedDirection = "关注超跌修复机会，小仓位试探并严格止损，严禁重仓博弈",
                        theoryBasis = "PEAD/SUE + 过度反应反转：坏消息落地但好于预期，预期差驱动修复",
                        condition = "强利空 + 已充分预期 + 正式落地 + 放量 + 好于预期的 surprise（C1-C4+额外门槛）",
                        caveat = caveat, strength = "中（A股卖空约束下需更谨慎）"
                    )
                }
            }
            Direction.分化 -> ContrarianVerdict(
                triggered = false, type = ContrarianType.无,
                impliedDirection = "分化事件不触发反转", theoryBasis = "—",
                condition = "字面方向分化", caveat = caveat, strength = "不足",
                missingConditions = missing
            )
        }
    }
}
