package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.network.FinancialReportApi
import org.junit.Assert.*
import org.junit.Test

/** 东方财富财报接口解析测试（先验证）。解析为纯函数，便于 JVM 单测。 */
class FinancialReportApiTest {

    @Test
    fun `解析贵州茅台真实结构主要指标`() {
        // 用实测接口返回的字段结构（主要指标接口）
        val json = """
            {"result":{"data":[{
              "SECUCODE":"600519.SH","SECURITY_NAME_ABBR":"贵州茅台","REPORT_DATE":"2026-09-30 00:00:00",
              "BPS":216.94,"ROEJQ":24.47,"LD":7.18,"SD":5.55,"ZCFZL":11.90,"CQBL":0.135,
              "NETCASH_OPERATE_PK":84058979832.29,"XJLLB":2.24
            }]}}
        """.trimIndent()
        val m = FinancialReportApi.parseMain(json)
        assertNotNull(m)
        assertEquals("600519", m!!.code)
        assertEquals("贵州茅台", m.name)
        assertEquals(84058979832.29, m.operatingCashFlow!!, 1.0)
        assertEquals(11.90, m.debtRatio!!, 0.01)
    }

    @Test
    fun `解析资产负债表得到货币资金商誉净资产`() {
        val json = """
            {"result":{"data":[{
              "SECUCODE":"600519.SH","SECURITY_NAME_ABBR":"贵州茅台","REPORT_DATE":"2026-09-30 00:00:00",
              "MONETARYFUNDS":49926813769.81,"GOODWILL":null,"TOTAL_EQUITY":280421617022.85,
              "TOTAL_ASSETS":318304891882.72,"SHORT_LOAN":1000000.0,"LONG_LOAN":2000000.0,
              "BOND_PAYABLE":null,"NONCURRENT_LIAB_1YEAR":500000.0
            }]}}
        """.trimIndent()
        val m = FinancialReportApi.parseBalance(json)
        assertNotNull(m)
        assertEquals(49926813769.81, m!!.monetaryFunds!!, 1.0)
        assertNull("无商誉应为null", m.goodwill)
        assertEquals(280421617022.85, m.totalEquity!!, 1.0)
        assertEquals("有息负债应聚合四个真实字段", 3500000.0, m.interestBearingDebt!!, 1.0)
    }

    @Test
    fun `合并主要指标与资产负债表为财报指标`() {
        val main = FinancialReportApi.parseMain("""
            {"result":{"data":[{"SECUCODE":"600519.SH","SECURITY_NAME_ABBR":"贵州茅台","REPORT_DATE":"2026-09-30 00:00:00","NETCASH_OPERATE_PK":84058979832.29,"ZCFZL":11.90}]}}
        """.trimIndent())!!
        val balance = FinancialReportApi.parseBalance("""
            {"result":{"data":[{"SECUCODE":"600519.SH","SECURITY_NAME_ABBR":"贵州茅台","REPORT_DATE":"2026-09-30 00:00:00","MONETARYFUNDS":49926813769.81,"GOODWILL":null,"TOTAL_EQUITY":280421617022.85}]}}
        """.trimIndent())!!
        val merged = FinancialReportApi.merge(main, balance, prevOperatingCashFlow = 7e10)
        assertEquals("600519", merged.code)
        assertEquals(49926813769.81, merged.monetaryFunds!!, 1.0)
        assertEquals(0.0, merged.goodwill!!, 0.0)   // null 商誉归零
        assertEquals(7e10, merged.prevOperatingCashFlow!!, 1.0)
        assertTrue(merged.source.contains("东方财富"))
    }

    @Test
    fun `异常JSON返回null不崩溃`() {
        assertNull(FinancialReportApi.parseMain("not json"))
        assertNull(FinancialReportApi.parseBalance("{\"result\":null}"))
        assertNull(FinancialReportApi.parseMain("{\"result\":{\"data\":[]}}"))
    }

    @Test
    fun `构造有息负债URL含正确reportName`() {
        val url = FinancialReportApi.mainUrl("600519.SH")
        assertTrue(url.contains("RPT_F10_FINANCE_MAINFINADATA"))
        assertTrue(url.contains("600519.SH"))
        assertTrue(url.startsWith("https://"))
    }
}
