package com.workbuddy.ashare.monitor

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** 回测诚实标注（先验证）：确保 App 内置回测数据带有伪相关/样本外失效等局限说明。 */
class BacktestHonestyTest {

    private val bt by lazy {
        val f = File("src/main/assets/static_data.json")
        JsonParser.parseReader(f.reader()).asJsonObject.getAsJsonObject("backtest")
    }

    @Test
    fun `关联因子须标注机械相关与非预测因子`() {
        val note = bt.get("corrSpringYearNote")?.asString ?: ""
        assertTrue(note.contains("机械相关"))
        assertTrue(note.contains("非预测因子") || note.contains("勿据此择时"))
    }

    @Test
    fun `须标注样本外失效与数据挖掘偏差`() {
        val note = bt.get("sampleOutsideNote")?.asString ?: ""
        assertTrue(note.contains("样本外"))
        assertTrue(note.contains("数据挖掘偏差"))
    }

    @Test
    fun `须标注基准均值被扭曲应看中位数`() {
        val note = bt.get("baselineNote")?.asString ?: ""
        assertTrue(note.contains("中位数"))
        assertTrue(note.contains("均值"))
    }

    @Test
    fun `须标注策略引擎非确定性择时`() {
        val note = bt.get("strategyEngineNote")?.asString ?: ""
        assertTrue(note.contains("非确定性择时系统") || note.contains("参考"))
        assertTrue(note.contains("样本外"))
    }
}
