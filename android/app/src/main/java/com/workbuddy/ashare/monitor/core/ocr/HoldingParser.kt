package com.workbuddy.ashare.monitor.core.ocr

import com.workbuddy.ashare.monitor.core.model.Holding
import com.workbuddy.ashare.monitor.core.util.Format

/**
 * 券商持仓截图 OCR 文本 -> 结构化持仓（纯逻辑，无 Android 依赖，便于 JVM 单测）。
 *
 * 设计要点：
 *  - OCR 只负责「读出文字」；把文字解析成代码/名称/数量/成本 fully 在此完成。
 *  - 解析器保守：只接受合法 A 股 6 位代码前缀，宁可漏掉也不误认（避免把日期/涨跌幅当代码）。
 *  - 数量/成本优先按关键字（股/成本/均价）定位，其次按列顺序与是否带小数点推断。
 *  - 解析结果带 source=ocr，界面仍允许用户逐条校正后入库，绝不盲目信任 OCR。
 */

/**
 * 合法证券代码前缀（股票 + 场内基金）：
 *  股票：沪主板60/科创68/深主板00/创业30/北交83|87|43/B股90|20
 *  场内基金：沪ETF 50|51|56|58 / 深ETF|LOF 15|16
 */
private val VALID_PREFIXES = listOf(
    "60", "68", "00", "30", "83", "87", "43", "92", "90", "20",
    "50", "51", "56", "58", "15", "16"
)

/** 场内基金代码前缀（用于分类与行情路由）。 */
private val FUND_PREFIXES = listOf("50", "51", "56", "58", "15", "16")

/** 判定为场内基金代码。 */
fun isFundCode(code: String): Boolean =
    code.length == 6 && FUND_PREFIXES.any { code.startsWith(it) }

private val CODE_RE = Regex("""(?<!\d)(\d{6})(?!\d)""")
private val CN_RE = Regex("""[\u4e00-\u9fa5]{2,8}""")
private val NUM_RE = Regex("""-?\d+(?:\.\d+)?""")

/** 全角 -> 半角，统一空白，便于正则匹配。 */
fun normalizeOcrText(raw: String): String {
    val sb = StringBuilder()
    for (ch in raw) {
        val c = when {
            ch in '\uFF01'..'\uFF5E' -> (ch.code - 0xFEE0).toChar()
            ch == '\u3000' -> ' '
            else -> ch
        }
        sb.append(c)
    }
    return sb.toString().replace("\t", " ")
}

/** 合法 A 股代码判定。 */
fun isAShareCode(code: String): Boolean =
    code.length == 6 && code.all { it.isDigit() } && VALID_PREFIXES.any { code.startsWith(it) }

/** 在代码附近窗口找中文名称（优先代码左侧，其次右侧）。 */
private fun findName(line: String, codeIdx: Int, codeLen: Int): String {
    val left = line.substring(0, codeIdx)
    val right = line.substring(codeIdx + codeLen)
    CN_RE.findAll(left).lastOrNull()?.value?.let { if (it != "股" && it != "成本") return it }
    CN_RE.findAll(right).firstOrNull()?.value?.let { if (it != "股" && it != "成本") return it }
    return ""
}

/**
 * 主解析：从 OCR 文本中提取持仓列表。
 * 同一代码多行时合并信息并按代码去重。
 */
fun parseHoldingsFromText(raw: String): List<Holding> {
    val text = normalizeOcrText(raw)
    val found = LinkedHashMap<String, Holding>()

    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    for (i in lines.indices) {
        val line = lines[i]
        for (m in CODE_RE.findAll(line)) {
            val code = m.value
            if (!isAShareCode(code)) continue
            val name = findName(line, m.range.first, code.length)

            // 合并当前行 + 下一行（券商截图常把数量/成本放在同一行，个别换行）
            val pool = StringBuilder(line)
            if (i + 1 < lines.size && CODE_RE !in lines[i + 1]) pool.append(' ').append(lines[i + 1])

            var qty = 0.0
            var cost = 0.0

            // token 级收集：排除股票代码 token 本身（否则 300750 会被当成数量）
            val allNums = NUM_RE.findAll(pool.toString())
                .filter { it.value != code }
                .map { it.value to (it.value.toDoubleOrNull() ?: 0.0) }
                .toList()
            val numValues = allNums.map { it.second }

            // 关键字定位：持仓/数量/股 后最近的数字；成本/均价 后最近的数字（跳过代码 token）
            val qtyKeyIdx = maxOf(pool.indexOf("持仓"), pool.indexOf("数量"), pool.indexOf("股数"))
            val costKeyIdx = maxOf(pool.indexOf("成本"), pool.indexOf("均价"))
            fun firstNumAfter(keyIdx: Int): Double? =
                if (keyIdx < 0) null else NUM_RE.findAll(pool.substring(keyIdx))
                    .firstOrNull { it.value != code }?.value?.toDoubleOrNull()

            firstNumAfter(qtyKeyIdx)?.let { if (it > 0) qty = it }
            firstNumAfter(costKeyIdx)?.let { if (it > 0) cost = it }

            // 列顺序兜底：整数视为数量、带小数（或次小值）视为成本
            val candidates = numValues.filter { it > 0 && it < 100_000_000 }
            if (qty <= 0.0) qty = candidates.firstOrNull { it % 1.0 == 0.0 && it < 10_000_000 } ?: 0.0
            if (cost <= 0.0) cost = candidates.firstOrNull { it != qty && it < 100_000 } ?: 0.0

            val prev = found[code]
            val merged = Holding(
                code = code,
                name = name.ifEmpty { prev?.name.orEmpty() },
                qty = if (qty > 0) qty else prev?.qty ?: 0.0,
                cost = if (cost > 0) cost else prev?.cost ?: 0.0,
                source = "ocr",
                addedAt = Format.nowStamp()
            )
            found[code] = merged
        }
    }
    return found.values.toList()
}

/** 从整段文本中识别所有合法代码（去重，保序）。 */
fun extractCodes(raw: String): List<String> {
    val text = normalizeOcrText(raw)
    val seen = LinkedHashSet<String>()
    for (m in CODE_RE.findAll(text)) if (isAShareCode(m.value)) seen += m.value
    return seen.toList()
}
