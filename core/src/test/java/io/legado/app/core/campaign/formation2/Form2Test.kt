package io.legado.app.core.campaign.formation2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * formation2 三件（Form / Flank / FormStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主路径，边界兜退化输入，
 * 非法校验脏参数不抛异常且退回默认口径。断言回源生产件 KDoc。
 */
class Form2Test {

    /** 正常：兵力恰为面宽整数倍，末行满编。 */
    @Test
    fun arrangeExactMultiple() {
        val r = Form.arrange(12, 4)
        assertFalse(r.empty)
        assertEquals(4, r.cols)
        assertEquals(3, r.rows)
        assertEquals(4, r.lastRowCount)
    }

    /** 正常：兵力有余数，余数补末行。 */
    @Test
    fun arrangeWithRemainder() {
        val r = Form.arrange(10, 4)
        assertEquals(3, r.rows)
        assertEquals(2, r.lastRowCount)
    }

    /** 正常：九列分左中右各三列，列数不丢。 */
    @Test
    fun flankSplitThirds() {
        val f = Flank.split(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9))
        assertEquals(3, f.left.size)
        assertEquals(3, f.middle.size)
        assertEquals(3, f.right.size)
        assertEquals(9, f.totalColumns)
    }

    /** 正常：两次编排后平均面宽可对账。 */
    @Test
    fun statsRecordsTwoArrangements() {
        val rec = FormStatsRecorder()
        rec.record(Form.arrange(12, 4))
        rec.record(Form.arrange(10, 4))
        val s = rec.snapshot()
        assertEquals(2, s.arrangeCount)
        assertEquals(4.0, s.avgColWidth, 1.0e-12)
    }

    /** 边界：兵力 0 判 empty，行列全零。 */
    @Test
    fun soldiersZeroIsEmpty() {
        val r = Form.arrange(0, 4)
        assertTrue(r.empty)
        assertEquals(0, r.cols)
        assertEquals(0, r.rows)
        assertEquals(0, r.lastRowCount)
    }

    /** 边界：面宽 1 列，全员排成单列纵队。 */
    @Test
    fun widthOneColumn() {
        val r = Form.arrange(5, 1)
        assertEquals(1, r.cols)
        assertEquals(5, r.rows)
        assertEquals(1, r.lastRowCount)
    }

    /** 边界：不足 3 列全部归中军，左右翼留空且不丢列。 */
    @Test
    fun flankTwoColumnsAllMiddle() {
        val f = Flank.split(listOf(7, 8))
        assertTrue(f.left.isEmpty())
        assertEquals(2, f.middle.size)
        assertTrue(f.right.isEmpty())
        assertEquals(2, f.totalColumns)
    }

    /** 边界：空列表返三空列表。 */
    @Test
    fun flankEmptyColumns() {
        val f = Flank.split(emptyList())
        assertTrue(f.left.isEmpty())
        assertTrue(f.middle.isEmpty())
        assertTrue(f.right.isEmpty())
    }

    /** 边界：统计空基线四项归零。 */
    @Test
    fun statsEmptyBaseline() {
        val s = FormStats.Empty
        assertEquals(0, s.arrangeCount)
        assertEquals(0, s.emptyCount)
        assertEquals(0, s.paddedCount)
        assertEquals(0.0, s.avgColWidth, 1.0e-12)
    }

    /** 非法：面宽非正兜底为 1 列，不抛异常。 */
    @Test
    fun nonPositiveWidthFallsBackToOne() {
        val r = Form.arrange(3, 0)
        assertEquals(1, r.cols)
        assertEquals(3, r.rows)
    }

    /** 非法：负兵力按 0 计，判 empty。 */
    @Test
    fun negativeSoldiersTreatedEmpty() {
        val r = Form.arrange(-5, 4)
        assertTrue(r.empty)
        assertEquals(0, r.soldiers)
    }

    /** 边界：三列各分一翼，中军居中。 */
    @Test
    fun flankThreeColumnsOneEach() {
        val f = Flank.split(listOf(1, 2, 3))
        assertEquals(1, f.left.size)
        assertEquals(1, f.middle.size)
        assertEquals(1, f.right.size)
    }

    /** 正常：末行未满编计一次补齐，满编不计。 */
    @Test
    fun statsPaddedCountDistinguishes() {
        val rec = FormStatsRecorder()
        rec.record(Form.arrange(10, 4))
        rec.record(Form.arrange(12, 4))
        val s = rec.snapshot()
        assertEquals(1, s.paddedCount)
        assertEquals(0, s.emptyCount)
    }
}
