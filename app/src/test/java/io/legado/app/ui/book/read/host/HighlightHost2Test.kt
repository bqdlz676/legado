package io.legado.app.ui.book.read.host

import kotlin.ranges.LongRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-260 [HighlightHost2Store] 纯 JVM 单测：区间增删校验、五样式切换、
 * 绘制参数透传、三态兜底。
 */
class HighlightHost2Test {

    private val fakeProvider = HighlightPaintProvider { style ->
        HighlightPaintParams(
            alpha = style.ordinal / 10f,
            cornerRadiusDp = (style.ordinal + 2).toFloat(),
            strokeWidthDp = (style.ordinal + 1).toFloat()
        )
    }

    @Test
    fun `初始为无数据态 区间为空 默认簪毫样式`() {
        val store = HighlightHost2Store(fakeProvider)

        assertTrue(store.state.isNoData)
        assertEquals(emptyList<LongRange>(), store.state.ranges)
        assertEquals(HighlightStyle2.QUILL, store.state.style)
    }

    @Test
    fun `追加合法区间后入列`() {
        val store = HighlightHost2Store(fakeProvider)

        store.add(10L..24L)

        assertEquals(listOf(10L..24L), store.state.ranges)
        assertFalse(store.state.isFailure)
    }

    @Test
    fun `起点大于终点的非法区间被拒收并落失败态`() {
        val store = HighlightHost2Store(fakeProvider)

        store.add(30L..12L)

        assertTrue(store.state.isFailure)
        assertEquals("高亮区间非法：30..12", store.state.error)
    }

    @Test
    fun `负起点区间被拒收`() {
        val store = HighlightHost2Store(fakeProvider)

        store.add(-5L..8L)

        assertTrue(store.state.isFailure)
        assertEquals("高亮区间非法：-5..8", store.state.error)
    }

    @Test
    fun `摘除已有区间后列表移除该项`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(10L..24L)
        store.add(40L..55L)

        store.remove(10L..24L)

        assertEquals(listOf(40L..55L), store.state.ranges)
    }

    @Test
    fun `摘除不存在区间时列表保持不变`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(10L..24L)

        store.remove(90L..99L)

        assertEquals(listOf(10L..24L), store.state.ranges)
    }

    @Test
    fun `五种样式均可切换`() {
        val store = HighlightHost2Store(fakeProvider)

        HighlightStyle2.entries.forEach { style ->
            store.selectStyle(style)
            assertEquals(style, store.state.style)
        }
    }

    @Test
    fun `绘制参数随样式由提供者透传`() {
        val store = HighlightHost2Store(fakeProvider)

        store.selectStyle(HighlightStyle2.GOLD)

        val expected = fakeProvider.params(HighlightStyle2.GOLD)
        assertEquals(expected.alpha, store.state.paint.alpha, 0.0001f)
        assertEquals(expected.cornerRadiusDp, store.state.paint.cornerRadiusDp, 0.0001f)
        assertEquals(expected.strokeWidthDp, store.state.paint.strokeWidthDp, 0.0001f)
    }

    @Test
    fun `区间按起点升序排列`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(40L..55L)
        store.add(10L..24L)
        store.add(25L..38L)

        assertEquals(listOf(10L..24L, 25L..38L, 40L..55L), store.state.ranges)
    }

    @Test
    fun `重复追加同一区间不重复入列`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(10L..24L)
        store.add(10L..24L)

        assertEquals(1, store.state.ranges.size)
    }

    @Test
    fun `清空全部高亮后回到无数据态`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(10L..24L)
        store.add(40L..55L)

        store.clear()

        assertTrue(store.state.isNoData)
        assertEquals(emptyList<LongRange>(), store.state.ranges)
    }

    @Test
    fun `失败态保留已有高亮区间`() {
        val store = HighlightHost2Store(fakeProvider)
        store.add(10L..24L)

        store.applyFailure("样式资源缺失")

        assertEquals(listOf(10L..24L), store.state.ranges)
        assertEquals("样式资源缺失", store.state.error)
    }

    @Test
    fun `失败原因空白兜底为固定文案`() {
        val store = HighlightHost2Store(fakeProvider)

        store.applyFailure("")

        assertEquals("高亮应用失败", store.state.error)
    }

    @Test
    fun `样式切换登记重绘副作用`() {
        var repaints = 0
        val store = HighlightHost2Store(fakeProvider, onRepaint = { repaints++ })

        store.selectStyle(HighlightStyle2.CINNABAR)

        assertEquals(1, repaints)
    }

    @Test
    fun `State 不可变 copy 不改写原对象`() {
        val original = HighlightHost2State(
            listOf(1L..2L),
            HighlightStyle2.QUILL,
            HighlightPaintParams(0.5f, 4f, 1f)
        )
        val copied = original.copy(style = HighlightStyle2.UNDERLINE)

        assertEquals(HighlightStyle2.QUILL, original.style)
        assertEquals(HighlightStyle2.UNDERLINE, copied.style)
    }
}
