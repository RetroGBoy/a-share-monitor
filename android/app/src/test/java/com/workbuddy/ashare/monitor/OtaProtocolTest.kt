package com.workbuddy.ashare.monitor

import com.workbuddy.ashare.monitor.ota.OtaProtocol
import org.junit.Assert.*
import org.junit.Test

/** OTA 推送协议纯函数单测（JVM，无需模拟器）。 */
class OtaProtocolTest {

    @Test
    fun `http 地址转 ws`() {
        assertEquals("ws://10.0.2.2:8899/ws", OtaProtocol.toWsUrl("http://10.0.2.2:8899"))
        assertEquals("ws://10.0.2.2:8899/ws", OtaProtocol.toWsUrl("http://10.0.2.2:8899/"))
    }

    @Test
    fun `https 地址转 wss`() {
        assertEquals("wss://ota.example.com/ws", OtaProtocol.toWsUrl("https://ota.example.com"))
    }

    @Test
    fun `已是 ws 地址不重复转换`() {
        assertEquals("ws://host/ws", OtaProtocol.toWsUrl("ws://host"))
    }

    @Test
    fun `sequence 去重`() {
        // 相同/更旧的推送序号一律忽略
        assertFalse(OtaProtocol.shouldUpdate(pushCode = 5, currentCode = 4, sequence = 3, lastSequence = 3))
        assertFalse(OtaProtocol.shouldUpdate(pushCode = 5, currentCode = 4, sequence = 2, lastSequence = 3))
    }

    @Test
    fun `版本更新才触发`() {
        assertTrue(OtaProtocol.shouldUpdate(pushCode = 5, currentCode = 4, sequence = 4, lastSequence = 3))
        // 序号更新但版本不更新，不触发
        assertFalse(OtaProtocol.shouldUpdate(pushCode = 4, currentCode = 4, sequence = 4, lastSequence = 3))
        assertFalse(OtaProtocol.shouldUpdate(pushCode = 3, currentCode = 4, sequence = 4, lastSequence = 3))
    }

    @Test
    fun `manifest请求带cache-bust时间戳规避raw的CDN缓存`() {
        val url = OtaProtocol.manifestUrl("https://raw.githubusercontent.com/RetroGBoy/a-share-monitor/main/ota-server", 1700000000000L)
        assertTrue("应拼上 /manifest.json", url.contains("/manifest.json"))
        assertTrue("应带时间戳参数破缓存", url.contains("t=1700000000000"))
        assertTrue("参数前用问号分隔", url.contains("?t="))
    }

    @Test
    fun `已有查询参数的服务器地址也能正确追加时间戳`() {
        val url = OtaProtocol.manifestUrl("http://host:8899/ota?x=1", 123L)
        assertTrue("已有参数时用&追加", url.contains("&t=123"))
    }
}
