package com.workbuddy.ashare.monitor.domain.indicator

import com.workbuddy.ashare.monitor.core.model.StylePref
import com.workbuddy.ashare.monitor.core.model.StrategyIndicators
import com.workbuddy.ashare.monitor.core.util.Format
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 指标计算（忠实移植 computeIndicators）。
 * kline 每行: [date, open, high, low, close, volume, amount, ...]
 * 索引: 0=date 1=open 2=high 3=low 4=close 5=volume 6=amount
 */
object Indicators {
    fun compute(kline: List<List<Any>>): StrategyIndicators? {
        if (kline.size < 61) return null
        fun num(row: List<Any>, idx: Int) = (row.getOrNull(idx) as? Number)?.toDouble() ?: 0.0
        val closes = kline.map { num(it, 4) }
        val highs = kline.map { num(it, 3) }
        val lows = kline.map { num(it, 2) }
        val amts = kline.map { num(it, 6) }
        val n = closes.size
        val last = closes[n - 1]

        fun ma(p: Int) = closes.takeLast(p).sum() / p
        val ma5 = ma(5); val ma20 = ma(20); val ma60 = ma(60)
        val r5 = (last / closes[n - 6] - 1) * 100
        val r20 = (last / closes[n - 21] - 1) * 100
        val volRatio = amts[n - 1] / (amts.subList(n - 21, n - 1).sum() / 20)
        val w = 60
        val hh = highs.takeLast(w).maxOrNull() ?: last
        val ll = lows.takeLast(w).minOrNull() ?: last
        val pos60 = if (hh > ll) (last - ll) / (hh - ll) * 100 else 50.0
        var trSum = 0.0
        for (i in n - 20 until n) {
            trSum += maxOf(highs[i] - lows[i], abs(highs[i] - closes[i - 1]), abs(lows[i] - closes[i - 1]))
        }
        val atrPct = trSum / 20 / last * 100
        val dateRaw = kline[n - 1][0].toString().replace(".0", "")

        return StrategyIndicators(
            asOf = "${Format.klineDate(dateRaw)} 收盘 · 上交所一手",
            price = round(last, 2),
            ma5 = round(ma5, 1), ma20 = round(ma20, 1), ma60 = round(ma60, 1),
            aboveMA20 = last > ma20, aboveMA60 = last > ma60,
            maBull = ma5 > ma20 && ma20 > ma60, maBear = ma5 < ma20 && ma20 < ma60,
            r5 = round(r5, 2), r20 = round(r20, 2),
            volRatio = round(volRatio, 2), pos60 = round(pos60, 0), atrPct = round(atrPct, 2),
            series = closes.takeLast(30).map { round(it, 1) },
            live = true
        )
    }

    private fun round(v: Double, digits: Int): Double {
        val p = Math.pow(10.0, digits.toDouble())
        return Math.round(v * p) / p
    }

    /** 从多指数日线计算成长/价值风格差。 */
    fun styleFrom(styleKlines: Map<String, List<List<Any>>?>): StylePref {
        fun ret20(kl: List<List<Any>>?): Double {
            if (kl == null || kl.size < 21) return 0.0
            fun c(row: List<Any>) = (row.getOrNull(4) as? Number)?.toDouble() ?: 0.0
            val last = c(kl.last()); val prev = c(kl[kl.size - 21])
            if (prev == 0.0) return 0.0
            return round((last / prev - 1) * 100, 2)
        }
        val growth = (ret20(styleKlines["000688"]) + ret20(styleKlines["000852"])) / 2
        val value = (ret20(styleKlines["000016"]) + ret20(styleKlines["000300"])) / 2
        return StylePref(round(growth, 2), round(value, 2), round(growth - value, 2))
    }
}
