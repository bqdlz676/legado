package io.legado.app.core.text.layout.column

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分栏几何内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：栏宽与余量、栏数钳制、间距钳制、栏边界与栏间距、点命中、竖排栏序、
 * next 末栏返空、跨栏前后段、后段耗尽 collapsed、跨栏超整栏 oversize、统计一致；
 * 附单栏退化、非法矩形不切、批次汇总三条边界用例。夹具版心宽 312、栏高 500，单位 px。
 */
class ColumnGeometryTest {

    /** 按基础栏宽把规格铺成栏矩形；余量不在此分摊，边界用例取可整除尺寸。 */
    private fun boxesOf(spec: ColumnSpec, topY: Int = 0, bottomY: Int = 500): List<ColumnBox> {
        val boxes = ArrayList<ColumnBox>(spec.count)
        var cursor = 0
        for (index in 0 until spec.count) {
            val left = cursor
            val right = left + spec.columnWidthPx
            boxes += ColumnBox(index, left, right, topY, bottomY)
            cursor = right + spec.gutterPx
        }
        return boxes
    }

    @Test
    fun `栏宽与除不尽余量正确`() {
        // 总宽 = 100 − 10×2 = 80；80 / 3 基础宽 26，余量 2。
        val spec = ColumnSpec.of(count = 3, gutterPx = 10, contentWidthPx = 100, vertical = false)

        assertEquals(3, spec.count)
        assertEquals(26, spec.columnWidthPx)
        assertEquals(2, spec.remainderPx)
        assertEquals(26 * 3 + 2, 100 - 10 * 2)
        assertFalse(spec.clamped)
    }

    @Test
    fun `栏数小于一钳到一并标 clamped`() {
        val zero = ColumnSpec.of(count = 0, gutterPx = 12, contentWidthPx = 312, vertical = false)
        val negative = ColumnSpec.of(count = -3, gutterPx = 12, contentWidthPx = 312, vertical = false)

        assertEquals(1, zero.count)
        assertTrue(zero.clamped)
        assertEquals(1, negative.count)
        assertTrue(negative.clamped)
    }

    @Test
    fun `栏间距小于零钳到零并标 clamped`() {
        val spec = ColumnSpec.of(count = 2, gutterPx = -5, contentWidthPx = 312, vertical = false)

        assertEquals(0, spec.gutterPx)
        assertTrue(spec.clamped)
        // 无间距时两栏平分版心宽。
        assertEquals(156, spec.columnWidthPx)
    }

    @Test
    fun `栏矩形左右边界与栏间距一致`() {
        val spec = ColumnSpec.of(count = 2, gutterPx = 12, contentWidthPx = 312, vertical = false)
        val boxes = boxesOf(spec)

        assertEquals(2, boxes.size)
        assertEquals(0, boxes[0].leftX)
        assertEquals(150, boxes[0].rightX)
        assertEquals(162, boxes[1].leftX)
        assertEquals(312, boxes[1].rightX)
        // 相邻栏缝宽等于栏间距。
        assertEquals(spec.gutterPx, boxes[1].leftX - boxes[0].rightX)
        // 末栏右沿贴回版心宽。
        assertEquals(spec.contentWidthPx, boxes.last().rightX)
    }

    @Test
    fun `点命中落在栏内边界外不命中`() {
        val box = ColumnBox(index = 0, leftX = 20, rightX = 120, topY = 30, bottomY = 430)

        assertTrue(box.contains(60, 200))
        assertTrue(box.contains(20, 30)) // 左上沿含入
        assertFalse(box.contains(19, 200)) // 左沿外
        assertFalse(box.contains(120, 200)) // 右沿半开，不含
        assertFalse(box.contains(60, 430)) // 下沿半开，不含
        assertFalse(box.contains(60, 29)) // 上沿外
    }

    @Test
    fun `竖排栏序自右向左横排自左向右`() {
        val horizontal = ColumnOrder.order(count = 3, vertical = false)
        val vertical = ColumnOrder.order(count = 3, vertical = true)

        assertEquals(listOf(0, 1, 2), horizontal.asList())
        assertEquals(listOf(2, 1, 0), vertical.asList())
    }

    @Test
    fun `next 到末栏返回 null 不越界`() {
        val horizontal = ColumnOrder.order(count = 3, vertical = false)

        assertEquals(1, horizontal.next(0))
        assertEquals(2, horizontal.next(1))
        assertNull(horizontal.next(2))
        assertNull(horizontal.next(9)) // 序号不在序中
        assertNull(ColumnOrder.order(count = 0, vertical = false).next(0))

        val vertical = ColumnOrder.order(count = 3, vertical = true)
        assertEquals(1, vertical.next(2))
        assertEquals(0, vertical.next(1))
        assertNull(vertical.next(0))
    }

    @Test
    fun `跨栏切分前后段矩形正确`() {
        val box = ColumnBox(index = 0, leftX = 0, rightX = 100, topY = 0, bottomY = 500)
        val result = SpanSplit.split(box, spanTopY = 100, spanHeightPx = 80, vertical = false)

        assertFalse(result.oversize)
        assertFalse(result.collapsed)
        assertEquals(2, result.rectangleCount)

        val front = requireNotNull(result.front) { "前段矩形应非空" }
        assertEquals(0, front.topY)
        assertEquals(100, front.bottomY)
        assertEquals(100, front.heightPx)

        val back = requireNotNull(result.back) { "后段矩形应非空" }
        assertEquals(180, back.topY)
        assertEquals(500, back.bottomY)
        assertEquals(320, back.heightPx)
        // 前后段左右沿与原栏条一致。
        assertEquals(box.leftX, front.leftX)
        assertEquals(box.rightX, back.rightX)
    }

    @Test
    fun `后段高度不大于零标 collapsed 只留前段`() {
        val box = ColumnBox(index = 0, leftX = 0, rightX = 100, topY = 0, bottomY = 500)
        val result = SpanSplit.split(box, spanTopY = 300, spanHeightPx = 200, vertical = false)

        assertTrue(result.collapsed)
        assertFalse(result.oversize)
        assertNull(result.back)
        assertEquals(1, result.rectangleCount)
        val front = requireNotNull(result.front) { "前段矩形应非空" }
        assertEquals(300, front.bottomY)
        assertEquals(300, front.heightPx)
    }

    @Test
    fun `跨栏带高于整栏标 oversize 不切`() {
        val box = ColumnBox(index = 0, leftX = 0, rightX = 100, topY = 0, bottomY = 500)
        val result = SpanSplit.split(box, spanTopY = 0, spanHeightPx = 600, vertical = false)

        assertTrue(result.oversize)
        assertFalse(result.collapsed)
        assertNull(result.back)
        // 不切：原栏条整体保留在前位。
        assertEquals(box, result.front)
        assertEquals(1, result.rectangleCount)
    }

    @Test
    fun `统计快照与输入一致`() {
        val spec = ColumnSpec.of(count = 2, gutterPx = 12, contentWidthPx = 312, vertical = false)
        val boxes = boxesOf(spec) + ColumnBox(index = 2, leftX = 0, rightX = -10, topY = 0, bottomY = 500)

        val normal = SpanSplit.split(boxes[0], 100, 80, vertical = false)
        val collapsed = SpanSplit.split(boxes[1], 300, 200, vertical = false)
        val oversize = SpanSplit.split(boxes[0], 0, 600, vertical = false)

        val stats = ColumnStats.from(spec, boxes, listOf(normal, collapsed, oversize))

        assertEquals(2, stats.columnCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.collapsedCount)
        assertEquals(1, stats.oversizeCount)
        assertEquals(150, stats.columnWidthPx)
        assertEquals(0, stats.remainderPx)
        // 前段后段矩形合计：2 + 1 + 1。
        assertEquals(4, stats.rectangleCount)
    }

    @Test
    fun `单栏退化为整版心无栏间距`() {
        val spec = ColumnSpec.of(count = 1, gutterPx = 12, contentWidthPx = 312, vertical = false)
        val boxes = boxesOf(spec)

        assertEquals(1, spec.count)
        assertEquals(312, spec.columnWidthPx)
        assertEquals(0, spec.remainderPx)
        assertEquals(312, boxes.single().widthPx)
    }

    @Test
    fun `非法栏矩形不参与切分`() {
        val bad = ColumnBox(index = 0, leftX = 50, rightX = 20, topY = 0, bottomY = 500)
        assertTrue(bad.invalid)

        val result = SpanSplit.split(bad, 100, 80, vertical = false)
        assertNull(result.front)
        assertNull(result.back)
        assertFalse(result.collapsed)
        assertFalse(result.oversize)
        assertEquals(0, result.rectangleCount)
    }

    @Test
    fun `批次汇总次数累加栏宽余量取首件`() {
        val spec = ColumnSpec.of(count = 2, gutterPx = 12, contentWidthPx = 312, vertical = false)
        val boxes = boxesOf(spec)
        val splits = listOf(
            SpanSplit.split(boxes[0], 100, 80, vertical = false),
            SpanSplit.split(boxes[1], 300, 200, vertical = false),
        )
        val first = ColumnStats.from(spec, boxes, splits)
        val second = ColumnStats.from(spec, boxes, splits)

        val summary = ColumnStats.summarize(listOf(first, second))
        assertEquals(2, summary.columnCount)
        assertEquals(2, summary.collapsedCount)
        assertEquals(0, summary.oversizeCount)
        assertEquals(first.rectangleCount + second.rectangleCount, summary.rectangleCount)
        assertEquals(first.columnWidthPx, summary.columnWidthPx)
        assertEquals(first.remainderPx, summary.remainderPx)

        assertEquals(0, ColumnStats.summarize(emptyList()).columnCount)
    }
}
