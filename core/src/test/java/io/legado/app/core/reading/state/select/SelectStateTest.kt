package io.legado.app.core.reading.state.select

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TextRange] / [SelectHandle] / [SelectExpand] / [SelectClear] 单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：半开区间非法回落；柄越界钳回、词界吸附、交叉交换；
 * 扩选两档夹章内；清空 / 保留两种收尾，保留记上次区间。
 */
class SelectStateTest {

    private val breaks = listOf(0, 5, 12, 20)

    @Test
    fun `合法半开区间成立`() {
        val r = TextRange(1, 3, 9)
        assertTrue(r.isValid)
        assertFalse(r.isEmpty)
        assertEquals(6, r.length)
        assertTrue(r.contains(3))
        assertFalse(r.contains(9))
    }

    @Test
    fun `组装起止交叉自动交换`() {
        val r = TextRange.of(2, 14, 7)
        assertTrue(r.isValid)
        assertEquals(7, r.start)
        assertEquals(14, r.end)
    }

    @Test
    fun `负章序非法回落`() {
        assertFalse(TextRange.of(-1, 1, 2).isValid)
        assertEquals(-1, TextRange.invalid().chapterIndex)
    }

    @Test
    fun `负偏移非法回落`() {
        assertFalse(TextRange.of(0, -3, 2).isValid)
        assertFalse(TextRange.of(0, 1, -2).isValid)
    }

    @Test
    fun `空选区长度为零`() {
        val r = TextRange(0, 4, 4)
        assertTrue(r.isEmpty)
        assertEquals(0, r.length)
    }

    @Test
    fun `起点柄越下界钳回零`() {
        val h = SelectHandle(0, 2, 8, 20)
        val r = h.drag(Handle.START, -5, breaks)
        assertEquals(0, r.start)
        assertEquals(8, r.end)
    }

    @Test
    fun `终点柄越上界钳回章长`() {
        val h = SelectHandle(0, 2, 8, 20)
        val r = h.drag(Handle.END, 999, breaks)
        assertEquals(20, r.end)
        assertEquals(2, r.start)
    }

    @Test
    fun `柄吸附最近词界`() {
        val h = SelectHandle(0, 2, 8, 20)
        val r = h.drag(Handle.END, 6, breaks)
        assertEquals(5, r.end)
    }

    @Test
    fun `吸附距离并列取小偏移`() {
        // 偏移 2 落在 0 与 4 之间距离并列：取小 0
        val h = SelectHandle(0, 0, 4, 20)
        val r = h.drag(Handle.END, 2, listOf(0, 4))
        assertEquals(0, r.end)
    }

    @Test
    fun `拖动交叉自动交换`() {
        val h = SelectHandle(0, 4, 10, 20)
        val r = h.drag(Handle.START, 15, breaks)
        assertTrue(r.start <= r.end)
        assertEquals(10, r.start)
        assertEquals(12, r.end)
    }

    @Test
    fun `句子档扩选到相邻句界`() {
        val r = TextRange(0, 6, 8)
        val out = SelectExpand.expand(r, ExpandLevel.SENTENCE, 20, breaks, breaks)
        assertEquals(5, out.start)
        assertEquals(12, out.end)
    }

    @Test
    fun `段落档扩选到所在段界`() {
        val para = listOf(0, 20)
        val r = TextRange(0, 6, 8)
        val out = SelectExpand.expand(r, ExpandLevel.PARAGRAPH, 20, breaks, para)
        assertEquals(0, out.start)
        assertEquals(20, out.end)
    }

    @Test
    fun `扩选边界夹在章内`() {
        val r = TextRange(0, 1, 19)
        val out = SelectExpand.expand(r, ExpandLevel.SENTENCE, 20, breaks, breaks)
        assertTrue(out.start >= 0)
        assertTrue(out.end <= 20)
    }

    @Test
    fun `非法区间扩选回落 invalid`() {
        val out = SelectExpand.expand(TextRange.invalid(), ExpandLevel.SENTENCE, 20, breaks, breaks)
        assertFalse(out.isValid)
    }

    @Test
    fun `清空收尾当前置空上次区间不动`() {
        val c = SelectClear()
        c.setCurrent(TextRange(0, 2, 6))
        c.dismiss(ClearMode.RETAIN)
        c.dismiss(ClearMode.CLEAR)
        assertNull(c.current())
        assertEquals(TextRange(0, 2, 6), c.restoreLast())
    }

    @Test
    fun `保留收尾记录上次区间可恢复`() {
        val c = SelectClear()
        c.setCurrent(TextRange(1, 3, 9))
        c.dismiss(ClearMode.RETAIN)
        assertEquals(TextRange(1, 3, 9), c.lastRange())
        assertEquals(TextRange(1, 3, 9), c.restoreLast())
    }
}
