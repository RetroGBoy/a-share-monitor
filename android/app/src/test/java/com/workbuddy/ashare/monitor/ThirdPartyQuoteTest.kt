package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.core.network.ThirdPartyQuoteApi
import com.workbuddy.ashare.monitor.ota.OtaProtocol
import org.junit.Assert.*
import org.junit.Test

/** 第三方真实行情兜底 + OTA 下载动作的纯逻辑单测（JVM，无网络无模拟器）。 */
class ThirdPartyQuoteTest {

    /* ===== 腾讯行情解析（真实样例结构） ===== */
    private val tencentSample = "v_sz000001=\"51~平安银行~000001~11.85~11.91~11.88~1143263~" +
        "556173~587089~11.85~23851~11.84~9427~11.83~9836~11.82~8118~11.81~8990~" +
        "11.86~1265~11.87~1725~11.88~4576~11.89~2476~11.90~1570~~20261216161500~" +
        "-0.06~-0.50~11.95~11.85~11.85/1143263/1359371444~1143263~135937~0.59~5.29\";"

    @Test fun `parse tencent real sample`() {
        val q = ThirdPartyQuoteApi.parseTencent(tencentSample, "000001")!!
        assertEquals("000001", q.code)
        assertEquals("平安银行", q.name)
        assertEquals(11.85, q.price, 0.001)
        assertEquals(11.91, q.prevClose, 0.001)
        assertEquals(-0.50, q.changePct, 0.001)
        assertTrue(q.source.contains("腾讯"))
        assertTrue(q.source.contains("第三方"))
        assertEquals("2026-12-16 16:15", q.asOf)
    }

    @Test fun `parse tencent rejects wrong code`() {
        assertNull(ThirdPartyQuoteApi.parseTencent(tencentSample, "600519"))
    }

    @Test fun `parse tencent rejects garbage`() {
        assertNull(ThirdPartyQuoteApi.parseTencent("not a quote", "000001"))
    }

    /* ===== 新浪行情解析（按真实字段下标构造） ===== */
    private val sinaSample = "var hq_str_sz000001=\"平安银行,11.880,11.910,11.850,11.950,11.850," +
        "11.850,11.860,114326261,1359371443.710," +
        (0 until 20).joinToString(",") { "0" } + ",2026-12-16,16:30:00,00\";"

    @Test fun `parse sina real structure`() {
        val q = ThirdPartyQuoteApi.parseSina(sinaSample, "000001")!!
        assertEquals("平安银行", q.name)
        assertEquals(11.85, q.price, 0.001)
        assertEquals(11.91, q.prevClose, 0.001)
        // (11.85-11.91)/11.91*100 ≈ -0.50%
        assertEquals(-0.50, q.changePct, 0.02)
        assertTrue(q.source.contains("新浪"))
        assertTrue(q.asOf.contains("2026-12-16"))
    }

    /* ===== 市场前缀 ===== */
    @Test fun `market prefix maps sh sz bj`() {
        assertEquals("sh", ThirdPartyQuoteApi.marketPrefix("600519"))
        assertEquals("sh", ThirdPartyQuoteApi.marketPrefix("510300"))
        assertEquals("sz", ThirdPartyQuoteApi.marketPrefix("000001"))
        assertEquals("sz", ThirdPartyQuoteApi.marketPrefix("300750"))
        assertEquals("sz", ThirdPartyQuoteApi.marketPrefix("159915"))
        assertEquals("bj", ThirdPartyQuoteApi.marketPrefix("830799"))
    }

    @Test fun `format timestamp`() {
        assertEquals("2026-12-16 16:15", ThirdPartyQuoteApi.formatTs("20261216161500"))
        assertEquals("2026-12-16", ThirdPartyQuoteApi.formatTs("20261216"))
    }

    /* ===== OTA apkInfo 解析（下载按钮需要） ===== */
    @Test fun `apkInfo parses manifest`() {
        val mf = mapOf<String, Any>("apkUrl" to " https://x/app.apk ", "apkVersion" to "10", "apkMd5" to "abc123")
        val info = OtaProtocol.apkInfo(mf)
        assertTrue(info.downloadable)
        assertEquals("https://x/app.apk", info.url)
        assertEquals("10", info.version)
        assertEquals("abc123", info.md5)
    }

    @Test fun `apkInfo not downloadable without http url`() {
        assertFalse(OtaProtocol.apkInfo(mapOf("apkUrl" to "/local/path")).downloadable)
        assertFalse(OtaProtocol.apkInfo(null).downloadable)
    }

    @Test fun `apkInfo fallback version and md5 keys`() {
        val info = OtaProtocol.apkInfo(mapOf("apkUrl" to "https://x/a.apk", "version" to "9", "md5" to "d"))
        assertEquals("9", info.version)
        assertEquals("d", info.md5)
    }

    @Test fun `progress percent clamps`() {
        assertEquals(50, OtaProtocol.progressPercent(50, 100))
        assertEquals(0, OtaProtocol.progressPercent(1, 0))
        assertEquals(100, OtaProtocol.progressPercent(200, 100))
    }
}
