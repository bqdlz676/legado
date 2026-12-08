package io.legado.app.core.shelfdensity.viewport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ViewportPlanner] 可见窗口单测（纯 JVM，只用 org.junit，不引 Android / ui / 系统钟类型）。
 *
 * 断言回源生产件 KDoc 口径：内容宽闸、端点归一、越界钳制、过半吸附进窗、不足半幅吸出、
 * 非法脊剔除、批量次序、吸附外扩再钳制；每条用例标注「改坏哪条规则会让它红」。浮点容差 1e-6。
 */
class ViewportTest {

    private fun spine(id: String, index: Int, leftPx: Int, widthPx: Int) =
        ViewportSpine(id = id, index = index, leftPx = leftPx, widthPx = widthPx)

    private fun computed(result: ViewportResult) = result as ViewportResult.Computed

    private val shelf = listOf(
        spine("s0", 0, 0, 60),
        spine("s1", 1, 60, 60),
        spine("s2", 2, 120, 60),
        spine("s3", 3, 180, 60),
    )

    @Test
    fun `negative content width goes to insufficient data branch`() {
        // 红点：负内容宽被按 0 宽静默兜底，分支断言会红。
        val result = ViewportPlanner.plan(shelf, 0, 100, contentWidthPx = -10)
        assertTrue(result is ViewportResult.InsufficientData)
    }

    @Test
    fun `out of range window is clamped to content bounds`() {
        // 红点：越界窗口未钳制或触边标志未置位，区间 / 钳制断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, -50, 1050, contentWidthPx = 1000)).slice
        assertEquals(0, slice.window.startPx)
        assertEquals(1000, slice.window.endPx)
        assertTrue(slice.clamped)
    }

    @Test
    fun `fully enclosed spine keeps slice with no snap`() {
        // 红点：完整落在窗内的脊被误判半露吸附，吸附标记断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 60, 120, contentWidthPx = 1000)).slice
        assertEquals(ViewportSnap.NONE, slice.snap)
        assertEquals(listOf("s1"), slice.visibleIds)
        assertEquals(1, slice.firstIndex)
        assertEquals(1, slice.lastIndex)
    }

    @Test
    fun `more than half exposed spine snaps into window`() {
        // 红点：过半半露脊未被纳入或窗口未外扩，可见清单 / 区间断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 0, 30, contentWidthPx = 1000)).slice
        assertEquals(ViewportSnap.SNAP_IN, slice.snap)
        assertEquals(listOf("s0"), slice.visibleIds)
        assertEquals(60, slice.window.endPx)
    }

    @Test
    fun `less than half exposed spine snaps out of window`() {
        // 红点：不足半幅脊被残留进可见清单，吸出断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 0, 20, contentWidthPx = 1000)).slice
        assertEquals(ViewportSnap.SNAP_OUT, slice.snap)
        assertTrue(slice.visibleIds.isEmpty())
        assertEquals(-1, slice.firstIndex)
    }

    @Test
    fun `reversed endpoints are normalized before clamping`() {
        // 红点：端点倒挂未交换，窗口区间断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 120, 60, contentWidthPx = 1000)).slice
        assertEquals(60, slice.window.startPx)
        assertEquals(120, slice.window.endPx)
        assertEquals(listOf("s1"), slice.visibleIds)
    }

    @Test
    fun `non overlapping spine is excluded from visible list`() {
        // 红点：不相交脊混入可见清单，清单断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 500, 600, contentWidthPx = 1000)).slice
        assertTrue(slice.visibleIds.isEmpty())
        assertEquals(-1, slice.lastIndex)
    }

    @Test
    fun `illegal width spine is excluded`() {
        // 红点：宽度 ≤0 的脊参与重叠或吸附，清单断言会红。
        val mixed = shelf + spine("bad", 4, 240, 0)
        val slice = computed(ViewportPlanner.plan(mixed, 180, 260, contentWidthPx = 1000)).slice
        assertTrue("bad" !in slice.visibleIds)
    }

    @Test
    fun `snap in expansion is re clamped to content width`() {
        // 红点：吸附外扩把窗口推出内容边界，右缘钳制断言会红。
        val nearEdge = listOf(spine("edge", 0, 960, 80))
        val slice = computed(ViewportPlanner.plan(nearEdge, 900, 1000, contentWidthPx = 1000)).slice
        assertEquals(ViewportSnap.SNAP_IN, slice.snap)
        assertEquals(1000, slice.window.endPx)
    }

    @Test
    fun `planBatch preserves request order and drops invalid request`() {
        // 红点：批量结果次序错乱或非法请求半成品混入，条数 / 次序断言会红。
        val requests = listOf(
            ViewportRequest(60, 120),
            ViewportRequest(0, 30),
        )
        val slices = ViewportPlanner.planBatch(shelf, requests, contentWidthPx = 1000)
        assertEquals(2, slices.size)
        assertEquals(listOf("s1"), slices[0].visibleIds)
        assertEquals(listOf("s0"), slices[1].visibleIds)
    }

    @Test
    fun `visible ids follow input spine order`() {
        // 红点：可见清单按坐标或别的次序重排，次序断言会红。
        val slice = computed(ViewportPlanner.plan(shelf, 60, 180, contentWidthPx = 1000)).slice
        assertEquals(listOf("s1", "s2"), slice.visibleIds)
    }
}
