package io.legado.app.core.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuantityRecognizer] 气泡内数量 + 单位识别单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：纯数字带单位、一位小数、中文数字（三 / 十二）、公里 / 元 / 度 / 百分比、层级「第三章」、
 * 多命中排序、未知单位与裸数字不入结果、无命中、空 / 空白 / 超长 / 空单位表拒绝、命中上限截断并回报总数、
 * 幂等、全角数字与全角百分号、数字中文混排、大文本抽样。每条用例标注「改坏哪条规则会让它红」。
 */
class QuantityRecognizerTest {

    /** 取已识别态；非 Identified 直接判红，便于后续取 spans 断言。 */
    private fun identified(state: QuantityState): QuantityState.Identified {
        assertTrue("应为已识别态，实际 $state", state is QuantityState.Identified)
        return state as QuantityState.Identified
    }

    /** 取拒绝态；非 Rejected 直接判红，便于断言原因码。 */
    private fun rejected(state: QuantityState): QuantityState.Rejected {
        assertTrue("应为拒绝态，实际 $state", state is QuantityState.Rejected)
        return state as QuantityState.Rejected
    }

    @Test
    fun `纯数字带单位 阿拉伯整数年 命中`() {
        val state = QuantityRecognizer.scan("他走了8年才回来")
        val hit = identified(state).spans.single()
        assertEquals(UnitKey.YEAR, hit.unitKey)
        assertEquals(8.0, hit.numeric, 0.0)
        assertEquals("8年", hit.raw)
    }

    @Test
    fun `一位小数 公里 归一`() {
        val hit = identified(QuantityRecognizer.scan("路程3.5公里"))
            .spans.single()
        assertEquals(UnitKey.KILOMETER, hit.unitKey)
        assertEquals(3.5, hit.numeric, 0.0)
        assertEquals("公里", hit.unitRaw)
    }

    @Test
    fun `中文数字 三 转阿拉伯`() {
        val hit = identified(QuantityRecognizer.scan("花了三元钱"))
            .spans.single()
        assertEquals(UnitKey.YUAN, hit.unitKey)
        assertEquals(3.0, hit.numeric, 0.0)
    }

    @Test
    fun `中文数字 十二 复合倍率转阿拉伯`() {
        val hit = identified(QuantityRecognizer.scan("十二月入冬"))
            .spans.single()
        assertEquals(UnitKey.MONTH, hit.unitKey)
        assertEquals(12.0, hit.numeric, 0.0)
    }

    @Test
    fun `公里单位 后缀最长匹配 不被米抢走`() {
        val hit = identified(QuantityRecognizer.scan("全程5公里"))
            .spans.single()
        assertEquals(UnitKey.KILOMETER, hit.unitKey)
        assertEquals(5.0, hit.numeric, 0.0)
        assertEquals("公里", hit.unitRaw)
    }

    @Test
    fun `百分比 单独成键`() {
        val hit = identified(QuantityRecognizer.scan("涨幅30%"))
            .spans.single()
        assertEquals(UnitKey.PERCENT, hit.unitKey)
        assertEquals(30.0, hit.numeric, 0.0)
    }

    @Test
    fun `多命中 按下标升序稳定输出`() {
        val spans = identified(QuantityRecognizer.scan("3年2月5日"))
            .spans
        assertEquals(3, spans.size)
        assertEquals(listOf(UnitKey.YEAR, UnitKey.MONTH, UnitKey.DAY), spans.map { it.unitKey })
        assertTrue(spans.zipWithNext { a, b -> a.start <= b.start }.all { it })
        assertEquals(0, spans[0].start)
        assertEquals(2, spans[1].start)
        assertEquals(4, spans[2].start)
    }

    @Test
    fun `未知单位不入结果 只留归表单位`() {
        val spans = identified(QuantityRecognizer.scan("5斤3米"))
            .spans
        assertEquals(1, spans.size)
        assertEquals(UnitKey.METER, spans.single().unitKey)
        assertEquals(3.0, spans.single().numeric, 0.0)
    }

    @Test
    fun `纯叙述文本 无命中`() {
        val state = QuantityRecognizer.scan("今天天气很好，山路平缓")
        assertTrue(state is QuantityState.NoHit)
    }

    @Test
    fun `空文本 拒绝 EMPTY_TEXT`() {
        val r = rejected(QuantityRecognizer.scan(""))
        assertEquals(QuantityRejectReason.EMPTY_TEXT, r.reason)
        assertEquals(0, r.length)
    }

    @Test
    fun `纯空白文本 拒绝 EMPTY_TEXT`() {
        val r = rejected(QuantityRecognizer.scan("   \n\t "))
        assertEquals(QuantityRejectReason.EMPTY_TEXT, r.reason)
    }

    @Test
    fun `超文本上限 拒绝 TEXT_TOO_LONG`() {
        val longText = "字".repeat(QuantityBudget.MAX_TEXT_LENGTH + 1)
        val r = rejected(QuantityRecognizer.scan(longText))
        assertEquals(QuantityRejectReason.TEXT_TOO_LONG, r.reason)
        assertEquals(QuantityBudget.MAX_TEXT_LENGTH + 1, r.length)
    }

    @Test
    fun `命中上限截断 回报真实总数`() {
        val text = "5年 ".repeat(QuantityBudget.MAX_HITS + 8)
        val state = identified(QuantityRecognizer.scan(text))
        assertEquals(QuantityBudget.MAX_HITS + 8, state.totalCount)
        assertEquals(QuantityBudget.MAX_HITS, state.spans.size)
    }

    @Test
    fun `同输入两次扫描 幂等逐字段一致`() {
        val text = "三公里8米，5度，12月"
        val first = QuantityRecognizer.scan(text)
        val second = QuantityRecognizer.scan(text)
        assertEquals(first, second)
    }

    @Test
    fun `全角数字与全角百分号 归一`() {
        val hit = identified(QuantityRecognizer.scan("浓度２５％"))
            .spans.single()
        assertEquals(UnitKey.PERCENT, hit.unitKey)
        assertEquals(25.0, hit.numeric, 0.0)
    }

    @Test
    fun `数字与中文混排 两类单位各自命中`() {
        val spans = identified(QuantityRecognizer.scan("走了三公里又走了8米"))
            .spans
        assertEquals(2, spans.size)
        assertEquals(UnitKey.KILOMETER, spans[0].unitKey)
        assertEquals(3.0, spans[0].numeric, 0.0)
        assertEquals(UnitKey.METER, spans[1].unitKey)
        assertEquals(8.0, spans[1].numeric, 0.0)
    }

    @Test
    fun `层级 第三章 识别为 LEVEL 前缀第随片段留痕`() {
        val hit = identified(QuantityRecognizer.scan("见第三章末尾"))
            .spans.single()
        assertEquals(UnitKey.LEVEL, hit.unitKey)
        assertEquals(3.0, hit.numeric, 0.0)
        assertEquals("第三章", hit.raw)
        assertEquals(0, hit.start)
        assertEquals(3, hit.end)
    }

    @Test
    fun `大文本抽样 命中有序且跨度不越界`() {
        val text = (1..10).joinToString("，") { "第${it}卷 ${it}公里" }
        val state = QuantityRecognizer.scan(text)
        val spans = identified(state).spans
        assertEquals(20, spans.size)
        assertTrue(spans.zipWithNext { a, b -> a.start <= b.start }.all { it })
        assertTrue(spans.all { it.start >= 0 && it.end <= text.length && it.end > it.start })
    }

    @Test
    fun `裸数字无单位 不入结果`() {
        val state = QuantityRecognizer.scan("一共5个人在堂上")
        assertTrue(state is QuantityState.NoHit)
    }

    @Test
    fun `空单位表 拒绝 EMPTY_UNIT_TABLE`() {
        val r = rejected(QuantityRecognizer.scan("5元", emptyMap()))
        assertEquals(QuantityRejectReason.EMPTY_UNIT_TABLE, r.reason)
    }

    @Test
    fun `度单位 一位小数归一`() {
        val hit = identified(QuantityRecognizer.scan("气温1.5度"))
            .spans.single()
        assertEquals(UnitKey.DEGREE, hit.unitKey)
        assertEquals(1.5, hit.numeric, 0.0)
    }

    @Test
    fun `公斤单位 后缀最长匹配`() {
        val hit = identified(QuantityRecognizer.scan("重12公斤"))
            .spans.single()
        assertEquals(UnitKey.KILOGRAM, hit.unitKey)
        assertEquals(12.0, hit.numeric, 0.0)
    }
}
