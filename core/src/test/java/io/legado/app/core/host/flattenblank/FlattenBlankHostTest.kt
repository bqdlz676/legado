package io.legado.app.core.host.flattenblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FlattenBlankHost] 与 [FlattenBlankStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：优先级压力非法 → 温度为零 → 页数为零 → None；文案键不内嵌；空态占比整除。
 */
class FlattenBlankHostTest {

    private val host = FlattenBlankHost()

    @Test
    fun `温度为零判 TempZero 记 Empty`() {
        val m = host.classify(0, 10, 500)
        assertEquals(FlattenBlankKind.TempZero, m.kind)
        assertEquals(FlattenBlankState.Empty, m.state)
    }

    @Test
    fun `页数为零判 PagesZero 记 Empty`() {
        val m = host.classify(200, 0, 500)
        assertEquals(FlattenBlankKind.PagesZero, m.kind)
        assertEquals(FlattenBlankState.Empty, m.state)
    }

    @Test
    fun `压力负一判 PressureIllegal 记 Failed`() {
        val m = host.classify(200, 10, -1)
        assertEquals(FlattenBlankKind.PressureIllegal, m.kind)
        assertEquals(FlattenBlankState.Failed, m.state)
    }

    @Test
    fun `压力一千零一判 Failed`() {
        val m = host.classify(200, 10, 1001)
        assertEquals(FlattenBlankKind.PressureIllegal, m.kind)
        assertEquals(FlattenBlankState.Failed, m.state)
    }

    @Test
    fun `参数齐整判 None 记 Ready`() {
        val m = host.classify(200, 10, 500)
        assertEquals(FlattenBlankKind.None, m.kind)
        assertEquals(FlattenBlankState.Ready, m.state)
    }

    @Test
    fun `温度与页数同时为零优先 TempZero`() {
        val m = host.classify(0, 0, 500)
        assertEquals(FlattenBlankKind.TempZero, m.kind)
    }

    @Test
    fun `压力非法优先于温度为零`() {
        val m = host.classify(0, 0, -1)
        assertEquals(FlattenBlankKind.PressureIllegal, m.kind)
    }

    @Test
    fun `温度为负判 Failed`() {
        val m = host.classify(-1, 10, 500)
        assertEquals(FlattenBlankState.Failed, m.state)
    }

    @Test
    fun `页数为负判 Failed`() {
        val m = host.classify(200, -1, 500)
        assertEquals(FlattenBlankState.Failed, m.state)
    }

    @Test
    fun `TempZero 主文案键`() {
        assertEquals("flatten.blank.tempzero", host.messageKeyOf(FlattenBlankKind.TempZero))
    }

    @Test
    fun `PagesZero 主文案键`() {
        assertEquals("flatten.blank.pageszero", host.messageKeyOf(FlattenBlankKind.PagesZero))
    }

    @Test
    fun `PressureIllegal 主文案键`() {
        assertEquals(
            "flatten.blank.pressureillegal",
            host.messageKeyOf(FlattenBlankKind.PressureIllegal),
        )
    }

    @Test
    fun `None 主文案键`() {
        assertEquals("flatten.blank.none", host.messageKeyOf(FlattenBlankKind.None))
    }

    @Test
    fun `TempZero 提示键`() {
        assertEquals("flatten.blank.hint.tempzero", host.hintKeyOf(FlattenBlankKind.TempZero))
    }

    @Test
    fun `PressureIllegal 提示键`() {
        assertEquals(
            "flatten.blank.hint.pressureillegal",
            host.hintKeyOf(FlattenBlankKind.PressureIllegal),
        )
    }

    @Test
    fun `TempZero 建议非空`() {
        assertTrue(host.suggestionOf(FlattenBlankKind.TempZero, 0, 10, 500).isNotEmpty())
    }

    @Test
    fun `非法建议带出压力值与上限`() {
        val s = host.suggestionOf(FlattenBlankKind.PressureIllegal, 200, 10, -1)
        assertTrue(s.contains("-1"))
        assertTrue(s.contains("1000"))
    }

    @Test
    fun `None 建议为固定文案`() {
        assertEquals(
            "温度、页数与压力齐备，继续保持当前节奏。",
            host.suggestionOf(FlattenBlankKind.None, 200, 10, 500),
        )
    }

    @Test
    fun `汇总分桶与空态占比`() {
        val models = listOf(
            host.classify(0, 10, 500),
            host.classify(200, 0, 500),
            host.classify(200, 10, -1),
            host.classify(200, 10, 500),
        )
        val s = FlattenBlankStatsSnapshot.summarize(models)
        assertEquals(4, s.total)
        assertEquals(1, s.tempZeroCount)
        assertEquals(1, s.pagesZeroCount)
        assertEquals(1, s.pressureIllegalCount)
        assertEquals(1, s.noneCount)
        assertEquals(3, s.blankCount)
        assertEquals(75, s.blankRate)
    }

    @Test
    fun `汇总空集归零`() {
        val s = FlattenBlankStatsSnapshot.summarize(emptyList<FlattenBlankModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.blankCount)
        assertEquals(0, s.blankRate)
    }

    @Test
    fun `isBlank 三类空态为真 None 为假`() {
        assertTrue(FlattenBlankStatsSnapshot.isBlank(FlattenBlankKind.TempZero))
        assertTrue(FlattenBlankStatsSnapshot.isBlank(FlattenBlankKind.PagesZero))
        assertTrue(FlattenBlankStatsSnapshot.isBlank(FlattenBlankKind.PressureIllegal))
        assertFalse(FlattenBlankStatsSnapshot.isBlank(FlattenBlankKind.None))
    }

    @Test
    fun `模型回带温度页数压力原值`() {
        val m = host.classify(200, 10, 500)
        assertEquals(200, m.temperature)
        assertEquals(10, m.pages)
        assertEquals(500, m.pressure)
    }

    @Test
    fun `PagesZero 建议非空 None 提示键`() {
        assertTrue(host.suggestionOf(FlattenBlankKind.PagesZero, 200, 0, 500).isNotEmpty())
        assertEquals("flatten.blank.hint.none", host.hintKeyOf(FlattenBlankKind.None))
    }

    @Test
    fun `压力上下限合法判 None PagesZero 提示键非法样回带原值`() {
        assertEquals(FlattenBlankKind.None, host.classify(200, 10, 0).kind)
        assertEquals(FlattenBlankState.Ready, host.classify(200, 10, 0).state)
        assertEquals(FlattenBlankKind.None, host.classify(200, 10, 1000).kind)
        assertEquals("flatten.blank.hint.pageszero", host.hintKeyOf(FlattenBlankKind.PagesZero))
        val illegal = host.classify(200, 10, -1)
        assertEquals(-1, illegal.pressure)
        assertEquals(200, illegal.temperature)
        assertEquals(10, illegal.pages)
    }

    @Test
    fun `汇总全 None 占比零全空态占比满额`() {
        val allReady = listOf(
            host.classify(200, 10, 500),
            host.classify(200, 10, 1000),
        )
        val readySummary = FlattenBlankStatsSnapshot.summarize(allReady)
        assertEquals(2, readySummary.total)
        assertEquals(0, readySummary.blankCount)
        assertEquals(0, readySummary.blankRate)

        val allBlank = listOf(
            host.classify(0, 10, 500),
            host.classify(200, 0, 500),
            host.classify(200, 10, -1),
        )
        val blankSummary = FlattenBlankStatsSnapshot.summarize(allBlank)
        assertEquals(3, blankSummary.total)
        assertEquals(3, blankSummary.blankCount)
        assertEquals(100, blankSummary.blankRate)
    }
}
