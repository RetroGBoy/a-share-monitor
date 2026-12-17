package com.workbuddy.ashare.monitor.core.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.workbuddy.ashare.monitor.core.model.FinancialMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * 东方财富财报数据接口（第三方真实财务数据，非交易所一手）。
 * 实测可用（2026-12-17）：主要指标 RPT_F10_FINANCE_MAINFINADATA、资产负债表 RPT_F10_FINANCE_GBALANCE。
 * 解析函数为纯函数（无 Android/网络依赖），便于 JVM 单测；抓取失败返回 null，绝不编造数据。
 */
object FinancialReportApi {
    const val SOURCE = "东方财富财报（第三方真实财务数据，非交易所一手）"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
    private val gson = Gson()

    /** 6位代码 -> 东方财富 SECUCODE（沪市 .SH，深/北 .SZ/.BJ）。 */
    fun toSecucode(code: String): String = when {
        code.startsWith("60") || code.startsWith("68") || code.startsWith("9") ||
            code.startsWith("50") || code.startsWith("51") -> "$code.SH"
        code.startsWith("8") || code.startsWith("4") || code.startsWith("92") -> "$code.BJ"
        else -> "$code.SZ"
    }

    /** 主要指标接口 URL（含 reportName 与 code）。 */
    fun mainUrl(secucode: String): String =
        "https://datacenter.eastmoney.com/securities/api/data/v1/get?" +
            "reportName=RPT_F10_FINANCE_MAINFINADATA&columns=ALL" +
            "&filter=(SECUCODE%3D%22${URLEncoder.encode(secucode, "UTF-8")}%22)" +
            "&pageNumber=1&pageSize=6&sortColumns=REPORT_DATE&sortTypes=-1&source=HSF10&client=PC"

    /** 资产负债表接口 URL。 */
    fun balanceUrl(secucode: String): String =
        "https://datacenter.eastmoney.com/securities/api/data/v1/get?" +
            "reportName=RPT_F10_FINANCE_GBALANCE&columns=ALL" +
            "&filter=(SECUCODE%3D%22${URLEncoder.encode(secucode, "UTF-8")}%22)" +
            "&pageNumber=1&pageSize=6&sortColumns=REPORT_DATE&sortTypes=-1&source=HSF10&client=PC"

    private fun firstRow(json: String): JsonObject? = try {
        val root = gson.fromJson(json, JsonObject::class.java) ?: return null
        val arr = root.getAsJsonObject("result")?.getAsJsonArray("data") ?: return null
        if (arr.size() == 0) null else arr[0].asJsonObject
    } catch (e: Exception) {
        null
    }

    private fun JsonObject.dNum(key: String): Double? =
        this.get(key)?.takeUnless { it.isJsonNull }?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.asNumber?.toDouble()

    private fun JsonObject.dStr(key: String): Double? =
        this.get(key)?.takeUnless { it.isJsonNull }?.asString?.toDoubleOrNull()

    private fun JsonObject.str(key: String): String =
        this.get(key)?.takeUnless { it.isJsonNull }?.asString ?: ""

    /** 解析主要指标：现金流、资产负债率等。 */
    fun parseMain(json: String): FinancialMetrics? {
        val r = firstRow(json) ?: return null
        val secu = r.str("SECUCODE")
        val code = secu.substringBefore(".")
        return FinancialMetrics(
            code = code,
            name = r.str("SECURITY_NAME_ABBR"),
            reportDate = r.str("REPORT_DATE").substringBefore(" "),
            operatingCashFlow = r.dNum("NETCASH_OPERATE_PK") ?: r.dNum("XJLLB"),
            debtRatio = r.dNum("ZCFZL") ?: r.dStr("ZCFZL"),
            // 业绩同比：真实字段 TOTALOPERATEREVETZ / PARENTNETPROFITTZ
            revenueYoyPct = r.dNum("TOTALOPERATEREVETZ") ?: r.dStr("TOTALOPERATEREVETZ"),
            netProfitYoyPct = r.dNum("PARENTNETPROFITTZ") ?: r.dStr("PARENTNETPROFITTZ"),
            source = SOURCE
        )
    }

    /** 解析资产负债表：货币资金、商誉、净资产。 */
    fun parseBalance(json: String): FinancialMetrics? {
        val r = firstRow(json) ?: return null
        val secu = r.str("SECUCODE")
        val code = secu.substringBefore(".")
        return FinancialMetrics(
            code = code,
            name = r.str("SECURITY_NAME_ABBR"),
            reportDate = r.str("REPORT_DATE").substringBefore(" "),
            monetaryFunds = r.dNum("MONETARYFUNDS") ?: r.dStr("MONETARYFUNDS"),
            goodwill = r.dNum("GOODWILL") ?: r.dStr("GOODWILL"),
            totalEquity = r.dNum("TOTAL_EQUITY") ?: r.dStr("TOTAL_EQUITY"),
            // 有息负债 = 短期借款 + 长期借款 + 应付债券 + 一年内到期的非流动负债（均为真实字段）
            interestBearingDebt = listOf("SHORT_LOAN", "LONG_LOAN", "BOND_PAYABLE", "NONCURRENT_LIAB_1YEAR")
                .mapNotNull { r.dNum(it) ?: r.dStr(it) }.sum().takeIf { it > 0 },
            source = SOURCE
        )
    }

    /** 合并两接口数据；商誉 null 归零（无商誉）；prevOcf 由上期财报提供。 */
    fun merge(main: FinancialMetrics, balance: FinancialMetrics, prevOperatingCashFlow: Double?): FinancialMetrics =
        main.copy(
            monetaryFunds = balance.monetaryFunds,
            interestBearingDebt = balance.interestBearingDebt,
            goodwill = balance.goodwill ?: 0.0,
            totalEquity = balance.totalEquity,
            prevOperatingCashFlow = prevOperatingCashFlow,
            reportDate = main.reportDate.ifBlank { balance.reportDate },
            source = SOURCE
        )

    /** 抓取单只股票财报并合并（联网）。失败返回 null。 */
    suspend fun fetch(code: String): FinancialMetrics? = withContext(Dispatchers.IO) {
        try {
            val secu = toSecucode(code)
            val headers = mapOf(
                "Referer" to "https://emweb.securities.eastmoney.com/",
                "User-Agent" to "Mozilla/5.0"
            )
            fun get(url: String): String {
                val req = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }.build()
                return client.newCall(req).execute().use { it.body?.string() ?: "" }
            }
            val main = parseMain(get(mainUrl(secu))) ?: return@withContext null
            val balance = parseBalance(get(balanceUrl(secu))) ?: return@withContext null
            // 上期经营现金流：取主要指标第2行（上一报告期）
            val prevOcf = try {
                val root = gson.fromJson(get(mainUrl(secu)), JsonObject::class.java)
                val arr = root?.getAsJsonObject("result")?.getAsJsonArray("data")
                if (arr != null && arr.size() >= 2) {
                    val row = arr[1].asJsonObject
                    row.dNum("NETCASH_OPERATE_PK") ?: row.dStr("NETCASH_OPERATE_PK")
                } else null
            } catch (e: Exception) { null }
            merge(main, balance, prevOcf)
        } catch (e: Exception) {
            null
        }
    }
}
