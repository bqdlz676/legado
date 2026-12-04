package io.legado.app.core.reading.position

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读位置内核单测：比较序 / 钳制 / 跨段跨章进位 / 首尾封闭标志 / 序列化容错 / 换排版换算。
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class PositionKernelTest {

    /** 夹具拓扑：两章，每章两段；段长 ch0=[5,5]、ch1=[6,4]。 */
    private val segmentLengths: Map<Int, List<Int>> = mapOf(
        0 to listOf(5, 5),
        1 to listOf(6, 4),
    )

    private val bounds = PositionBounds(listOf(2, 2)) { chapter, paragraph ->
        segmentLengths[chapter]?.getOrElse(paragraph) { 0 } ?: 0
    }

    private fun position(
        chapter: Int = 0,
        paragraph: Int = 0,
        offset: Int = 0,
        book: String = "demo-book",
    ) = ReadPosition(book, chapter, paragraph, offset)

    @Test
    fun `比较序按书章段偏移字典序`() {
        // 红点：比较层级颠倒（段压过章、偏移压过段），下列大小关系断言会红。
        assertTrue(position(0, 1, 2) < position(1, 0, 0))
        assertTrue(position(0, 0, 3) < position(0, 1, 0))
        assertTrue(position(0, 0, 1) < position(0, 0, 4))
        assertTrue(position(book = "a") < position(book = "b"))
        assertEquals(0, position(0, 1, 2).compareTo(position(0, 1, 2)))
    }

    @Test
    fun `章段偏移越界钳到最近合法位置并标记`() {
        // 红点：钳制方向取反、贴到首端却标末段，或 clamped 标志漏标，落点 / 标志断言会红。
        val over = bounds.clamp(position(chapter = 5, paragraph = 9, offset = 99))
        assertTrue(over.clamped)
        assertEquals(position(chapter = 1, paragraph = 1, offset = 4), over.position)

        val under = bounds.clamp(position(chapter = -1, paragraph = -1, offset = -3))
        assertTrue(under.clamped)
        assertEquals(position(0, 0, 0), under.position)

        val inside = bounds.clamp(position(0, 1, 3))
        assertFalse(inside.clamped)
        assertEquals(position(0, 1, 3), inside.position)
    }

    @Test
    fun `前进吃满本段后跨段进位`() {
        // 红点：段末进位未走下一段首字、或余数漏带，落点段 / 偏移断言会红。
        val outcome = PositionMath.advance(position(0, 0, 3), chars = 3, bounds = bounds)
        val moved = outcome as PositionMath.StepOutcome.Moved
        assertEquals(position(0, 1, 1), moved.position)
    }

    @Test
    fun `前进吃满本章后跨章进位`() {
        // 红点：章末未进位下一章、或落回本章段首，章号 / 段号断言会红。
        val outcome = PositionMath.advance(position(0, 1, 4), chars = 2, bounds = bounds)
        val moved = outcome as PositionMath.StepOutcome.Moved
        assertEquals(position(1, 0, 1), moved.position)
    }

    @Test
    fun `书首后退给 AtStart 标志`() {
        // 红点：撞书首被抛异常、或落到负偏移，类型 / 落点断言会红。
        val outcome = PositionMath.rewind(position(0, 0, 2), chars = 100, bounds = bounds)
        val atStart = outcome as PositionMath.StepOutcome.AtStart
        assertEquals(bounds.firstPosition("demo-book"), atStart.position)
    }

    @Test
    fun `书末前进给 AtEnd 标志`() {
        // 红点：撞书末被抛异常、或越过末段边界，类型 / 落点断言会红。
        val outcome = PositionMath.advance(position(1, 1, 2), chars = 100, bounds = bounds)
        val atEnd = outcome as PositionMath.StepOutcome.AtEnd
        assertEquals(bounds.lastPosition("demo-book"), atEnd.position)
    }

    @Test
    fun `序列化往返一致且脏串返 null`() {
        // 红点：编码顺序与解析口径漂移、脏串被当 0 读入，往返 / 空值断言会红。
        val anchor = position(1, 2, 7, book = "book-甲")
        val restored = PositionKey.parse(PositionKey.encode(anchor))
        assertEquals(anchor, restored)

        assertEquals(position(0, 0, 0, book = "abc"), PositionKey.parse("abc"))
        assertEquals(position(1, 2, 0, book = "abc"), PositionKey.parse("abc|1|2"))

        assertNull(PositionKey.parse(null))
        assertNull(PositionKey.parse(""))
        assertNull(PositionKey.parse("   "))
        assertNull(PositionKey.parse("|0|0|0"))
        assertNull(PositionKey.parse("abc|x|0|0"))
        assertNull(PositionKey.parse("abc|1|2|3|4"))
    }

    @Test
    fun `换排版段长不一致换算给约值并标 approx`() {
        // 红点：段长变化后仍标精确、或换算丢旧锚，approx / 落点断言会红。
        val oldBounds = PositionBounds(listOf(2, 0)) { _, _ -> 5 }
        val newLengths = mapOf(0 to listOf(8, 2))
        val newBounds = PositionBounds(listOf(2, 0)) { chapter, paragraph ->
            newLengths[chapter]?.getOrElse(paragraph) { 0 } ?: 0
        }

        val restored = PositionRestore.convert(position(0, 0, 3), oldBounds, newBounds)
        assertTrue(restored.approx)
        assertEquals(position(0, 0, 3), restored.position)
        assertTrue(restored.reason != null && restored.reason!!.contains("约值"))

        // 两套拓扑段长一致时逐字钉回，不标 approx。
        val same = PositionRestore.convert(position(0, 0, 3), oldBounds, oldBounds)
        assertFalse(same.approx)
        assertEquals(position(0, 0, 3), same.position)
    }

    @Test
    fun `拓扑缺失或超出新总字数时约值回落不猜落点`() {
        // 红点：旧锚在旧拓扑已失配时被猜新落点、或 approx 漏标，落点 / 标志断言会红。
        val oldBounds = PositionBounds(listOf(2, 2)) { chapter, paragraph ->
            segmentLengths[chapter]?.getOrElse(paragraph) { 0 } ?: 0
        }
        val slimLengths = mapOf(0 to listOf(5))
        val slimBounds = PositionBounds(listOf(1, 0)) { chapter, paragraph ->
            slimLengths[chapter]?.getOrElse(paragraph) { 0 } ?: 0
        }

        // 旧锚章节已被删：全局位超出新书总字数，落新书末段，标 approx。
        val beyondTail = PositionRestore.convert(position(1, 0, 2), oldBounds, slimBounds)
        assertTrue(beyondTail.approx)
        assertEquals(slimBounds.lastPosition("demo-book"), beyondTail.position)

        // 旧锚在旧拓扑章 / 段已不存在：换算不可执行，原样保留原锚，标 approx。
        val orphaned = PositionRestore.convert(position(chapter = 9, paragraph = 3), oldBounds, slimBounds)
        assertTrue(orphaned.approx)
        assertEquals(position(chapter = 9, paragraph = 3), orphaned.position)
    }
}
