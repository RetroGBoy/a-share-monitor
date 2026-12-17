package com.workbuddy.ashare.monitor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 架构守护：所有生产数据源必须使用 HTTPS。
 * 金融数据（公告/减持/解禁）若走明文 HTTP，可被中间人篡改，直接影响决策，
 * 且实测巨潮已支持 HTTPS，明文属无谓风险。见端到端验收清单 P0-01。
 */
class HttpsOnlyTest {

    private val netDir = File("src/main/java/com/workbuddy/ashare/monitor/core/network")
    private val repoDir = File("src/main/java/com/workbuddy/ashare/monitor/data/repository")

    @Test
    fun `网络层与仓库层不得硬编码明文HTTP数据源`() {
        val files = (netDir.listFiles()?.toList().orEmpty() + repoDir.listFiles()?.toList().orEmpty())
            .filter { it.extension == "kt" }
        val offenders = mutableListOf<String>()
        files.forEach { f ->
            f.readLines().forEachIndexed { idx, line ->
                // 排除注释与 OtaProtocol 里对 http 前缀的协议判断（那是逻辑，不是数据源）
                val t = line.trim()
                if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) return@forEachIndexed
                if (Regex("\"http://").containsMatchIn(line) &&
                    !line.contains("startsWith") && !line.contains("removePrefix")) {
                    offenders.add("${f.name}:${idx + 1}: $t")
                }
            }
        }
        assertTrue("发现明文 HTTP 数据源，必须改 HTTPS:\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    @Test
    fun `网络安全配置默认禁止明文流量`() {
        val cfg = File("src/main/res/xml/network_security_config.xml").readText()
        assertTrue(
            "base-config 必须 cleartextTrafficPermitted=false",
            Regex("base-config[^>]*cleartextTrafficPermitted=\"false\"").containsMatchIn(cfg)
                || Regex("cleartextTrafficPermitted=\"false\"[^>]*>?").containsMatchIn(cfg)
        )
    }
}
