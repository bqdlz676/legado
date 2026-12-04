package io.legado.app.core.render.flow2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折行 / 两端对齐单测。
 * 三线齐备：正常（按宽折行、摊白）、边界（空表、空序列、零宽词、空白行）、
 * 非法（可用宽 0、行宽超可用宽）。单测只写不跑，留云端 CI 执行。
 */
class Flow2Test {

    // —— 装填 Box2 ——

    /** 正常：放得下同行，放不下另起一行。 */
    @Test
    fun `wrap breaks lines by available width`() {
        val widths = mapOf("你" to 4.0, "好" to 4.0, "吗" to 4.0)
        val lines = Box2().wrap(10.0, listOf("你", "好", "吗"), widths)
        assertEquals(2, lines.size)
        assertEquals(listOf("你", "好"), lines[0])
        assertEquals(listOf("吗"), lines[1])
    }

    /** 边界：单词超宽独占一行，词不被截断、不丢失。 */
    @Test
    fun `overflow word keeps whole word on own line`() {
        val widths = mapOf("你" to 4.0, "长词" to 12.0)
        val lines = Box2().wrap(10.0, listOf("你", "长词"), widths)
        assertEquals(2, lines.size)
        assertEquals(listOf("长词"), lines[1])
        assertEquals(1, lines[1].size)
    }

    /** 非法：可用宽为 0，每个词仍独占一行，不丢字。 */
    @Test
    fun `zero available width puts every word alone`() {
        val widths = mapOf("你" to 4.0, "好" to 4.0, "吗" to 4.0)
        val lines = Box2().wrap(0.0, listOf("你", "好", "吗"), widths)
        assertEquals(3, lines.size)
        assertTrue(lines.all { it.size == 1 })
    }

    /** 边界：词宽表为空，缺表条目按 0 宽计。 */
    @Test
    fun `empty width table treats words as zero width`() {
        val lines = Box2().wrap(10.0, listOf("甲", "乙", "丙"), emptyMap())
        assertEquals(1, lines.size)
        assertEquals(3, lines[0].size)
    }

    /** 边界：空词序列返空行表，不抛异常。 */
    @Test
    fun `empty word list yields empty lines`() {
        val lines = Box2().wrap(10.0, emptyList(), mapOf("甲" to 4.0))
        assertTrue(lines.isEmpty())
    }

    /** 边界：零宽词不挤占同行其他词。 */
    @Test
    fun `zero width word does not crowd out others`() {
        val widths = mapOf("" to 0.0, "你" to 4.0)
        val lines = Box2().wrap(10.0, listOf("", "你"), widths)
        assertEquals(1, lines.size)
        assertEquals(2, lines[0].size)
    }

    /** 边界：全空白行计入空行数。 */
    @Test
    fun `blank only line counted as empty`() {
        val recorder = FlowStats2Recorder()
        Box2(recorder).wrap(10.0, listOf("", "  "), emptyMap())
        assertEquals(1L, recorder.snapshot().emptyLines)
    }

    // —— 对齐 Justify2 ——

    /** 正常：遗留空白按间隔数均摊到每个间隙。 */
    @Test
    fun `justify distributes spare across gaps`() {
        val r = Justify2.justify(listOf("a", "b", "c"), emptyMap(), lineWidth = 6.0, availableWidth = 12.0)
        assertFalse(r.ragged)
        assertEquals(3.0, r.extraPerGap, 1e-9)
    }

    /** 边界：单词行间隔为 0，退化为左对齐。 */
    @Test
    fun `justify single word degrades to ragged left`() {
        val r = Justify2.justify(listOf("only"), emptyMap(), lineWidth = 4.0, availableWidth = 12.0)
        assertTrue(r.ragged)
        assertEquals(0.0, r.extraPerGap, 1e-9)
    }

    /** 边界：空行退化为左对齐，不进除法。 */
    @Test
    fun `justify empty line ragged`() {
        val r = Justify2.justify(emptyList(), emptyMap(), lineWidth = 0.0, availableWidth = 12.0)
        assertTrue(r.ragged)
    }

    /** 非法：行宽已超可用宽，负空白钳为 0，不反向压字距。 */
    @Test
    fun `justify overwide line clamps spare to zero`() {
        val r = Justify2.justify(listOf("a", "b"), emptyMap(), lineWidth = 15.0, availableWidth = 10.0)
        assertFalse(r.ragged)
        assertEquals(0.0, r.extraPerGap, 1e-9)
    }

    // —— 画像 FlowStats2 ——

    /** 正常：平均行宽 = 各行实占宽均值。 */
    @Test
    fun `flow stats average line width`() {
        val recorder = FlowStats2Recorder()
        recorder.recordLine(4.0)
        recorder.recordLine(8.0)
        assertEquals(6.0, recorder.snapshot().averageLineWidth, 1e-9)
    }

    /** 边界：无行记录时平均宽记 0，不除零。 */
    @Test
    fun `flow stats zero average when no line`() {
        assertEquals(0.0, FlowStats2Recorder().snapshot().averageLineWidth, 1e-9)
    }

    /** 正常：超宽独占词数累进到画像。 */
    @Test
    fun `overflow alone counted in stats`() {
        val recorder = FlowStats2Recorder()
        val widths = mapOf("你" to 4.0, "长词" to 12.0)
        Box2(recorder).wrap(10.0, listOf("你", "长词"), widths)
        assertEquals(1L, recorder.snapshot().overflowAlone)
        assertEquals(1L, recorder.snapshot().wrapCalls)
    }

    /** 边界：空快照四项归零。 */
    @Test
    fun `flow stats empty zeroed`() {
        val s = FlowStats2.Empty
        assertEquals(0L, s.wrapCalls)
        assertEquals(0L, s.overflowAlone)
        assertEquals(0L, s.emptyLines)
        assertEquals(0.0, s.averageLineWidth, 1e-9)
    }
}
