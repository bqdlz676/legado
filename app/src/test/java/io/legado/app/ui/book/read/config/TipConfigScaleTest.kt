package io.legado.app.ui.book.read.config

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * `TipConfigScale` 换算纯函数单测（纯 JVM，不触 Android / View / Context）。
 *
 * 覆盖三组「滑块进度 ↔ 持久化值」往返、夹取边界（超上限 / 超下限 / 端点）、
 * 0 值与负值、展示值格式（一位小数、不带单位）。
 *
 * 往返口径：整数滑块与区间内持久化值一一映射，区间内往返误差 = 0；
 * 越界值被双向夹到边界，夹取误差在断言里显式写出（行距 / 间距 ±1，字号 +5 / −10）。
 * 行距边界 -20..30（进度 0..50）；数字间距边界 -50..100（进度 0..150）；
 * 提示字号边界 5..50（进度 0..45）。
 */
class TipConfigScaleTest {

    // ------------------------------------------------------------------
    // A. 标题行距 `titleLineSpacingToProgress`（持久化值 -20..30 → 进度 0..50）
    // ------------------------------------------------------------------

    @Test
    fun `行距下限端点 -20 映射到进度 0`() {
        assertEquals(0, titleLineSpacingToProgress(-20))
    }

    @Test
    fun `行距上限端点 30 映射到进度 50`() {
        assertEquals(50, titleLineSpacingToProgress(30))
    }

    @Test
    fun `行距 0 值映射到进度 20`() {
        assertEquals(20, titleLineSpacingToProgress(0))
    }

    @Test
    fun `行距负值 -1 映射到进度 19`() {
        assertEquals(19, titleLineSpacingToProgress(-1))
    }

    @Test
    fun `行距区间内 10 映射到进度 30`() {
        assertEquals(30, titleLineSpacingToProgress(10))
    }

    @Test
    fun `行距超下限 -21 夹取到进度 0`() {
        assertEquals(0, titleLineSpacingToProgress(-21))
    }

    @Test
    fun `行距超上限 31 夹取到进度 50`() {
        assertEquals(50, titleLineSpacingToProgress(31))
    }

    @Test
    fun `行距极端值 Int 极值不越界不抛异常`() {
        assertEquals(0, titleLineSpacingToProgress(Int.MIN_VALUE))
        assertEquals(50, titleLineSpacingToProgress(Int.MAX_VALUE))
    }

    // ------------------------------------------------------------------
    // B. 标题行距 `titleLineSpacingFromProgress`（进度 0..50 → 持久化值 -20..30）
    // ------------------------------------------------------------------

    @Test
    fun `行距进度 0 回显 -20`() {
        assertEquals(-20, titleLineSpacingFromProgress(0))
    }

    @Test
    fun `行距进度 50 回显 30`() {
        assertEquals(30, titleLineSpacingFromProgress(50))
    }

    @Test
    fun `行距进度 20 回显 0`() {
        assertEquals(0, titleLineSpacingFromProgress(20))
    }

    @Test
    fun `行距进度 19 回显负值 -1`() {
        assertEquals(-1, titleLineSpacingFromProgress(19))
    }

    @Test
    fun `行距负进度 -1 夹取到下限 -20`() {
        assertEquals(-20, titleLineSpacingFromProgress(-1))
    }

    @Test
    fun `行距进度超上限 51 夹取到上限 30`() {
        assertEquals(30, titleLineSpacingFromProgress(51))
    }

    @Test
    fun `行距进度极端值 Int 极值不越界不抛异常`() {
        assertEquals(-20, titleLineSpacingFromProgress(Int.MIN_VALUE))
        assertEquals(30, titleLineSpacingFromProgress(Int.MAX_VALUE))
    }

    // ------------------------------------------------------------------
    // C. 标题行距往返（区间内误差 0；越界夹取误差 ±1 显式钉死）
    // ------------------------------------------------------------------

    @Test
    fun `行距往返 -20 还原 -20`() {
        assertEquals(-20, titleLineSpacingFromProgress(titleLineSpacingToProgress(-20)))
    }

    @Test
    fun `行距往返 30 还原 30`() {
        assertEquals(30, titleLineSpacingFromProgress(titleLineSpacingToProgress(30)))
    }

    @Test
    fun `行距往返 0 还原 0`() {
        assertEquals(0, titleLineSpacingFromProgress(titleLineSpacingToProgress(0)))
    }

    @Test
    fun `行距往返 -1 还原 -1`() {
        assertEquals(-1, titleLineSpacingFromProgress(titleLineSpacingToProgress(-1)))
    }

    @Test
    fun `行距往返 10 还原 10`() {
        assertEquals(10, titleLineSpacingFromProgress(titleLineSpacingToProgress(10)))
    }

    @Test
    fun `行距越下限 -21 夹取往返到 -20 误差加 1`() {
        // -21 先夹到下限 -20，往返结果 -20，与原值差 +1。
        assertEquals(-20, titleLineSpacingFromProgress(titleLineSpacingToProgress(-21)))
    }

    @Test
    fun `行距越上限 31 夹取往返到 30 误差减 1`() {
        // 31 先夹到上限 30，往返结果 30，与原值差 -1。
        assertEquals(30, titleLineSpacingFromProgress(titleLineSpacingToProgress(31)))
    }

    // ------------------------------------------------------------------
    // D. 标题行距展示值 `titleLineSpacingDisplayValue`（一位小数、不带单位）
    // ------------------------------------------------------------------

    @Test
    fun `行距展示值进度 0 为 -2 点 0`() {
        assertEquals("-2.0", titleLineSpacingDisplayValue(0))
    }

    @Test
    fun `行距展示值进度 50 为 3 点 0`() {
        assertEquals("3.0", titleLineSpacingDisplayValue(50))
    }

    @Test
    fun `行距展示值进度 20 为 0 点 0`() {
        assertEquals("0.0", titleLineSpacingDisplayValue(20))
    }

    @Test
    fun `行距展示值进度 19 为负 0 点 1`() {
        assertEquals("-0.1", titleLineSpacingDisplayValue(19))
    }

    @Test
    fun `行距展示值进度 21 为正 0 点 1`() {
        assertEquals("0.1", titleLineSpacingDisplayValue(21))
    }

    @Test
    fun `行距展示值负进度夹取后格式化不抛异常`() {
        assertEquals("-2.0", titleLineSpacingDisplayValue(-1))
    }

    @Test
    fun `行距展示值超上限进度夹取后格式化不抛异常`() {
        assertEquals("3.0", titleLineSpacingDisplayValue(51))
    }

    // ------------------------------------------------------------------
    // E. 标题数字间距 `titleNumberSpacingToProgress`（-50..100 → 进度 0..150）
    // ------------------------------------------------------------------

    @Test
    fun `数字间距下限端点 -50 映射到进度 0`() {
        assertEquals(0, titleNumberSpacingToProgress(-50))
    }

    @Test
    fun `数字间距上限端点 100 映射到进度 150`() {
        assertEquals(150, titleNumberSpacingToProgress(100))
    }

    @Test
    fun `数字间距 0 值映射到进度 50`() {
        assertEquals(50, titleNumberSpacingToProgress(0))
    }

    @Test
    fun `数字间距负值 -1 映射到进度 49`() {
        assertEquals(49, titleNumberSpacingToProgress(-1))
    }

    @Test
    fun `数字间距超下限 -51 夹取到进度 0`() {
        assertEquals(0, titleNumberSpacingToProgress(-51))
    }

    @Test
    fun `数字间距超上限 101 夹取到进度 150`() {
        assertEquals(150, titleNumberSpacingToProgress(101))
    }

    @Test
    fun `数字间距极端值 Int 极值不越界不抛异常`() {
        assertEquals(0, titleNumberSpacingToProgress(Int.MIN_VALUE))
        assertEquals(150, titleNumberSpacingToProgress(Int.MAX_VALUE))
    }

    // ------------------------------------------------------------------
    // F. 标题数字间距 `titleNumberSpacingFromProgress`（进度 0..150 → -50..100）
    // ------------------------------------------------------------------

    @Test
    fun `数字间距进度 0 回显 -50`() {
        assertEquals(-50, titleNumberSpacingFromProgress(0))
    }

    @Test
    fun `数字间距进度 150 回显 100`() {
        assertEquals(100, titleNumberSpacingFromProgress(150))
    }

    @Test
    fun `数字间距进度 50 回显 0`() {
        assertEquals(0, titleNumberSpacingFromProgress(50))
    }

    @Test
    fun `数字间距负进度 -1 夹取到下限 -50`() {
        assertEquals(-50, titleNumberSpacingFromProgress(-1))
    }

    @Test
    fun `数字间距进度超上限 151 夹取到上限 100`() {
        assertEquals(100, titleNumberSpacingFromProgress(151))
    }

    // ------------------------------------------------------------------
    // G. 标题数字间距往返（区间内误差 0；越界夹取误差 ±1 显式钉死）
    // ------------------------------------------------------------------

    @Test
    fun `数字间距往返 -50 还原 -50`() {
        assertEquals(-50, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(-50)))
    }

    @Test
    fun `数字间距往返 100 还原 100`() {
        assertEquals(100, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(100)))
    }

    @Test
    fun `数字间距往返 0 还原 0`() {
        assertEquals(0, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(0)))
    }

    @Test
    fun `数字间距往返 -1 还原 -1`() {
        assertEquals(-1, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(-1)))
    }

    @Test
    fun `数字间距往返 50 还原 50`() {
        assertEquals(50, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(50)))
    }

    @Test
    fun `数字间距越下限 -51 夹取往返到 -50 误差加 1`() {
        // -51 先夹到下限 -50，往返结果 -50，与原值差 +1。
        assertEquals(-50, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(-51)))
    }

    @Test
    fun `数字间距越上限 101 夹取往返到 100 误差减 1`() {
        // 101 先夹到上限 100，往返结果 100，与原值差 -1。
        assertEquals(100, titleNumberSpacingFromProgress(titleNumberSpacingToProgress(101)))
    }

    // ------------------------------------------------------------------
    // H. 提示字号 `tipTextSizeToProgress`（5..50 → 进度 0..45）
    // ------------------------------------------------------------------

    @Test
    fun `提示字号下限端点 5 映射到进度 0`() {
        assertEquals(0, tipTextSizeToProgress(5))
    }

    @Test
    fun `提示字号上限端点 50 映射到进度 45`() {
        assertEquals(45, tipTextSizeToProgress(50))
    }

    @Test
    fun `提示字号区间内 12 映射到进度 7`() {
        assertEquals(7, tipTextSizeToProgress(12))
    }

    @Test
    fun `提示字号 0 越下限夹取到进度 0`() {
        assertEquals(0, tipTextSizeToProgress(0))
    }

    @Test
    fun `提示字号 3 越下限夹取到进度 0`() {
        assertEquals(0, tipTextSizeToProgress(3))
    }

    @Test
    fun `提示字号 60 越上限夹取到进度 45`() {
        assertEquals(45, tipTextSizeToProgress(60))
    }

    // ------------------------------------------------------------------
    // I. 提示字号 `tipTextSizeFromProgress`（进度 0..45 → 5..50）
    // ------------------------------------------------------------------

    @Test
    fun `提示字号进度 0 回显 5`() {
        assertEquals(5, tipTextSizeFromProgress(0))
    }

    @Test
    fun `提示字号进度 45 回显 50`() {
        assertEquals(50, tipTextSizeFromProgress(45))
    }

    @Test
    fun `提示字号负进度 -1 夹取到下限 5`() {
        assertEquals(5, tipTextSizeFromProgress(-1))
    }

    @Test
    fun `提示字号进度超上限 46 夹取到上限 50`() {
        assertEquals(50, tipTextSizeFromProgress(46))
    }

    // ------------------------------------------------------------------
    // J. 提示字号往返（区间内误差 0；越界夹取误差显式钉死）
    // ------------------------------------------------------------------

    @Test
    fun `提示字号往返 5 还原 5`() {
        assertEquals(5, tipTextSizeFromProgress(tipTextSizeToProgress(5)))
    }

    @Test
    fun `提示字号往返 50 还原 50`() {
        assertEquals(50, tipTextSizeFromProgress(tipTextSizeToProgress(50)))
    }

    @Test
    fun `提示字号往返 12 还原 12`() {
        assertEquals(12, tipTextSizeFromProgress(tipTextSizeToProgress(12)))
    }

    @Test
    fun `提示字号往返 20 还原 20`() {
        assertEquals(20, tipTextSizeFromProgress(tipTextSizeToProgress(20)))
    }

    @Test
    fun `提示字号越下限 0 夹取往返到 5 误差加 5`() {
        // 0 先夹到下限 5，往返结果 5，与原值差 +5。
        assertEquals(5, tipTextSizeFromProgress(tipTextSizeToProgress(0)))
    }

    @Test
    fun `提示字号越上限 60 夹取往返到 50 误差减 10`() {
        // 60 先夹到上限 50，往返结果 50，与原值差 -10。
        assertEquals(50, tipTextSizeFromProgress(tipTextSizeToProgress(60)))
    }
}
