package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB98 进度条拖拽定位与吸附状态机单测（纯 JVM，只用 org.junit，不触
 * Android / Compose 运行时）。
 *
 * 覆盖口径：单章换算、多章均权换算、多章非均权换算、章内比例正确、吸附章首、
 * 吸附章尾、容差外不吸附、小于 0 夹取并回报、大于 1 夹取并回报、总章节 0 拒绝、
 * 权重全 0 拒绝、小步长防抖保持、临界等步长放行、幂等、首章边界、末章边界、
 * 大章节数抽样、非有限比例拒绝、越界步长刷新、拖拽取消、构造顺序无关确定性、
 * 拒绝前快照留痕、拖拽链路收口定位。
 */
class SeekDragMachineTest {

    private fun chapters(vararg weights: Double): List<SeekChapter> =
        weights.mapIndexed { i, w -> SeekChapter(i, "第${i + 1}章", w) }

    private fun release(
        state: SeekDragState = SeekDragState.Initial,
        ratio: Double,
        list: List<SeekChapter>,
    ): SeekDragState = SeekDragMachine.reduce(
        state,
        SeekDragEvent.DragRelease(ratio, list),
    )

    private fun located(state: SeekDragState): SeekDragState.Located {
        assertTrue("应处于已定位：$state", state is SeekDragState.Located)
        return state as SeekDragState.Located
    }

    private fun snapped(state: SeekDragState): SeekDragState.Snapped {
        assertTrue("应处于已吸附：$state", state is SeekDragState.Snapped)
        return state as SeekDragState.Snapped
    }

    private fun rejected(
        state: SeekDragState,
        reason: SeekRejectReason,
    ): SeekDragState.Rejected {
        assertTrue("应被拒绝：$state", state is SeekDragState.Rejected)
        val rejected = state as SeekDragState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 换算主路径 ───────────────────────────

    @Test
    fun `single chapter middle ratio locates chapter zero`() {
        val state = located(release(ratio = 0.5, list = chapters(1.0)))

        assertEquals(0, state.chapterIndex)
        assertEquals(0.5, state.chapterRatio, 1e-9)
        assertEquals(SeekClampReason.NONE, state.clamp.reason)
    }

    @Test
    fun `three equal weights locate middle chapter`() {
        val state = located(release(ratio = 0.5, list = chapters(1.0, 1.0, 1.0)))

        assertEquals(1, state.chapterIndex)
        assertEquals(0.5, state.chapterRatio, 1e-9)
    }

    @Test
    fun `non equal weights locate correct chapter`() {
        val state = located(release(ratio = 0.6, list = chapters(1.0, 2.0, 3.0)))

        assertEquals(2, state.chapterIndex)
        assertEquals(0.2, state.chapterRatio, 1e-9)
    }

    @Test
    fun `in chapter ratio computed correctly`() {
        val state = located(release(ratio = 0.75, list = chapters(2.0, 2.0)))

        assertEquals(1, state.chapterIndex)
        assertEquals(0.5, state.chapterRatio, 1e-9)
    }

    @Test
    fun `zero weight chapter skipped in share`() {
        val state = located(release(ratio = 0.1, list = chapters(0.0, 2.0, 2.0)))

        assertEquals(1, state.chapterIndex)
        assertEquals(0.2, state.chapterRatio, 1e-9)
    }

    // ─────────────────────────── 吸附判定 ───────────────────────────

    @Test
    fun `snap to chapter head`() {
        val state = snapped(release(ratio = 0.01, list = chapters(1.0, 1.0)))

        assertEquals(0, state.chapterIndex)
        assertEquals(SnapBoundary.HEAD, state.boundary)
    }

    @Test
    fun `snap to chapter tail`() {
        val state = snapped(release(ratio = 0.99, list = chapters(1.0, 1.0)))

        assertEquals(1, state.chapterIndex)
        assertEquals(SnapBoundary.TAIL, state.boundary)
    }

    @Test
    fun `outside tolerance does not snap`() {
        val state = release(ratio = 0.5, list = chapters(1.0, 1.0, 1.0))

        assertTrue(state is SeekDragState.Located)
        assertFalse(state is SeekDragState.Snapped)
    }

    @Test
    fun `first chapter head boundary snaps head`() {
        val state = snapped(release(ratio = 0.005, list = chapters(1.0, 1.0, 1.0)))

        assertEquals(0, state.chapterIndex)
        assertEquals(SnapBoundary.HEAD, state.boundary)
    }

    @Test
    fun `last chapter tail boundary snaps tail`() {
        val state = snapped(release(ratio = 0.995, list = chapters(1.0, 1.0, 1.0)))

        assertEquals(2, state.chapterIndex)
        assertEquals(SnapBoundary.TAIL, state.boundary)
    }

    // ─────────────────────────── 越界夹取（禁静默） ───────────────────────────

    @Test
    fun `ratio below zero clamped to zero and reported`() {
        val state = snapped(release(ratio = -0.2, list = chapters(1.0, 1.0, 1.0)))

        assertEquals(SeekClampReason.BELOW_ZERO, state.clamp.reason)
        assertEquals(-0.2, state.clamp.original, 1e-9)
        assertEquals(0.0, state.clamp.clamped, 1e-9)
        assertEquals(0, state.chapterIndex)
    }

    @Test
    fun `ratio above one clamped to one and reported`() {
        val state = snapped(release(ratio = 1.2, list = chapters(1.0, 1.0, 1.0)))

        assertEquals(SeekClampReason.ABOVE_ONE, state.clamp.reason)
        assertEquals(1.2, state.clamp.original, 1e-9)
        assertEquals(1.0, state.clamp.clamped, 1e-9)
        assertEquals(2, state.chapterIndex)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `zero chapters rejected`() {
        val state = rejected(release(ratio = 0.5, list = emptyList()), SeekRejectReason.CHAPTER_COUNT_ZERO)

        assertTrue(state.stateBefore is SeekDragState.Idle)
    }

    @Test
    fun `all weights zero rejected`() {
        rejected(release(ratio = 0.5, list = chapters(0.0, 0.0)), SeekRejectReason.ALL_WEIGHTS_ZERO)
    }

    @Test
    fun `non finite nan ratio rejected`() {
        rejected(release(ratio = Double.NaN, list = chapters(1.0, 1.0)), SeekRejectReason.RATIO_NOT_FINITE)
    }

    @Test
    fun `non finite infinite ratio rejected`() {
        rejected(release(ratio = Double.POSITIVE_INFINITY, list = chapters(1.0, 1.0)), SeekRejectReason.RATIO_NOT_FINITE)
    }

    @Test
    fun `rejected event keeps previous snapshot`() {
        val started = SeekDragMachine.reduce(
            SeekDragState.Initial,
            SeekDragEvent.DragStart(0.5, chapters(1.0, 1.0)),
        )
        val state = rejected(release(state = started, ratio = 0.4, list = emptyList()), SeekRejectReason.CHAPTER_COUNT_ZERO)

        assertTrue(state.stateBefore is SeekDragState.Dragging)
        assertEquals(0.5, (state.stateBefore as SeekDragState.Dragging).totalRatio, 1e-9)
    }

    // ─────────────────────────── 防抖与事件流 ───────────────────────────

    @Test
    fun `small step debounce keeps previous state`() {
        val started = SeekDragMachine.reduce(
            SeekDragState.Initial,
            SeekDragEvent.DragStart(0.5, chapters(1.0, 1.0)),
        )
        val state = SeekDragMachine.reduce(
            started,
            SeekDragEvent.DragUpdate(0.502, chapters(1.0, 1.0)),
        )

        assertTrue(state is SeekDragState.Dragging)
        assertEquals(0.5, (state as SeekDragState.Dragging).totalRatio, 1e-9)
    }

    @Test
    fun `critical equal step passes debounce`() {
        val started = SeekDragMachine.reduce(
            SeekDragState.Initial,
            SeekDragEvent.DragStart(0.20, chapters(1.0, 1.0)),
        )
        val state = SeekDragMachine.reduce(
            started,
            SeekDragEvent.DragUpdate(0.205, chapters(1.0, 1.0)),
        )

        assertTrue(state is SeekDragState.Dragging)
        assertEquals(0.205, (state as SeekDragState.Dragging).totalRatio, 1e-9)
    }

    @Test
    fun `update beyond step proceeds`() {
        val started = SeekDragMachine.reduce(
            SeekDragState.Initial,
            SeekDragEvent.DragStart(0.2, chapters(1.0, 1.0)),
        )
        val state = SeekDragMachine.reduce(
            started,
            SeekDragEvent.DragUpdate(0.5, chapters(1.0, 1.0)),
        )

        assertTrue(state is SeekDragState.Dragging)
        assertEquals(0.5, (state as SeekDragState.Dragging).totalRatio, 1e-9)
    }

    @Test
    fun `cancel returns to idle`() {
        val started = SeekDragMachine.reduce(
            SeekDragState.Initial,
            SeekDragEvent.DragStart(0.3, chapters(1.0, 1.0)),
        )
        val state = SeekDragMachine.reduce(started, SeekDragEvent.DragCancel)

        assertTrue(state is SeekDragState.Idle)
    }

    @Test
    fun `drag flow start update release ends in located`() {
        val events = listOf(
            SeekDragEvent.DragStart(0.1, chapters(1.0, 1.0)),
            SeekDragEvent.DragUpdate(0.4, chapters(1.0, 1.0)),
            SeekDragEvent.DragRelease(0.7, chapters(1.0, 1.0)),
        )
        val state = located(SeekDragMachine.reduceAll(SeekDragState.Initial, events))

        assertEquals(1, state.chapterIndex)
        assertEquals(0.4, state.chapterRatio, 1e-9)
    }

    // ─────────────────────────── 确定性与抽样 ───────────────────────────

    @Test
    fun `same input twice reduces identically`() {
        val list = chapters(1.0, 2.0, 3.0)
        val a = release(ratio = 0.6, list = list)
        val b = release(ratio = 0.6, list = list)

        assertEquals(a, b)
    }

    @Test
    fun `result independent of list construction order`() {
        val builtIndexed = chapters(1.0, 2.0, 3.0)
        val builtExplicit = listOf(
            SeekChapter(0, "第1章", 1.0),
            SeekChapter(1, "第2章", 2.0),
            SeekChapter(2, "第3章", 3.0),
        )
        val a = located(release(ratio = 0.6, list = builtIndexed))
        val b = located(release(ratio = 0.6, list = builtExplicit))

        assertEquals(a.chapterIndex, b.chapterIndex)
        assertEquals(a.chapterRatio, b.chapterRatio, 1e-9)
    }

    @Test
    fun `large chapter count sample locates middle`() {
        val list = (0 until 100).map { SeekChapter(it, "第${it + 1}章", 1.0) }
        val state = located(release(ratio = 0.505, list = list))

        assertEquals(50, state.chapterIndex)
        assertEquals(0.5, state.chapterRatio, 1e-9)
    }

    @Test
    fun `empty event sequence returns initial`() {
        val state = SeekDragMachine.reduceAll(SeekDragState.Initial, emptyList())

        assertTrue(state is SeekDragState.Idle)
    }
}
