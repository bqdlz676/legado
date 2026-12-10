package io.legado.app.core.host.heatblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HeatBlankHost] 与 [HeatBlankStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：空态优先级 NoData → TargetZero → AllZero → None；非法计数判 Failed；文案键不内嵌。
 */
class HeatBlankHostTest {

    private val host = HeatBlankHost()

    @Test
    fun `无数据判 NoData 记 Empty`() {
        val m = host.classify(0, 0, 2000, 1000L)
        assertEquals(HeatBlankKind.NoData, m.kind)
        assertEquals(HeatBlankState.Empty, m.state)
    }

    @Test
    fun `目标为 0 判 TargetZero 优先于全零`() {
        val m = host.classify(2, 2, 0, 1000L)
        assertEquals(HeatBlankKind.TargetZero, m.kind)
        assertEquals(HeatBlankState.Empty, m.state)
    }

    @Test
    fun `全零判 AllZero`() {
        val m = host.classify(3, 3, 1000, 1000L)
        assertEquals(HeatBlankKind.AllZero, m.kind)
        assertEquals(HeatBlankState.Empty, m.state)
    }

    @Test
    fun `有记录有字数目标正常判 None 记 Ready`() {
        val m = host.classify(3, 0, 1000, 1000L)
        assertEquals(HeatBlankKind.None, m.kind)
        assertEquals(HeatBlankState.Ready, m.state)
    }

    @Test
    fun `混有空白日判 None 记 Degraded`() {
        val m = host.classify(3, 1, 1000, 1000L)
        assertEquals(HeatBlankKind.None, m.kind)
        assertEquals(HeatBlankState.Degraded, m.state)
    }

    @Test
    fun `单条记录全零判 AllZero`() {
        // 全零判定 `zeroCount == entryCount` 等值归属；手算：entryCount=1、zeroCount=1 相等，
        // target=1000 非 0，落 AllZero / Empty。校验仅 `zeroCount > entryCount` 判 Failed，等值不越界。
        val m = host.classify(1, 1, 1000, 1000L)
        assertEquals(HeatBlankKind.AllZero, m.kind)
        assertEquals(HeatBlankState.Empty, m.state)
    }

    @Test
    fun `单条记录有字数判 None Ready`() {
        // entryCount=1、zeroCount=0，非空且无空白日，落 None / Ready。
        val m = host.classify(1, 0, 1000, 1000L)
        assertEquals(HeatBlankKind.None, m.kind)
        assertEquals(HeatBlankState.Ready, m.state)
    }

    @Test
    fun `记录数为负判 Failed`() {
        val m = host.classify(-1, 0, 1000, 1000L)
        assertEquals(HeatBlankState.Failed, m.state)
    }

    @Test
    fun `零字数条数为负判 Failed`() {
        val m = host.classify(3, -1, 1000, 1000L)
        assertEquals(HeatBlankState.Failed, m.state)
    }

    @Test
    fun `目标为负判 Failed`() {
        val m = host.classify(3, 0, -1, 1000L)
        assertEquals(HeatBlankState.Failed, m.state)
    }

    @Test
    fun `nowMs 为负判 Failed`() {
        val m = host.classify(3, 0, 1000, -1L)
        assertEquals(HeatBlankState.Failed, m.state)
    }

    @Test
    fun `零字数条数超过记录数判 Failed`() {
        val m = host.classify(2, 3, 1000, 1000L)
        assertEquals(HeatBlankState.Failed, m.state)
    }

    @Test
    fun `NoData 主文案键`() {
        assertEquals("heat.blank.nodata", host.messageKeyOf(HeatBlankKind.NoData))
    }

    @Test
    fun `AllZero 主文案键`() {
        assertEquals("heat.blank.allzero", host.messageKeyOf(HeatBlankKind.AllZero))
    }

    @Test
    fun `TargetZero 主文案键`() {
        assertEquals("heat.blank.targetzero", host.messageKeyOf(HeatBlankKind.TargetZero))
    }

    @Test
    fun `None 提示文案键`() {
        assertEquals("heat.blank.hint.none", host.hintKeyOf(HeatBlankKind.None))
    }

    @Test
    fun `AllZero 提示文案键`() {
        assertEquals("heat.blank.hint.allzero", host.hintKeyOf(HeatBlankKind.AllZero))
    }

    @Test
    fun `NoData 建议非空`() {
        assertTrue(host.suggestionOf(HeatBlankKind.NoData, 0).isNotEmpty())
    }

    @Test
    fun `TargetZero 建议带出目标值`() {
        val s = host.suggestionOf(HeatBlankKind.TargetZero, 0)
        assertTrue(s.contains("0"))
        assertTrue(s.contains("目标"))
    }

    @Test
    fun `None 建议为保持节奏`() {
        assertEquals("继续保持当前阅读节奏。", host.suggestionOf(HeatBlankKind.None, 1000))
    }

    @Test
    fun `isBlank 三种空态为真 None 为假`() {
        assertTrue(HeatBlankSummary.isBlank(HeatBlankKind.NoData))
        assertTrue(HeatBlankSummary.isBlank(HeatBlankKind.AllZero))
        assertTrue(HeatBlankSummary.isBlank(HeatBlankKind.TargetZero))
        assertFalse(HeatBlankSummary.isBlank(HeatBlankKind.None))
    }

    @Test
    fun `汇总空态分桶与空态占比`() {
        val models = listOf(
            host.classify(0, 0, 1000, 1L),
            host.classify(3, 3, 1000, 1L),
            host.classify(2, 0, 0, 1L),
            host.classify(3, 0, 1000, 1L),
        )
        val s = HeatBlankSummary.summarize(models)
        assertEquals(4, s.total)
        assertEquals(1, s.noneCount)
        assertEquals(1, s.noDataCount)
        assertEquals(1, s.allZeroCount)
        assertEquals(1, s.targetZeroCount)
        assertEquals(3, s.blankCount)
        assertEquals(75, s.blankRate)
    }

    @Test
    fun `汇总空集占比归零`() {
        val s = HeatBlankSummary.summarize(emptyList<HeatBlankModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.blankCount)
        assertEquals(0, s.blankRate)
    }

    @Test
    fun `Failed 结果不计入空态分桶`() {
        val models = listOf(host.classify(-1, 0, 1000, 1L))
        val s = HeatBlankSummary.summarize(models)
        assertEquals(1, s.noneCount)
        assertEquals(0, s.blankCount)
    }

    // 对账 · 目标为零建议带出具体目标字数。
    @Test
    fun `target zero suggestion carries target number`() {
        val s = host.suggestionOf(HeatBlankKind.TargetZero, 500)
        assertTrue(s.contains("500"))
    }

    // 对账 · 两条一条空态，空态占比整除为 50%。
    @Test
    fun `blank rate integer division halves`() {
        val models = listOf(
            host.classify(3, 0, 1000, 1L),
            host.classify(0, 0, 1000, 1L),
        )
        val s = HeatBlankSummary.summarize(models)
        assertEquals(1, s.blankCount)
        assertEquals(50, s.blankRate)
    }
}
