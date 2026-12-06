package io.legado.app.core.reading.gauge.mark

import io.legado.app.core.reading.gauge.tick.TickRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterMark] / [MarkCollapse] / [MarkLabel] / [MarkPick] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：章序非法哨兵、位置钳制、合并保留首尾与已读、
 * 过密未读被并、标签截断加省略号、最多 N 个、左右避让、同章并列取近、无命中回落最近章。
 */
class GaugeMarkTest {

    private val range = TickRange.of(100.0, 10.0, 10.0)

    private fun marks(): List<ChapterMark> = listOf(
        ChapterMark.of(0, 0.0, false),
        ChapterMark.of(1, 0.10, false),
        ChapterMark.of(2, 0.12, true),
        ChapterMark.of(3, 0.14, false),
        ChapterMark.of(4, 1.0, false),
    )

    @Test
    fun `章序为负回落非法哨兵`() {
        val mark = ChapterMark.of(-1, 0.5, false)
        assertFalse(mark.valid)
        assertEquals(-1, mark.chapter)
    }

    @Test
    fun `位置越界与非有限被钳制`() {
        assertEquals(1.0, ChapterMark.of(1, 1.4, false).position, 1e-9)
        assertEquals(0.0, ChapterMark.of(1, Double.NaN, false).position, 1e-9)
        assertEquals(0.0, ChapterMark.of(1, -0.2, false).position, 1e-9)
    }

    @Test
    fun `合并后首尾章界保留`() {
        val kept = MarkCollapse.collapse(marks(), minGapPx = 50.0, range)
        assertEquals(0, kept.first().chapter)
        assertEquals(4, kept.last().chapter)
    }

    @Test
    fun `合并后已读章即使过密也保留`() {
        val kept = MarkCollapse.collapse(marks(), minGapPx = 50.0, range)
        assertTrue(kept.any { it.chapter == 2 && it.read })
    }

    @Test
    fun `过密未读章界被并入`() {
        val kept = MarkCollapse.collapse(marks(), minGapPx = 50.0, range)
        assertFalse(kept.any { it.chapter == 1 })
        assertFalse(kept.any { it.chapter == 3 })
    }

    @Test
    fun `超长章名截断加省略号`() {
        assertEquals("一二三四…", MarkLabels.truncate("一二三四五六七八九十", 5))
        assertEquals("短名", MarkLabels.truncate("短名", 8))
    }

    @Test
    fun `同屏标注最多显 N 个`() {
        val labels = MarkLabels.layout(
            marks = marks(),
            names = listOf("甲", "乙", "丙", "丁", "戊"),
            barWidth = 100.0,
            maxLabels = 2,
        )
        assertEquals(2, labels.size)
        assertEquals(0, labels.first().chapter)
    }

    @Test
    fun `标注按左右半区避让`() {
        val sideMarks = listOf(
            ChapterMark.of(0, 0.2, false),
            ChapterMark.of(1, 0.8, false),
        )
        val labels = MarkLabels.layout(sideMarks, listOf("左", "右"), 100.0)
        assertEquals(LabelSide.LEFT, labels[0].side)
        assertEquals(LabelSide.RIGHT, labels[1].side)
    }

    @Test
    fun `名称缺项回空串不抛异常`() {
        val labels = MarkLabels.layout(marks(), emptyList(), 100.0, maxLabels = 3)
        assertTrue(labels.all { it.text.isEmpty() })
    }

    @Test
    fun `同章并列取距当前比值更近者`() {
        val tied = listOf(
            ChapterMark.of(5, 0.3, false),
            ChapterMark.of(5, 0.7, false),
        )
        val picked = MarkPick.pick(currentChapter = 5, currentRatio = 0.4, marks = tied)
        assertEquals(0.3, picked!!.position, 1e-9)
    }

    @Test
    fun `无同章命中回落章序最近章`() {
        val candidates = listOf(
            ChapterMark.of(1, 0.2, false),
            ChapterMark.of(6, 0.8, false),
        )
        val picked = MarkPick.pick(currentChapter = 3, currentRatio = 0.5, marks = candidates)
        assertEquals(1, picked!!.chapter)
    }

    @Test
    fun `章序差并列时取章序小者`() {
        val candidates = listOf(
            ChapterMark.of(7, 0.8, false),
            ChapterMark.of(3, 0.2, false),
        )
        val picked = MarkPick.pick(currentChapter = 5, currentRatio = 0.5, marks = candidates)
        assertEquals(3, picked!!.chapter)
    }

    @Test
    fun `空标记表返 null`() {
        assertNull(MarkPick.pick(0, 0.5, emptyList()))
    }
}
